package org.kylebeep.legacyconnector.loader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The libraries Minecraft 1.7.10 / 1.12.2 shipped that legacy mods use directly (Scala 2.11, trove, vecmath, typesafe config, akka,
 * javax.activation, commons-codec where the game lacks it). They are NOT jar-in-jar entries of the runtime: a jar-in-jar library always enters the game module layer, and
 * a modern mod bundling the same packages (ScalableCatsForce ships Scala 2.13) then breaks the whole launch with a
 * {@code ResolutionException: Modules X and Y export package ... to module Z}. Instead their files are plain resources of the loader
 * jar ({@code META-INF/legacyconnector/libs/<library>/}, see {@link EmbeddedJar}); this class hands each library group to FML only when
 * <ol>
 *   <li>a legacy jar that will be loaded references it (or the runtime needs it), and</li>
 *   <li>no other jar of the mods folder (nor a jar nested in one) already contains a package of it.</li>
 * </ol>
 * A clash with a compatible library (another trove, activation, config) simply means the pack's copy serves the legacy mods. A clash
 * with Scala is different: legacy mods are compiled for Scala 2.11, whose binary interface differs from 2.12/2.13, so the mods that
 * use Scala cannot run next to another Scala and are skipped with a clear message (relocating Scala into a private namespace would
 * need the pickled signatures, the reflection universe and string class names rewritten as well).
 */
final class BundledLibraries {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    static final String RESOURCE_DIR = "/META-INF/legacyconnector/libs/";
    static final String INDEX = RESOURCE_DIR + "index.txt";
    /** Development / testing: a folder with the same layout (index.txt + jars) instead of the embedded resources. */

    /** A set of library jars that belong together. */
    /** Marks, in a jar's usage, a group whose packages the jar carries itself. */
    static final String OWN = "own:";
    /** Marks a group to which the jar adds a few classes of its own; the translated jar does not keep them, the bundled copy takes them in. */
    static final String ADDS = "adds:";

    /** In the packages to leave out: the library's module declaration. */
    static final String MODULE_INFO = "module-info.class";

    /** dom4j's bridge to JAXB, packed into many mods with the rest of dom4j: nothing else of dom4j names it, so alone it is no use of JAXB. */
    private static final String DOM4J_JAXB = "dom4j/jaxb/";

    record Group(String id, String description, List<String> filePrefixes, List<String> usage, boolean always, boolean compatibleWithOthers) {}

    private static final List<Group> GROUPS = List.of(
            // Scala 2.10 is what Forge 1.6.4 / 1.5.2 mods (bdew's Gendustry and BD Lib) were compiled for; it is not binary compatible with 2.11 (trait
            // implementation classes differ), so a jar of those versions that uses Scala gets this group instead of "scala" (see usage mapping below).
            // Listed first: the "scala" prefixes would match its files. No class pattern: it is only ever assigned, never scanned for.
            new Group("scala210", "Scala 2.10", List.of("scala-library-2.10", "scala-reflect-2.10"), List.of("scala210-is-assigned-not-scanned/"), false, false),
            new Group("scala", "Scala 2.11 (+ akka)", List.of("scala-", "akka-actor"), List.of("scala/", "akka/"), false, false),
            new Group("config", "typesafe config", List.of("config-"), List.of("com/typesafe/config/"), false, true),
            new Group("trove", "trove4j", List.of("trove4j-"), List.of("gnu/trove/"), false, true),
            // The 1.12.2 shim itself is written against vecmath.
            new Group("vecmath", "vecmath", List.of("vecmath-"), List.of("javax/vecmath/"), true, true),
            new Group("activation", "javax.activation", List.of("jakarta.activation-"), List.of("javax/activation/"), false, true),
            // Not the whole javax/xml/bind/: DatatypeConverter and HexBinaryAdapter have replacements of their own (LegacyRemapper), most mods use only those.
            new Group("jaxb", "JAXB (javax.xml.bind, part of Java 8)", List.of("jakarta.xml.bind-api-", "jaxb-runtime-", "txw2-", "istack-commons-runtime-"),
                    List.of("javax/xml/bind/JAXB", "javax/xml/bind/annotation/Xml", "javax/xml/bind/annotation/adapters/Xml", "javax/xml/bind/helpers/",
                            "javax/xml/bind/attachment/", "javax/xml/bind/util/", "com/sun/xml/bind/", "com/sun/xml/txw2/", "com/sun/istack/"), false, true),
            new Group("lzma", "lzma (LZMA.LzmaInputStream, a Forge 1.7.10 library)", List.of("lzma-"), List.of("LZMA/"), false, true),
            new Group("argo", "argo JSON parser (a Minecraft 1.6.4 launcher library)", List.of("argo-"), List.of("argo/"), false, true),
            // The 1.7.10 / 1.12.2 dedicated servers had commons-codec as well as the clients; the 1.21.1 client still does, its dedicated
            // server does not: a legacy mod's Base64 / DigestUtils failed with NoClassDefFoundError only there. Loaded where the game lacks it.
            new Group("codec", "commons-codec", List.of("commons-codec-"), List.of("org/apache/commons/codec/"), false, true),
            // Minecraft 1.12.2 to 1.16.5 shipped netty-all, whose HTTP codec mods use (CC: Tweaked's HTTP API and websockets); 1.21.1 ships netty's
            // modules without netty-codec-http. The game's own version; a pack or host that ships the codec serves the legacy mods instead.
            new Group("nettyhttp", "netty HTTP codec (part of the netty-all that Minecraft 1.12.2 to 1.16.5 shipped)", List.of("netty-codec-http-"),
                    List.of("io/netty/handler/codec/http/"), false, true));

    /** What was decided, for the log and the report. */
    record Result(Map<LegacyJar, String> unsupported, List<String> notes) {
        static final Result NONE = new Result(Map.of(), List.of());
    }

    private BundledLibraries() {}

    private static List<String> index() throws IOException {
        String dir = LoaderFlags.LIBS_DIR.get();
        byte[] data;
        if (dir != null) {
            Path p = Path.of(dir).resolve("index.txt");
            if (!Files.exists(p)) return List.of();
            data = Files.readAllBytes(p);
        } else {
            try (InputStream in = BundledLibraries.class.getResourceAsStream(INDEX)) {
                if (in == null) return List.of(); // development: the libraries are on the class path
                data = in.readAllBytes();
            }
        }
        List<String> out = new ArrayList<>();
        for (String line : new String(data, StandardCharsets.UTF_8).split("\\R")) if (!line.isBlank()) out.add(line.trim());
        return out;
    }

    private static byte[] read(String file) throws IOException {
        String dir = LoaderFlags.LIBS_DIR.get();
        if (dir != null) return Files.readAllBytes(Path.of(dir).resolve(file));
        EmbeddedJar library = EmbeddedJar.find(RESOURCE_DIR + file.substring(0, file.length() - ".jar".length()));
        if (library == null) throw new IOException("missing embedded library " + file);
        return library.bytes();
    }

    /** The group with that id (tests). */
    static Group group(String id) {
        for (Group g : GROUPS) if (g.id.equals(id)) return g;
        throw new IllegalArgumentException(id);
    }

    private static Group groupOf(String file) {
        for (Group g : GROUPS) for (String p : g.filePrefixes) if (file.startsWith(p)) return g;
        return null;
    }

    /**
     * Decides and registers the libraries.
     *
     * @param legacy the legacy jars that will be translated (skipped ones excluded)
     * @param scanDirs the folders whose jars may already provide a library
     */
    static Result provide(IDiscoveryPipeline pipeline, Path cacheDir, List<LegacyJar> legacy, List<Path> scanDirs, byte[] loaderDigest, Set<Path> keep) {
        try {
            List<String> files = index();
            if (files.isEmpty()) return Result.NONE;

            Map<Group, List<String>> byGroup = new LinkedHashMap<>();
            for (String f : files) {
                Group g = groupOf(f);
                if (g == null) {
                    LOG.warn("Legacy Connector: bundled library {} belongs to no group; ignored", f);
                    continue;
                }
                byGroup.computeIfAbsent(g, k -> new ArrayList<>()).add(f);
            }

            // Which groups does each legacy jar reference?
            Map<LegacyJar, Set<String>> usage = new LinkedHashMap<>();
            Map<String, Map<String, String>> ownCopies = new LinkedHashMap<>(); // group id -> package a legacy jar carries itself -> that jar
            Map<String, Path> carrierPaths = new LinkedHashMap<>();
            Map<String, List<Path>> adders = new LinkedHashMap<>(); // group id -> the legacy jars that add classes to it
            Properties cache = loadUsageCache(cacheDir);
            boolean cacheChanged = false;
            // the jars not in the usage cache are scanned in parallel first (each reads its own jar)
            Map<LegacyJar, String> keys = new java.util.HashMap<>();
            for (LegacyJar jar : legacy) {
                keys.put(jar, usageKey(jar.existing()));
            }
            Map<LegacyJar, Set<String>> scanned = new java.util.concurrent.ConcurrentHashMap<>();
            legacy.parallelStream().filter(jar -> cache.getProperty(keys.get(jar)) == null).forEach(jar -> scanned.put(jar, usageOf(jar)));
            for (LegacyJar jar : legacy) {
                String key = keys.get(jar);
                String cached = cache.getProperty(key);
                Set<String> used;
                if (cached != null) {
                    used = new TreeSet<>();
                    for (String s : cached.split(",")) if (!s.isBlank()) used.add(s);
                } else {
                    used = scanned.getOrDefault(jar, Set.of());
                    cache.setProperty(key, String.join(",", used));
                    cacheChanged = true;
                }
                // 1.6.4 / 1.5.2 jars link against Scala 2.10
                used = new TreeSet<>(used);
                if (used.contains("jaxb")) used.add("activation"); // JAXB's own classes refer to it
                if (jar.version.numericIds() && used.remove("scala")) used.add("scala210");
                // a 1.20.1 Scala mod (modLoader kotori_scala) gets its Scala from the pack's language provider (Scalable Cats Force, Scala 2.13/3 on both
                // versions), never from these 1.7.10/1.12.2 libraries: it neither needs nor conflicts with them
                if (jar.version == LegacyVersion.V1_20_1) {
                    used.remove("scala");
                    used.remove("scala210");
                }
                // a jar that carries a library's packages itself (a mod that shades a few netty classes) provides them: the layer's copy beside it
                // would put one package in two modules, which stops the game at module resolution
                for (var it = used.iterator(); it.hasNext(); ) {
                    String u = it.next();
                    if (u.startsWith(ADDS)) {
                        it.remove();
                        adders.computeIfAbsent(u.substring(ADDS.length()), k -> new ArrayList<>()).add(jar.existing());
                        continue;
                    }
                    if (!u.startsWith(OWN)) continue;
                    it.remove();
                    int colon = u.indexOf(':', OWN.length());
                    if (colon < 0) continue;
                    ownCopies.computeIfAbsent(u.substring(OWN.length(), colon), k -> new LinkedHashMap<>())
                            .putIfAbsent(u.substring(colon + 1), jar.existing().getFileName().toString());
                    carrierPaths.putIfAbsent(jar.existing().getFileName().toString(), jar.existing());
                }
                usage.put(jar, used);
            }
            if (cacheChanged) saveUsageCache(cacheDir, cache, legacy);

            Set<String> needed = new TreeSet<>();
            for (Group g : byGroup.keySet()) if (g.always) needed.add(g.id);
            usage.values().forEach(needed::addAll);
            if (needed.isEmpty()) {
                LOG.info("Legacy Connector: no legacy mod uses the bundled libraries; none are loaded");
                return new Result(Map.of(), List.of("No legacy mod uses the bundled libraries (Scala, trove, ...); none were loaded."));
            }

            // What the rest of the pack already provides.
            Set<Path> legacyPaths = new HashSet<>();
            for (LegacyJar j : legacy) {
                legacyPaths.add(j.path.toAbsolutePath().normalize());
                legacyPaths.add(j.existing().toAbsolutePath().normalize());
                if (j.sourceDir != null) legacyPaths.add(j.sourceDir.toAbsolutePath().normalize()); // the player's file behind a jar made from it
            }
            Map<String, String> providers = scanProviders(scanDirs, legacyPaths);

            Map<LegacyJar, String> unsupported = new LinkedHashMap<>();
            List<String> notes = new ArrayList<>();
            Path libDir = cacheDir.resolve("libs-" + java.util.HexFormat.of().formatHex(loaderDigest.length > 8 ? java.util.Arrays.copyOf(loaderDigest, 8) : loaderDigest));
            Set<String> provided = new HashSet<>();
            for (Group g : byGroup.keySet()) {
                // akka reads typesafe config: it comes along with Scala
                if (g.id.equals("config") && provided.contains("scala")) needed.add("config");
                if (!needed.contains(g.id)) {
                    notes.add(g.description + ": not loaded (no legacy mod uses it)");
                    continue;
                }
                if (g.id.equals("scala210") && needed.contains("scala")) {
                    String reason = "needs Scala 2.10, but other legacy mods of this pack need Scala 2.11: two Scala versions cannot share the game";
                    notes.add(g.description + ": NOT loaded, " + reason + "; the " + "1.6.4 / 1.5.2 mods that need it are skipped");
                    LOG.warn("Legacy Connector: {} conflicts with Scala 2.11 needed by other legacy mods; skipped: {}", g.description,
                            usage.entrySet().stream().filter(e -> e.getValue().contains(g.id)).map(e -> e.getKey().fileName()).toList());
                    for (var e : usage.entrySet()) if (e.getValue().contains(g.id)) unsupported.put(e.getKey(), reason);
                    continue;
                }
                // packages a legacy jar carries itself stay that jar's: the layer's copy leaves them out (one package in two modules stops the game at
                // module resolution) and serves the rest
                Map<String, String> carried = g.compatibleWithOthers ? ownCopies.getOrDefault(g.id, Map.of()) : Map.of();
                if (!carried.isEmpty()) {
                    Set<String> all = new TreeSet<>();
                    for (String f : byGroup.get(g)) all.addAll(packages(read(f)));
                    String who = String.join(", ", new TreeSet<>(carried.values()));
                    if (carried.keySet().containsAll(all)) {
                        notes.add(g.description + ": not loaded, " + who + " carries all of its packages");
                        LOG.info("Legacy Connector: {} is carried by {}; Legacy Connector's copy is not loaded", g.description, who);
                        continue;
                    }
                    // the rest of the bundled copy links into the carrier's classes, which may be another version of the library: both are logged
                    String bundled = byGroup.get(g).stream().map(f -> libraryVersion(f)).distinct().collect(java.util.stream.Collectors.joining(", "));
                    String theirs = new TreeSet<>(carried.values()).stream().map(c -> c + " " + carriedVersion(carrierPaths.get(c), g))
                            .collect(java.util.stream.Collectors.joining(", "));
                    notes.add(g.description + ": " + carried.size() + " of its packages are carried by " + who + "; Legacy Connector's copy (" + bundled
                            + ") leaves them out; carried copy: " + theirs);
                    LOG.info("Legacy Connector: {} packages {} are carried by {}; the bundled copy ({}) leaves them out and links into the carried copy ({})",
                            g.description, carried.keySet(), who, bundled, theirs);
                }
                // packages of all files of the group, and who else provides them (the game itself first: its libraries are in its layers)
                Map<String, Set<String>> clash = new LinkedHashMap<>(); // provider -> packages
                Set<String> host = g.compatibleWithOthers ? SplitPackageResolver.hostPackages() : Set.of();
                for (String f : byGroup.get(g)) {
                    for (String pkg : packages(read(f))) {
                        if (carried.containsKey(pkg)) continue;
                        String other = host.contains(pkg) ? "the game" : providers.get(pkg);
                        if (other != null) clash.computeIfAbsent(other, k -> new TreeSet<>()).add(pkg.replace('/', '.'));
                    }
                }
                List<String> given = byGroup.get(g);
                if (!clash.isEmpty() && g.compatibleWithOthers) {
                    // a native mod with only one part of the library (JAXB's API without what implements it): its part is used, the other files are ours
                    Map<String, Set<String>> contents = new LinkedHashMap<>();
                    for (String f : given) contents.put(f, packages(read(f)));
                    Set<String> others = new HashSet<>();
                    clash.values().forEach(names -> names.forEach(n -> others.add(n.replace('.', '/'))));
                    List<String> rest = without(contents, others);
                    if (!rest.isEmpty()) {
                        LOG.info("Legacy Connector: part of {} is provided by {}; Legacy Connector adds {}", g.description, clash.keySet(), rest);
                        notes.add(g.description + ": partly provided by " + String.join(", ", clash.keySet()));
                        given = rest;
                        clash.clear();
                    }
                }
                if (clash.isEmpty()) {
                    Files.createDirectories(libDir);
                    deleteStaleLibDirs(cacheDir, libDir);
                    for (String f : given) {
                        Map<String, byte[]> added = additions(read(f), g, adders.getOrDefault(g.id, List.of()));
                        // a copy that differs from the bundled one gets a name of its own (what it leaves out and takes in decides its contents)
                        String variant = (carried.isEmpty() ? "" : "-without-" + Integer.toHexString(new TreeSet<>(carried.keySet()).hashCode()))
                                + (added.isEmpty() ? "" : "-with-" + contentId(added));
                        Path target = libDir.resolve(f.substring(0, f.length() - 4) + variant + ".jar");
                        if (!Files.exists(target)) {
                            Set<String> without = new HashSet<>(carried.keySet());
                            // JAXB's module declarations demand java.compiler, which a player's Java runtime need not have; without one a jar reads every module there is
                            if (g.id.equals("jaxb")) without.add(MODULE_INFO);
                            writeLibrary(read(f), target, without, added);
                        }
                        if (!added.isEmpty()) {
                            notes.add(g.description + ": takes in " + added.size() + " class(es) that legacy mods add to its packages");
                            LOG.info("Legacy Connector: {} takes in the classes legacy mods add to its packages: {}", f, added.keySet());
                        }
                        keep.add(target);
                        pipeline.addPath(target, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                    }
                    provided.add(g.id);
                    notes.add(g.description + ": loaded from Legacy Connector (" + String.join(", ", given) + ")");
                    continue;
                }
                String who = String.join(", ", clash.keySet());
                if (g.compatibleWithOthers) {
                    notes.add(g.description + ": not loaded, " + who + " already provides it and serves the legacy mods");
                    LOG.info("Legacy Connector: {} is provided by {}; Legacy Connector's copy is not loaded", g.description, who);
                    continue;
                }
                // Scala: usable only if the other copy is the same Scala version family.
                String version = null;
                for (String provider : clash.keySet()) version = providerScalaVersion(provider, scanDirs);
                String wanted = g.id.equals("scala210") ? "2.10" : "2.11";
                if (version != null && version.startsWith(wanted)) {
                    notes.add(g.description + ": not loaded, " + who + " provides Scala " + version + " which serves the legacy mods");
                    continue;
                }
                String reason = "needs Scala " + wanted + " (or akka), but this pack already contains " + (version == null ? "another Scala" : "Scala " + version)
                        + " (" + who + "): two Scala versions cannot share the game, and Scala 2.11 code does not run on it";
                notes.add(g.description + ": NOT loaded because of a conflict with " + who + " (" + clash.values().stream().mapToInt(Set::size).sum()
                        + " shared packages); the legacy mods that need it are skipped");
                LOG.warn("Legacy Connector: {} conflicts with {}; legacy Scala mods cannot be loaded in this pack: {}", g.description, who,
                        usage.entrySet().stream().filter(e -> e.getValue().contains(g.id)).map(e -> e.getKey().fileName()).toList());
                for (var e : usage.entrySet()) if (e.getValue().contains(g.id)) unsupported.put(e.getKey(), reason);
            }
            return new Result(unsupported, notes);
        } catch (IOException | RuntimeException e) {
            LOG.error("Legacy Connector: could not set up the bundled libraries", e);
            return Result.NONE;
        }
    }

    /** The files none of whose packages another jar has. */
    static List<String> without(Map<String, Set<String>> packagesByFile, Set<String> others) {
        return packagesByFile.entrySet().stream().filter(e -> java.util.Collections.disjoint(e.getValue(), others)).map(Map.Entry::getKey).toList();
    }

    /** Library folders of older loader builds. */
    private static void deleteStaleLibDirs(Path cacheDir, Path current) {
        try (var dirs = Files.list(cacheDir)) {
            for (Path d : dirs.filter(f -> Files.isDirectory(f) && f.getFileName().toString().startsWith("libs-") && !f.equals(current)).toList()) {
                // only the library jars this loader wrote there (flat folder), then the folder if it is empty
                try (var files = Files.list(d)) {
                    for (Path f : files.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().matches(".+\\.jar(\\.tmp)?")).toList()) {
                        Files.deleteIfExists(f);
                    }
                }
                try {
                    Files.deleteIfExists(d);
                } catch (java.nio.file.DirectoryNotEmptyException ignored) {
                    // something else lives there: left alone
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not remove old library folders", e);
        }
    }

    /** The jar of this group is written with the marker FML needs to put it into the game layer; signatures are dropped. */
    private static void writeLibrary(byte[] jar, Path target) throws IOException {
        writeLibrary(jar, target, Set.of());
    }

    /** The bundled library's version (its manifest's Implementation-Version), or "version unknown". */
    private static String libraryVersion(String file) {
        try (java.util.jar.JarInputStream in = new java.util.jar.JarInputStream(new ByteArrayInputStream(read(file)))) {
            Manifest m = in.getManifest();
            String v = m == null ? null : m.getMainAttributes().getValue(Attributes.Name.IMPLEMENTATION_VERSION);
            return file + (v == null ? " (version unknown)" : " " + v);
        } catch (IOException | RuntimeException e) {
            return file + " (version unknown)";
        }
    }

    /**
     * The version of the library a legacy jar carries: a Maven pom.properties or netty's io.netty.versions.properties under META-INF, when the
     * jar kept one; shaded copies are often minimised and keep neither.
     */
    static String carriedVersion(Path jar, Group g) {
        if (jar == null) return "(version unknown)";
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                boolean pom = n.startsWith("META-INF/maven/") && n.endsWith("/pom.properties")
                        && g.filePrefixes.stream().anyMatch(prefix -> n.contains("/" + prefix.substring(0, prefix.length() - 1) + "/"));
                if (!pom && !n.equals("META-INF/io.netty.versions.properties")) continue;
                Properties props = new Properties();
                try (InputStream in = zip.getInputStream(e)) {
                    props.load(in);
                }
                for (String k : props.stringPropertyNames()) {
                    // pom.properties: "version"; io.netty.versions.properties: "<artifact>.version" (netty-codec-http.version)
                    boolean artifact = g.filePrefixes.stream().anyMatch(prefix -> k.equals(prefix.substring(0, prefix.length() - 1) + ".version"));
                    if (pom && k.equals("version") || artifact) {
                        return "version " + props.getProperty(k);
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // unreadable: reported as unknown
        }
        return "(version unknown: no version file in the jar)";
    }

    /**
     * The classes the jars add to packages of this library file (OpenComputers has one in {@code com.typesafe.config.impl} that uses the package's
     * internals). On the old game's single class path they simply were part of the package. A class the library has itself stays the library's.
     */
    static Map<String, byte[]> additions(byte[] library, Group g, List<Path> jars) throws IOException {
        if (jars.isEmpty()) return Map.of();
        Set<String> present = new HashSet<>();
        Set<String> packages = new HashSet<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(library))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                present.add(e.getName());
                addPackage(packages, e.getName());
            }
        }
        Map<String, byte[]> out = new java.util.TreeMap<>();
        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    String n = e.getName();
                    int slash = n.lastIndexOf('/');
                    if (slash < 0 || !n.endsWith(".class") || g.usage.stream().noneMatch(n::startsWith)) continue;
                    if (present.contains(n) || out.containsKey(n) || !packages.contains(n.substring(0, slash))) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        out.put(n, in.readAllBytes());
                    }
                }
            }
        }
        return out;
    }

    private static String contentId(Map<String, byte[]> entries) {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        entries.forEach((name, data) -> {
            crc.update(name.getBytes(StandardCharsets.UTF_8));
            crc.update(data);
        });
        return Long.toHexString(crc.getValue());
    }

    static void writeLibrary(byte[] jar, Path target, Set<String> without) throws IOException {
        writeLibrary(jar, target, without, Map.of());
    }

    /** Writes the library, leaving out the classes of {@code without} (packages, internal names) and taking in the entries of {@code added}. */
    static void writeLibrary(byte[] jar, Path target, Set<String> without, Map<String, byte[]> added) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar)); OutputStream os = Files.newOutputStream(tmp)) {
            Manifest m = new Manifest();
            ArchiveBudget budget = new ArchiveBudget();
            Map<String, byte[]> entries = new LinkedHashMap<>();
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String n = e.getName();
                if (n.equals("META-INF/MANIFEST.MF")) {
                    m = new Manifest(new ByteArrayInputStream(budget.read(in)));
                    continue;
                }
                if (n.startsWith("META-INF/") && (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC"))) continue;
                if (n.equals(MODULE_INFO) && without.contains(MODULE_INFO)) continue;
                int slash = n.lastIndexOf('/');
                if (slash > 0 && n.endsWith(".class") && without.contains(n.substring(0, slash))) continue;
                entries.put(n, budget.read(in));
            }
            if (m.getMainAttributes().getValue(Attributes.Name.MANIFEST_VERSION) == null) m.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
            m.getMainAttributes().putValue("FMLModType", "GAMELIBRARY");
            m.getEntries().clear();
            added.forEach(entries::putIfAbsent);
            try (JarOutputStream jos = new JarOutputStream(os, m)) {
                for (var en : entries.entrySet()) {
                    ZipEntry z = new ZipEntry(en.getKey());
                    z.setTime(0);
                    jos.putNextEntry(z);
                    jos.write(en.getValue());
                    jos.closeEntry();
                }
            }
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static Set<String> packages(byte[] jar) throws IOException {
        Set<String> out = new TreeSet<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) addPackage(out, e.getName());
        }
        return out;
    }

    private static void addPackage(Set<String> out, String entry) {
        if (!entry.endsWith(".class") || entry.startsWith("META-INF/")) return;
        int slash = entry.lastIndexOf('/');
        if (slash > 0) out.add(entry.substring(0, slash));
    }

    /**
     * A jar-in-jar library of a modern mod: NeoForge's {@code META-INF/jarjar/} but also the other folders under {@code META-INF/} that a jar's
     * {@code jarjar/metadata.json} may name (C2ME nests Caffeine in {@code META-INF/jars/}).
     */
    static boolean isNestedLibraryJar(String entryName) {
        return entryName.startsWith("META-INF/") && entryName.endsWith(".jar") && entryName.indexOf('/', "META-INF/".length()) > 0;
    }

    /** package (slash form) to the name of a jar that contains classes of it; nested jar-in-jar libraries are looked into too. */
    static Map<String, String> scanProviders(List<Path> dirs, Set<Path> excluded) {
        Map<String, String> out = new HashMap<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.list(dir)) {
                for (Path p : files.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".jar")).sorted().toList()) {
                    String name = p.getFileName().toString();
                    if (name.toLowerCase().startsWith("legacyconnector") || excluded.contains(p.toAbsolutePath().normalize())) continue;
                    try (ZipFile zip = new ZipFile(p.toFile())) {
                        ArchiveBudget budget = ArchiveBudget.inMemory();
                        Set<String> pk = new HashSet<>();
                        Enumeration<? extends ZipEntry> en = zip.entries();
                        while (en.hasMoreElements()) {
                            ZipEntry e = en.nextElement();
                            String n = e.getName();
                            if (isNestedLibraryJar(n)) {
                                try (InputStream in = zip.getInputStream(e)) {
                                    for (String s : packages(budget.read(in))) out.putIfAbsent(s, name + " (nested " + n.substring(n.lastIndexOf('/') + 1) + ")");
                                }
                            } else {
                                addPackage(pk, n);
                            }
                        }
                        for (String s : pk) out.putIfAbsent(s, name);
                    } catch (IOException | RuntimeException e) {
                        LOG.debug("Legacy Connector: could not scan {} for libraries", p, e);
                    }
                }
            } catch (IOException e) {
                LOG.debug("Legacy Connector: could not list {}", dir, e);
            }
        }
        return out;
    }

    /** The Scala version of the jar named {@code provider} (from its library.properties), or null. */
    private static String providerScalaVersion(String provider, List<Path> dirs) {
        String file = provider.contains(" (") ? provider.substring(0, provider.indexOf(" (")) : provider;
        for (Path dir : dirs) {
            Path p = dir.resolve(file);
            if (!Files.isRegularFile(p)) continue;
            try (ZipFile zip = new ZipFile(p.toFile())) {
                ZipEntry e = zip.getEntry("library.properties");
                if (e == null) return null;
                Properties props = new Properties();
                try (InputStream in = zip.getInputStream(e)) {
                    props.load(in);
                }
                return props.getProperty("version.number");
            } catch (IOException | RuntimeException ex) {
                return null;
            }
        }
        return null;
    }

    // ---- which libraries does a legacy jar reference? ----

    /** {@link #scanUsage} of the jar, and argo for a jar that calls it by the short class names it had inside the obfuscated game. */
    private static Set<String> usageOf(LegacyJar jar) {
        Set<String> used = scanUsage(jar.existing());
        if (!used.contains("argo") && callsGameArgo(jar.existing(), gameClassNames(jar))) used.add("argo");
        return used;
    }

    /**
     * The game's class names in the letters the jar was compiled with, to readable ones; null when the jar names argo itself. Up to Minecraft 1.5.2 argo was
     * part of the game's jar and obfuscated with it ({@code ol} is {@code JsonNodeFactories} in Beta 1.7.3); translation gives the calls their real names, and
     * then the library has to be there.
     */
    static java.util.function.UnaryOperator<String> gameClassNames(LegacyJar jar) {
        if (jar.version == LegacyVersion.VB1_7_3) return org.kylebeep.legacyconnector.loader.mapping.BetaMappings.get().side(BetaJars.side(jar)).classes::get;
        if (jar.version == LegacyVersion.V1_5_2) return org.kylebeep.legacyconnector.loader.mapping.NotchNames.get("1.5.2")::mcpClass;
        if (jar.version != LegacyVersion.V1_4_7) return null;
        var names = org.kylebeep.legacyconnector.loader.mapping.NotchNames.get("1.4.7");
        if (jar.sourceVersion == null || !jar.sourceVersion.isNotchSource()) return names::mcpClass;
        var tables = org.kylebeep.legacyconnector.loader.transform.Notch125To147.fromResource(jar.neighbour != null ? jar.neighbour : jar.sourceVersion.id());
        if (tables == null) return null;
        var table = tables[jar.notchSide == 's' && tables.length > 1 ? 1 : 0];
        return old -> {
            String now = table.classIn147(old);
            return now == null ? null : names.mcpClass(now);
        };
    }

    /** Whether a class of the jar refers to a class whose readable name is one of argo's; the jar's own class of that name is not the game's. */
    static boolean callsGameArgo(Path jar, java.util.function.UnaryOperator<String> names) {
        if (names == null) return false;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                byte[] data;
                try (InputStream in = zip.getInputStream(e)) {
                    data = in.readAllBytes();
                }
                if (!ClassRefs.isClassFile(data)) continue;
                org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(data);
                char[] buffer = new char[reader.getMaxStringLength()];
                for (int i = 1; i < reader.getItemCount(); i++) {
                    int at = reader.getItem(i);
                    if (at == 0 || reader.readByte(at - 1) != 7) continue; // CONSTANT_Class
                    String name = reader.readUTF8(at, buffer), readable = name == null ? null : names.apply(name);
                    if (readable != null && readable.startsWith("argo/") && zip.getEntry(name + ".class") == null) return true;
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not look for the game's argo in {}", jar, e);
        }
        return false;
    }

    static Set<String> scanUsage(Path jar) {
        Set<String> out = new TreeSet<>();
        List<Group> open = new ArrayList<>(GROUPS);
        List<Group> own = new ArrayList<>();
        for (Group g : GROUPS) if (g.compatibleWithOthers) own.add(g);
        List<String> ownClasses = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements() && !(open.isEmpty() && own.isEmpty())) {   // own: every entry name is looked at
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (!n.endsWith(".class") || n.startsWith("META-INF/")) continue;
                for (Group g : own) {
                    int slash = n.lastIndexOf('/');
                    if (slash > 0 && g.usage.stream().anyMatch(n::startsWith)) {
                        out.add(OWN + g.id + ":" + n.substring(0, slash));
                        ownClasses.add(n);
                    }
                }
                if (open.isEmpty() || n.contains(DOM4J_JAXB)) continue;
                byte[] data;
                try (InputStream in = zip.getInputStream(e)) {
                    data = in.readAllBytes();
                }
                for (var it = open.iterator(); it.hasNext(); ) {
                    Group g = it.next();
                    for (String pattern : g.usage) {
                        if (contains(data, pattern.getBytes(StandardCharsets.US_ASCII))) {
                            out.add(g.id);
                            it.remove();
                            break;
                        }
                    }
                }
            }
            // a few classes of a library that translation takes out of the jar: the jar does not provide those packages, it adds to them
            List<String> partial = org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer.partialLibraryCopies(ownClasses);
            for (Group g : own) {
                if (partial.containsAll(g.usage) && out.removeIf(u -> u.startsWith(OWN + g.id + ":"))) out.add(ADDS + g.id);
            }
        } catch (IOException | RuntimeException e) {
            // unreadable: assume it may use everything rather than break it
            for (Group g : GROUPS) out.add(g.id);
        }
        return out;
    }

    private static boolean contains(byte[] hay, byte[] needle) {
        int last = hay.length - needle.length;
        byte first = needle[0];
        outer:
        for (int i = 0; i <= last; i++) {
            if (hay[i] != first) continue;
            for (int j = 1; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return true;
        }
        return false;
    }

    private static long safeSize(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return -1;
        }
    }

    private static long safeMtime(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return -1;
        }
    }

    /** The usage cache's key of a jar; the last part changes with what {@link #scanUsage} records. */
    private static String usageKey(Path p) {
        return p.toAbsolutePath() + "|" + safeSize(p) + "|" + safeMtime(p) + "|g" + GROUPS.size() + "|own4";
    }

    private static Properties loadUsageCache(Path cacheDir) {
        Properties p = new Properties();
        Path f = cacheDir.resolve("library-usage.properties");
        if (Files.exists(f)) {
            try (InputStream in = Files.newInputStream(f)) {
                p.load(in);
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: could not read the library usage cache", e);
            }
        }
        return p;
    }

    private static void saveUsageCache(Path cacheDir, Properties all, List<LegacyJar> current) {
        // only entries of the current jars, so the file does not grow
        Properties out = new Properties();
        for (LegacyJar jar : current) {
            Path p = jar.existing();
            String key = usageKey(p);
            String v = all.getProperty(key);
            if (v != null) out.setProperty(key, v);
        }
        try (OutputStream os = Files.newOutputStream(cacheDir.resolve("library-usage.properties"))) {
            out.store(os, "which bundled libraries each legacy jar references");
        } catch (IOException e) {
            LOG.debug("Legacy Connector: could not write the library usage cache", e);
        }
    }
}
