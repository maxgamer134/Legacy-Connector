package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Legacy mods routinely shaded other mods' APIs ({@code cofh/api/energy}, {@code ic2/api}, {@code baubles/api}).
 * On a 1.7.10 class path the first copy simply won; under JPMS two modules exporting the same package is a
 * fatal boot error. This resolver moves every package that appears in more than one translated jar into a
 * single shared {@code GAMELIBRARY} jar and strips it from the individual jars.
 */
public final class SplitPackageResolver {
    private SplitPackageResolver() {}

    /**
     * Packages the game itself provides as modules (NeoForge ships {@code jakarta.activation}, which exports {@code javax.activation}): a legacy jar
     * bundling a copy is stripped of it and the copy is not shared, or the module layer fails to resolve.
     */
    private static final Set<String> DROP = Set.of("javax/activation",
            // packages of the JDK's own java.xml module (Mo' Creatures 1.6.4 bundles javax.xml.namespace.QName): a second exporter fails module resolution
            "javax/xml/namespace", "javax/xml/parsers", "javax/xml/stream", "javax/xml/transform", "javax/xml/xpath", "javax/xml/datatype",
            "org/w3c/dom", "org/xml/sax");

    private static final java.util.regex.Pattern JDK_XML = java.util.regex.Pattern.compile("javax/xml/(catalog|crypto|datatype|namespace|parsers|stream|transform|validation|xpath)(/.*)?");

    /** Also the packages of the JDK's own java.xml module ({@code javax/xml/namespace} bundled by MoCreatures splits it against enderio's copy). */
    private static boolean dropped(String pkg) {
        return droppedWith(pkg, hostPackages());
    }

    /**
     * The game's own copy of Nashorn ({@code org.openjdk.nashorn}, NeoForge's coremod engine): HuajiAge bundles another one, and the
     * Scala/Akka library reads both modules ("Modules org.openjdk.nashorn and huajiage export package ... to module akka.actor").
     */
    private static final java.util.regex.Pattern HOST_PREFIXES = java.util.regex.Pattern.compile("org/openjdk/nashorn(/.*)?|jdk/internal/dynalink(/.*)?"
            // NeoForge's own MixinExtras (mixinextras.neoforge, a GAME-layer library from NeoForge's jar-in-jar, so in no layer above this one): a 1.16-1.20
            // mod shading it unrelocated (Valkyrien Skies 2 for 1.16.5) is a second exporter and no mod loads ("Module valkyrienskies contains package
            // com.llamalad7.mixinextras..., module mixinextras.neoforge exports package ... to valkyrienskies"). MixinExtras keeps its annotations
            // backward compatible, so NeoForge's newer copy serves the mod's mixins.
            + "|com/llamalad7/mixinextras(/.*)?");

    /** Packages of every named module in the layers above this one (boot layer, the game's library layers): a legacy jar's copy would be a second exporter. */
    private static volatile Set<String> hostPackages;

    /**
     * Packages of the libraries native mods bundle as nested jars (NeoForge jar-in-jar: C2ME carries MixinSquared): FML loads each as a
     * module of the GAME layer, so a legacy jar shading the same library (FermiumBooter's MixinSquared) is a second exporter and the game
     * does not start ("Modules MixinSquared.beta._1 and fermiumbooter... export package com.bawnorton.mixinsquared.tools"). The legacy
     * copy is stripped, as for the game's own modules; the native one serves both.
     */
    private static volatile Set<String> nativeLibraryPackages = Set.of();

    /**
     * Packages of the layer's own runtime jar, when the runtime is not itself an input of the resolution: a translated jar whose own copy of a class the
     * rename tables send to the layer's replacement (Valkyrien Skies 2 for 1.16.5 shades Guava with {@code TreeTraverser}, which {@code lib-classes.tsv}
     * renames to the 1.12.2 shim's copy) would hold a package of the {@code legacyconnector} module, and no mod loads ("Module valkyrienskies contains
     * package legacyconnector.v1_12_2.com.google.common.collect, module legacyconnector exports package ..."). The renamed copy goes; the layer's serves.
     */
    private static volatile Set<String> layerPackages = Set.of();

    /** Sets {@link #layerPackages}: the runtime jar's class packages, or none when the runtime jar takes part in the resolution itself. */
    static void layerPackages(Set<String> packages) {
        layerPackages = Set.copyOf(packages);
    }

    /** Reads the nested library jars of the native mod archives ({@code META-INF/jarjar/}, {@code META-INF/jars/}) for {@link #nativeLibraryPackages}. */
    static void nativeLibraries(List<Path> nativeModArchives) {
        Set<String> out = new HashSet<>();
        for (Path archive : nativeModArchives) {
            try (ZipFile zip = new ZipFile(archive.toFile())) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    String n = e.getName();
                    if (!n.endsWith(".jar") || !(n.startsWith("META-INF/jarjar/") || n.startsWith("META-INF/jars/"))) continue;
                    try (var in = new java.util.zip.ZipInputStream(zip.getInputStream(e))) {
                        nestedPackages(in, out, 0);
                    }
                }
            } catch (IOException | RuntimeException e) {
                // an unreadable archive bundles nothing we can see
            }
        }
        nativeLibraryPackages = Set.copyOf(out);
    }

    /** The class packages of a nested jar and of the jars nested in it in turn (a NeoForge wrapper jar holds the library jar itself). */
    private static void nestedPackages(java.util.zip.ZipInputStream in, Set<String> out, int depth) throws IOException {
        for (ZipEntry c; (c = in.getNextEntry()) != null; ) {
            String cn = c.getName();
            if (cn.endsWith(".jar") && depth < 4) {
                // the inner stream must not close the outer one
                nestedPackages(new java.util.zip.ZipInputStream(new java.io.FilterInputStream(in) {
                    @Override
                    public void close() {}
                }), out, depth + 1);
                continue;
            }
            if (!cn.endsWith(".class") || cn.startsWith("META-INF/")) continue;
            int slash = cn.lastIndexOf('/');
            if (slash > 0) out.add(cn.substring(0, slash));
        }
    }

    /** The packages the game's own layers and libraries already provide (slash form). */
    static Set<String> hostPackages() {
        Set<String> r = hostPackages;
        if (r != null) return r;
        Set<String> out = new HashSet<>();
        try {
            Set<ModuleLayer> seen = new HashSet<>();
            java.util.ArrayDeque<ModuleLayer> todo = new java.util.ArrayDeque<>();
            ModuleLayer own = SplitPackageResolver.class.getModule().getLayer();
            if (own != null) todo.addAll(own.parents());
            todo.add(ModuleLayer.boot());
            while (!todo.isEmpty()) {
                ModuleLayer l = todo.poll();
                if (!seen.add(l)) continue;
                for (Module m : l.modules()) {
                    for (String p : m.getPackages()) out.add(p.replace('.', '/'));
                }
                todo.addAll(l.parents());
            }
        } catch (RuntimeException e) {
            // best effort: the static list still applies
        }
        out.addAll(legacyClassPathPackages());
        return hostPackages = out;
    }

    /**
     * Packages of the game's libraries that FML puts into the GAME layer itself (not a layer above this one): the jars of
     * {@code legacyClassPath} / {@code legacyClassPath.file} (Minecraft's libraries such as JNA and OSHI, in dev and in a production
     * launch). Solaris bundles {@code com.sun.jna}: its copy beside the game's JNA module fails module resolution ("Modules solaris and
     * com.sun.jna export package com.sun.jna.ptr").
     */
    private static Set<String> legacyClassPathPackages() {
        Set<String> out = new HashSet<>();
        List<String> entries = new ArrayList<>();
        try {
            String inline = System.getProperty("legacyClassPath");
            if (inline != null) for (String s : inline.split(java.io.File.pathSeparator)) if (!s.isBlank()) entries.add(s.trim());
            String file = System.getProperty("legacyClassPath.file");
            if (file != null && Files.isRegularFile(Path.of(file))) {
                for (String s : Files.readAllLines(Path.of(file))) if (!s.isBlank()) entries.add(s.trim());
            }
        } catch (IOException | RuntimeException e) {
            return out;
        }
        for (String e : entries) {
            if (!e.endsWith(".jar")) continue;
            Path p = Path.of(e);
            if (!Files.isRegularFile(p)) continue;
            String name = p.getFileName().toString();
            // the game and its loader: their packages are never bundled by a legacy mod, and reading them costs the most
            if (name.startsWith("neoforge-") || name.startsWith("minecraft-") || name.startsWith("client-") || name.startsWith("server-")) continue;
            try {
                out.addAll(classPackages(p));
            } catch (IOException | RuntimeException ignored) {
                // an unreadable library cannot be a second exporter either
            }
        }
        return out;
    }

    /** What {@link #resolve} decides before it writes anything: who holds which package, the shared packages, the packages kept by their owner. */
    record Plan(Map<String, List<Path>> owners, Map<Path, Map<String, Integer>> packageSizes, Set<String> shared, Map<String, Path> keptBy,
            Map<Path, Map<Path, List<String>>> extras) {}

    static Plan plan(List<Path> jars, Set<Path> ownerKeeping, Set<Path> contentHashed) throws IOException {
        Map<String, List<Path>> owners = new TreeMap<>();
        Map<Path, Map<String, Integer>> packageSizes = new HashMap<>();
        Map<Path, Map<String, Set<String>>> classNames = new HashMap<>();
        for (Path jar : jars) {
            Map<String, Integer> sizes = new HashMap<>();
            Map<String, Set<String>> names = new HashMap<>();
            classNames.put(jar, names);
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    String n = en.nextElement().getName();
                    if (!n.endsWith(".class") || n.startsWith("META-INF/")) continue;
                    int slash = n.lastIndexOf('/');
                    if (slash < 0) continue; // default package classes can never be exported anyway
                    sizes.merge(n.substring(0, slash), 1, Integer::sum);
                    names.computeIfAbsent(n.substring(0, slash), k -> new HashSet<>()).add(n.substring(slash + 1));
                }
            }
            packageSizes.put(jar, sizes);
            for (String pkg : sizes.keySet()) owners.computeIfAbsent(pkg, k -> new ArrayList<>()).add(jar);
        }

        Set<String> shared = new TreeSet<>();
        owners.forEach((pkg, list) -> {
            if (list.size() > 1 || dropped(pkg)) shared.add(pkg);
        });

        // A package all of whose copies are in owner-keeping jars stays in the jar of the mod that owns its root (the mod whose own code lives under the same
        // top-level folder); the other jars lose their copy and the owner's jar is given the classes only the other copies had. Moving it to the shared library
        // would take it out of the owner's jar, and mods that list their own jar's entries (Forestry finds its plugins by scanning the jar for
        // forestry/plugins/Plugin*.class) would see none.
        Map<String, Path> keptBy = new TreeMap<>();
        Map<Path, Map<Path, List<String>>> extras = new HashMap<>(); // owner jar -> donor jar -> class entries to add
        for (String pkg : shared) {
            List<Path> candidates = owners.get(pkg);
            if (candidates == null || candidates.size() < 2 || dropped(pkg)) continue;
            // Copies that share no class are not a shaded library but two mods using one package name (Apotheosis and a plane fix both put classes
            // in "shadows"): in the shared library neither mod's annotation scan would see them (@ObjectHolder, @SidedProxy, @EventBusSubscriber)
            if (!ownerKeeping.containsAll(candidates) && !(disjoint(pkg, candidates, classNames) && Collections.disjoint(candidates, contentHashed))) continue;
            Path owner = ownerOf(candidates, packageSizes, pkg);
            if (owner == null) continue;
            keptBy.put(pkg, owner);
            Set<String> own = classNames.get(owner).get(pkg);
            for (Path other : candidates) {
                if (other.equals(owner)) continue;
                for (String name : classNames.get(other).get(pkg)) {
                    if (isModEntry(name)) continue; // stays in its own jar, relocated (relocateEntries)
                    if (!own.contains(name)) extras.computeIfAbsent(owner, k -> new HashMap<>()).computeIfAbsent(other, k -> new ArrayList<>()).add(pkg + "/" + name);
                }
            }
        }
        return new Plan(owners, packageSizes, shared, keptBy, extras);
    }

    /** An entry of a jar that moves to the shared library: a class or data file of one of the jar's shared packages, not a host package, not a mod entry. */
    private static boolean sharedEntry(String n, boolean directory, Set<String> sharedMine) {
        int slash = n.lastIndexOf('/');
        // data files of a moved package go with its classes, which read them through their own class loader (Kotlin's
        // .kotlin_builtins: without them kotlin-reflect fails with "Built-in class kotlin.Any is not found"); the jar keeps its copy
        if (directory || n.startsWith("META-INF/") || slash < 0 || !sharedMine.contains(n.substring(0, slash)) || dropped(n.substring(0, slash))) return false;
        return !isModEntry(n.substring(slash + 1)); // a mod entry stays in its own jar, relocated (relocateEntries)
    }

    /**
     * The shared library's entries and the jar whose copy each one is: one copy of a shaded library (two mods
     * shading two versions of one library, MysteriumLib in Ars Magica 2 and in Enchantment ID Extender: the older copy lacked a field the newer mod
     * reads, NoSuchFieldError in postInit), decided for the whole library ({@link #libraryWinners}); an entry only other copies have comes from the first
     * of them by file name.
     *
     * @param collected each jar's entries of its shared packages ({@link #sharedEntry})
     */
    static Map<String, Path> sharedCopies(List<Path> jars, Map<Path, Map<String, byte[]>> collected, Plan plan, List<String> libraries) {
        Map<String, Map<Path, Integer>> richness = new HashMap<>();
        for (var c : collected.entrySet()) {
            for (var e : c.getValue().entrySet()) {
                String n = e.getKey();
                if (!n.endsWith(".class")) continue;
                richness.computeIfAbsent(n.substring(0, n.lastIndexOf('/')), k -> new HashMap<>()).merge(c.getKey(), members(e.getValue()), Integer::sum);
            }
        }
        Map<String, Path> winners = libraryWinners(collected, plan, richness, libraries);
        Map<String, Path> from = new TreeMap<>();
        Set<String> fromBest = new HashSet<>();
        for (Path jar : byName(jars)) {
            Map<String, byte[]> classes = collected.get(jar);
            if (classes == null) continue;
            Set<String> mine = strippedPackages(jar, plan.packageSizes(), plan.shared(), plan.keptBy());
            mine.removeAll(plan.keptBy().keySet());
            Map<String, Boolean> best = new HashMap<>();
            for (String pkg : mine) best.put(pkg, winners.get(pkg).equals(jar));
            for (String n : classes.keySet()) {
                if (best.get(n.substring(0, n.lastIndexOf('/')))) {
                    from.put(n, jar);
                    fromBest.add(n);
                } else if (!fromBest.contains(n)) {
                    from.putIfAbsent(n, jar);
                }
            }
        }
        return from;
    }

    /** The jars in an order that does not depend on how the mods folder was listed. */
    private static List<Path> byName(java.util.Collection<Path> jars) {
        List<Path> out = new ArrayList<>(jars);
        out.sort(java.util.Comparator.comparing((Path p) -> String.valueOf(p.getFileName())).thenComparing(Path::toString));
        return out;
    }

    /**
     * The jar whose copy serves each shared package, decided per LIBRARY, not per package: a library (the shared packages under one root,
     * {@link #libraryRoot}, that the same jars hold) is served by one copy, so two versions are never mixed (picked per package, Timeless and Classics'
     * older Jackson served databind/type beside Valkyrien Skies' 2.14 for the rest). An API package's author keeps its copy ({@link #apiAuthor}). Else the
     * highest version, when the Maven metadata of every copy gives one for the same artifact ({@link #newest}); else, and between copies of one version, the
     * copy with the most declared members over the whole library; equal ones: the API's owner ({@link #bestCopy}), then the first by file name.
     *
     * @param libraries gets one line per library whose copies differ: root, winner, losers, versions, the key used and the members the winner lacks
     */
    private static Map<String, Path> libraryWinners(Map<Path, Map<String, byte[]>> collected, Plan plan, Map<String, Map<Path, Integer>> richness, List<String> libraries) {
        Map<String, Path> winners = new HashMap<>();
        Map<String, List<String>> groups = new TreeMap<>();
        Map<String, List<Path>> groupOwners = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (Path jar : byName(collected.keySet())) {
            Set<String> mine = new TreeSet<>(strippedPackages(jar, plan.packageSizes(), plan.shared(), plan.keptBy()));
            mine.removeAll(plan.keptBy().keySet());
            for (String pkg : mine) {
                if (!seen.add(pkg)) continue;
                List<Path> owners = byName(plan.owners().get(pkg));
                Path author = apiAuthor(pkg, owners, plan.packageSizes());
                if (author != null) {
                    winners.put(pkg, author);
                    continue;
                }
                StringBuilder key = new StringBuilder(libraryRoot(pkg));
                for (Path o : owners) key.append('|').append(o);
                groups.computeIfAbsent(key.toString(), k -> new ArrayList<>()).add(pkg);
                groupOwners.put(key.toString(), owners);
            }
        }
        Map<Path, Map<String, String>> pomCache = new HashMap<>();
        for (var g : groups.entrySet()) {
            List<String> pkgs = g.getValue();
            java.util.Collections.sort(pkgs);
            List<Path> owners = groupOwners.get(g.getKey());
            String root = libraryRoot(pkgs.get(0));
            Map<Path, Integer> members = new HashMap<>();
            for (String pkg : pkgs) {
                Map<Path, Integer> r = richness.get(pkg);
                if (r != null) r.forEach((jar, n) -> members.merge(jar, n, Integer::sum));
            }
            Map<Path, Map<String, String>> versions = new HashMap<>();
            for (Path o : owners) versions.put(o, mavenVersions(o, root, pomCache));
            List<Path> top = newest(owners, versions);
            Path winner = top.size() == 1 ? top.get(0) : bestCopy(pkgs.get(0), top, plan.packageSizes());
            for (Path o : top) if (members.getOrDefault(o, 0) > members.getOrDefault(winner, 0)) winner = o;
            for (String pkg : pkgs) winners.put(pkg, winner);
            boolean differ = new HashSet<>(versions.values()).size() > 1 || owners.stream().map(o -> members.getOrDefault(o, 0)).distinct().count() > 1;
            if (!differ) continue;
            String why = top.size() == owners.size() ? "members" : top.size() == 1 ? "version" : "version, then members";
            StringBuilder line = new StringBuilder(root.replace('/', '.')).append(" (").append(pkgs.size()).append(" package(s)): ")
                    .append(describe(winner, versions, members)).append(" serves it, by ").append(why).append("; over");
            Map<String, Set<String>> served = memberNames(collected.get(winner), pkgs);
            for (Path o : owners) {
                if (o.equals(winner)) continue;
                line.append(' ').append(describe(o, versions, members));
                List<String> lacking = new ArrayList<>();
                memberNames(collected.get(o), pkgs).forEach((cls, names) -> {
                    Set<String> has = served.get(cls);
                    if (has == null) return; // a class only this copy has is served from it
                    for (String n : names) if (!has.contains(n)) lacking.add(cls.replace('/', '.') + "." + n);
                });
                if (lacking.isEmpty()) continue;
                line.append(" [").append(lacking.size()).append(" member(s) the winner lacks: ").append(String.join(", ", lacking.subList(0, Math.min(3, lacking.size()))));
                line.append(lacking.size() > 3 ? ", ...]" : "]");
            }
            libraries.add(line.toString());
        }
        libraries.sort(null); // the same order every launch
        return winners;
    }

    /** {@code a.jar (json-core 2.9.10, 13 members)}: the copy as the log names it. */
    private static String describe(Path jar, Map<Path, Map<String, String>> versions, Map<Path, Integer> members) {
        StringBuilder out = new StringBuilder().append(jar.getFileName()).append(" (");
        Map<String, String> mine = versions.get(jar);
        if (mine.isEmpty()) {
            out.append("no version");
        } else {
            int n = 0;
            for (var v : mine.entrySet()) {
                if (n++ == 3) {
                    out.append(", ...");
                    break;
                }
                out.append(n > 1 ? ", " : "").append(v.getKey().substring(v.getKey().indexOf(':') + 1)).append(' ').append(v.getValue());
            }
        }
        return out.append(", ").append(members.getOrDefault(jar, 0)).append(" members)").toString();
    }

    /**
     * The copies no other copy is newer than. Only versions of one artifact ({@code group:artifact}) compare, and only of artifacts every copy names; without
     * one, or when two artifacts contradict each other (one jar's core is newer, the other's databind), all copies are returned: the versions decide nothing.
     */
    private static List<Path> newest(List<Path> owners, Map<Path, Map<String, String>> versions) {
        Set<String> common = new TreeSet<>(versions.get(owners.get(0)).keySet());
        for (Path o : owners) common.retainAll(versions.get(o).keySet());
        List<Path> top = new ArrayList<>(owners);
        for (String artifact : common) {
            String best = null;
            for (Path o : owners) {
                String v = versions.get(o).get(artifact);
                if (best == null || compareVersions(v, best) > 0) best = v;
            }
            String highest = best;
            top.removeIf(o -> compareVersions(versions.get(o).get(artifact), highest) < 0);
        }
        return top.isEmpty() ? owners : top;
    }

    /** The members other classes can use (not private, not synthetic) of a copy's classes in the packages, by class. */
    private static Map<String, Set<String>> memberNames(Map<String, byte[]> entries, List<String> pkgs) {
        Map<String, Set<String>> out = new TreeMap<>();
        if (entries == null) return out;
        Set<String> wanted = new HashSet<>(pkgs);
        for (var e : entries.entrySet()) {
            String n = e.getKey();
            if (!n.endsWith(".class") || !wanted.contains(n.substring(0, n.lastIndexOf('/')))) continue;
            Set<String> names = new TreeSet<>();
            try {
                new org.objectweb.asm.ClassReader(e.getValue()).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                    private static final int HIDDEN = org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_SYNTHETIC;

                    @Override
                    public org.objectweb.asm.FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                        if ((access & HIDDEN) == 0) names.add(name + ":" + descriptor);
                        return null;
                    }

                    @Override
                    public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                        if ((access & HIDDEN) == 0 && !name.equals("<clinit>")) names.add(name + descriptor);
                        return null;
                    }
                }, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
            } catch (RuntimeException unreadable) {
                continue;
            }
            out.put(n.substring(0, n.length() - 6), names);
        }
        return out;
    }

    /** The root naming a library: two folders ({@code kotlin/x}), three under a generic first folder ({@code com/fasterxml/jackson}); a shorter package itself. */
    static String libraryRoot(String pkg) {
        String[] seg = pkg.split("/");
        int n = GENERIC_ROOTS.contains(seg[0]) ? 3 : 2;
        return String.join("/", java.util.Arrays.copyOf(seg, Math.min(n, seg.length)));
    }

    /** The versions a jar's Maven metadata ({@code META-INF/maven/<group>/<artifact>/pom.properties}) gives for artifacts of a group under the root, by {@code group:artifact}. */
    private static Map<String, String> mavenVersions(Path jar, String root, Map<Path, Map<String, String>> cache) {
        Map<String, String> all = cache.computeIfAbsent(jar, j -> {
            Map<String, String> out = new TreeMap<>();
            try (ZipFile zip = new ZipFile(j.toFile())) {
                Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (!e.getName().startsWith("META-INF/maven/") || !e.getName().endsWith("/pom.properties")) continue;
                    java.util.Properties p = new java.util.Properties();
                    try (InputStream in = zip.getInputStream(e)) {
                        p.load(in);
                    }
                    String group = p.getProperty("groupId"), artifact = p.getProperty("artifactId"), version = p.getProperty("version");
                    if (group == null || artifact == null || version == null) continue;
                    out.merge(group.trim() + ":" + artifact.trim(), version.trim(), (a, b) -> compareVersions(a, b) >= 0 ? a : b);
                }
            } catch (IOException | IllegalArgumentException e) {
                // unreadable metadata: no version, the members decide
            }
            return out;
        });
        Map<String, String> out = new TreeMap<>();
        for (var e : all.entrySet()) {
            String group = e.getKey().substring(0, e.getKey().indexOf(':')).replace('.', '/');
            if (group.equals(root) || group.startsWith(root + "/") || root.startsWith(group + "/")) out.put(e.getKey(), e.getValue());
        }
        return out;
    }

    /** Maven's own order of versions: {@code 2.9.10 < 2.13.0}, {@code 1.2-rc1 < 1.2}, {@code 1.0 = 1.0.0}. */
    static int compareVersions(String a, String b) {
        return new org.apache.maven.artifact.versioning.ComparableVersion(a).compareTo(new org.apache.maven.artifact.versioning.ComparableVersion(b));
    }

    /**
     * What a jar loses when it runs together with another jar of the set: the members its classes use that its own copy of a shared package has and the
     * copy the game serves ({@code servedBy}'s) lacks, as {@code owner.name desc} in dotted form.
     */
    public record Conflict(Path jar, Path servedBy, List<String> members) {}

    /**
     * For an offline link check: the conflicts a launch with these jars would have in their shared packages, by {@link #resolve}'s own decision
     * ({@link #sharedCopies}). A check rates each jar against its OWN classes, because a probe's set is a download and no pack: judged by the copy that
     * wins in the whole set, a mod that works alone was rated as failing because an unrelated mod or a fork of it was downloaded too (Hbm's Nuclear Tech
     * and its forks). What a pack with both jars would break is listed here instead, beside the rating. Jars that share a mod id are alternatives, never
     * installed together: only the first of them takes part. Nothing is written.
     *
     * @param modIds the mod ids each jar declares; a jar without an entry is no alternative of any other
     */
    public static List<Conflict> conflicts(List<Path> jars, Map<Path, Set<String>> modIds) throws IOException {
        List<Path> set = withoutAlternatives(jars, modIds);
        Plan plan = plan(set, Set.of(), Set.of());
        List<Conflict> out = new ArrayList<>();
        if (plan.shared().isEmpty()) return out;
        Map<Path, Map<String, byte[]>> collected = new HashMap<>();
        for (Path jar : set) {
            Set<String> sharedMine = strippedPackages(jar, plan.packageSizes(), plan.shared(), plan.keptBy());
            sharedMine.removeAll(plan.keptBy().keySet());
            sharedMine.removeIf(SplitPackageResolver::dropped);
            if (sharedMine.isEmpty()) continue;
            Map<String, byte[]> mine = new TreeMap<>();
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (!e.getName().endsWith(".class") || !sharedEntry(e.getName(), e.isDirectory(), sharedMine)) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        mine.put(e.getName(), in.readAllBytes());
                    }
                }
            }
            collected.put(jar, mine);
        }
        Map<String, Path> from = sharedCopies(set, collected, plan, new ArrayList<>());
        for (Path jar : set) {
            Map<String, byte[]> own = collected.get(jar);
            if (own == null || own.entrySet().stream().allMatch(e -> java.util.Arrays.equals(e.getValue(), collected.get(from.get(e.getKey())).get(e.getKey())))) continue;
            Map<Path, Set<String>> lost = lostMembers(jar, own, from, collected);
            for (Path other : byName(lost.keySet())) out.add(new Conflict(jar, other, List.copyOf(lost.get(other))));
        }
        return out;
    }

    /** The jars that can be installed together: of several jars declaring one mod id (a mod and its forks, two builds of a mod) the first. */
    static List<Path> withoutAlternatives(List<Path> jars, Map<Path, Set<String>> modIds) {
        Set<String> taken = new HashSet<>();
        List<Path> out = new ArrayList<>();
        for (Path jar : jars) {
            Set<String> ids = new HashSet<>();
            for (String id : modIds.getOrDefault(jar, Set.of())) if (id != null) ids.add(id.toLowerCase(java.util.Locale.ROOT));
            if (!Collections.disjoint(taken, ids)) continue;
            taken.addAll(ids);
            out.add(jar);
        }
        return out;
    }

    /** The class headers of a jar as one view of its classes: its own copies, or the copies served to it. */
    private static final class Members {
        final String superName;
        final List<String> interfaces;
        final Set<String> declared = new HashSet<>();

        Members(byte[] bytes) {
            org.objectweb.asm.tree.ClassNode n = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(bytes).accept(n, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
            superName = n.superName;
            interfaces = n.interfaces;
            n.methods.forEach(m -> declared.add(m.name + m.desc));
            n.fields.forEach(f -> declared.add(f.name + ":" + f.desc));
        }
    }

    /**
     * The references of the jar that link against its own copies and not against the served ones, by the jar that serves the class declaring the member.
     * References of the classes the jar does not run itself (its copy lost to another jar's) do not count.
     */
    private static Map<Path, Set<String>> lostMembers(Path jar, Map<String, byte[]> own, Map<String, Path> from, Map<Path, Map<String, byte[]>> collected) throws IOException {
        Map<String, Members> mine = new HashMap<>();
        List<byte[]> run = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (!n.endsWith(".class") || n.startsWith("META-INF/")) continue;
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                try {
                    mine.put(n.substring(0, n.length() - 6), new Members(bytes));
                } catch (RuntimeException unreadable) {
                    continue; // a damaged class links nowhere: the link check itself reports it
                }
                if (!own.containsKey(n) || jar.equals(from.get(n))) run.add(bytes);
            }
        }
        Map<String, Members> served = new HashMap<>(mine);
        for (var e : from.entrySet()) {
            String name = e.getKey().substring(0, e.getKey().length() - 6);
            if (e.getValue().equals(jar) || !own.containsKey(e.getKey())) continue;
            try {
                served.put(name, new Members(collected.get(e.getValue()).get(e.getKey())));
            } catch (RuntimeException unreadable) {
                served.remove(name);
            }
        }
        // a class only another copy has can stand between a served class and the member it inherits
        java.util.function.Function<String, Members> servedOrOther = name -> served.computeIfAbsent(name, k -> {
            Path other = from.get(k + ".class");
            try {
                return other == null ? null : new Members(collected.get(other).get(k + ".class"));
            } catch (RuntimeException unreadable) {
                return null;
            }
        });
        Map<Path, Set<String>> lost = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (byte[] bytes : run) {
            org.objectweb.asm.tree.ClassNode n = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(bytes).accept(n, org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
            for (var m : n.methods) {
                for (var insn : m.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode c) lose(c.owner, c.name + c.desc, mine::get, servedOrOther, from, seen, lost);
                    else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode f) lose(f.owner, f.name + ":" + f.desc, mine::get, servedOrOther, from, seen, lost);
                    else if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) {
                        for (Object a : d.bsmArgs) {
                            if (!(a instanceof org.objectweb.asm.Handle h)) continue;
                            boolean field = h.getTag() <= org.objectweb.asm.Opcodes.H_PUTSTATIC;
                            lose(h.getOwner(), h.getName() + (field ? ":" : "") + h.getDesc(), mine::get, servedOrOther, from, seen, lost);
                        }
                    }
                }
            }
        }
        return lost;
    }

    private static void lose(String owner, String key, java.util.function.Function<String, Members> mine, java.util.function.Function<String, Members> served,
            Map<String, Path> from, Set<String> seen, Map<Path, Set<String>> lost) {
        if (!seen.add(owner + "." + key)) return;
        String declaring = declaring(owner, key, mine, new HashSet<>());
        if (declaring == null || declaring.equals(UNKNOWN) || declaring(owner, key, served, new HashSet<>()) != null) return;
        Path by = from.get(declaring + ".class");
        if (by != null) lost.computeIfAbsent(by, k -> new TreeSet<>()).add((owner + "." + key).replace('/', '.'));
    }

    /** The answer of {@link #declaring} when a supertype outside the view (Minecraft, the JDK, another mod) may declare the member. */
    private static final String UNKNOWN = "?";

    /** The class of the view that declares the member, looked up as the JVM does from {@code owner}; {@link #UNKNOWN}, or null when nothing has it. */
    private static String declaring(String owner, String key, java.util.function.Function<String, Members> view, Set<String> seen) {
        if (owner == null || !seen.add(owner)) return null;
        if (owner.equals("java/lang/Object")) return OBJECT_METHODS.contains(key.substring(0, Math.max(0, key.indexOf('(')))) ? UNKNOWN : null;
        Members c = view.apply(owner);
        if (c == null) return UNKNOWN;
        if (c.declared.contains(key)) return owner;
        if (key.startsWith("<init>")) return null; // constructors are not inherited
        boolean unknown = false;
        List<String> supers = new ArrayList<>();
        supers.add(c.superName);
        supers.addAll(c.interfaces);
        for (String s : supers) {
            String d = declaring(s, key, view, seen);
            if (UNKNOWN.equals(d)) unknown = true;
            else if (d != null) return d;
        }
        return unknown ? UNKNOWN : null;
    }

    private static final Set<String> OBJECT_METHODS = Set.of("toString", "equals", "hashCode", "clone", "finalize", "getClass", "notify", "notifyAll", "wait");

    /** Visible for tests: the decision for a package given the host's packages. */
    static boolean droppedWith(String pkg, Set<String> host) {
        if (host.contains(pkg) || HOST_PREFIXES.matcher(pkg).matches() || nativeLibraryPackages.contains(pkg) || layerPackages.contains(pkg)) return true;
        return DROP.contains(pkg) || JDK_XML.matcher(pkg).matches() || pkg.equals("org/w3c/dom") || pkg.startsWith("org/w3c/dom/")
                || pkg.equals("org/xml/sax") || pkg.startsWith("org/xml/sax/");
    }

    /** @param libraries one line per library whose copies differ: which jar's copy serves it, over which, and why (version or members) */
    record Outcome(List<Path> jars, Path sharedLibrary, Set<String> sharedPackages, List<String> libraries) {
        Outcome(List<Path> jars, Path sharedLibrary, Set<String> sharedPackages) {
            this(jars, sharedLibrary, sharedPackages, List.of());
        }
    }

    record PackageConflicts(List<Path> jars, Set<String> packages) {}

    /** Packages with class files in a jar, excluding multi-release entries and the default package. */
    static Set<String> classPackages(Path jar) throws IOException {
        Set<String> packages = new TreeSet<>();
        if (Files.isDirectory(jar)) { // a class folder (the runtime of a development run)
            try (var walk = Files.walk(jar)) {
                walk.filter(f -> f.getFileName().toString().endsWith(".class")).forEach(f -> {
                    String n = jar.relativize(f).toString().replace('\\', '/');
                    int slash = n.lastIndexOf('/');
                    if (slash > 0 && !n.startsWith("META-INF/")) packages.add(n.substring(0, slash));
                });
            }
            return packages;
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) continue;
                int slash = name.lastIndexOf('/');
                if (slash > 0) packages.add(name.substring(0, slash));
            }
        }
        return packages;
    }

    /** Mod jars whose class packages overlap the runtime jar, plus the package names that overlap. */
    static PackageConflicts findConflicts(Path runtimeJar, List<Path> candidates) throws IOException {
        Set<String> runtimePackages = classPackages(runtimeJar);
        List<Path> conflictingJars = new ArrayList<>();
        Set<String> conflictingPackages = new TreeSet<>();
        Set<Path> visited = new HashSet<>();
        for (Path candidate : candidates) {
            if (candidate.equals(runtimeJar) || !visited.add(candidate)) continue;
            Set<String> overlap = new TreeSet<>(runtimePackages);
            overlap.retainAll(classPackages(candidate));
            if (!overlap.isEmpty()) {
                conflictingJars.add(candidate);
                conflictingPackages.addAll(overlap);
            }
        }
        return new PackageConflicts(List.copyOf(conflictingJars), Set.copyOf(conflictingPackages));
    }

    static Outcome resolve(List<Path> jars, Path cacheDir) throws IOException {
        return resolve(jars, cacheDir, Set.of());
    }

    /**
     * @param ownerKeeping jars of a version whose mods look their own jar up by file (Forestry lists its jar for {@code forestry/plugins/Plugin*.class}): a
     *     package all of whose copies are in such jars stays in the jar of the mod that owns its root, which also receives the classes only the other copies had
     */
    static Outcome resolve(List<Path> jars, Path cacheDir, Set<Path> ownerKeeping) throws IOException {
        return resolve(jars, cacheDir, ownerKeeping, Set.of());
    }

    /**
     * @param contentHashed jars whose cached stripped copy must be invalidated whenever any source byte changes (native mod jars and the runtime jar)
     */
    static Outcome resolve(List<Path> jars, Path cacheDir, Set<Path> ownerKeeping, Set<Path> contentHashed) throws IOException {
        Plan plan = plan(jars, ownerKeeping, contentHashed);
        Map<String, List<Path>> owners = plan.owners();
        Map<Path, Map<String, Integer>> packageSizes = plan.packageSizes();
        Set<String> shared = plan.shared();
        Map<String, Path> keptBy = plan.keptBy();
        Map<Path, Map<Path, List<String>>> extras = plan.extras();
        if (shared.isEmpty()) return new Outcome(jars, null, shared);

        // Content-address everything so repeated launches reuse the same files.
        MessageDigest digest = sha256();
        digest.update("services-v1,resources-v1,library-v1,stamp-v1,entries-v1,author-v1,origins-v1".getBytes()); // format changes: stripped jars drop service providers that moved; the shared jar holds its packages' data files; one copy serves a whole library; an API author's copy wins over shaded ones; inputs are stamped
        for (Path jar : jars) {
            digest.update(jar.getFileName().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (contentHashed.contains(jar)) updateDigest(digest, jar);
            // a translation written again under the same name (whole after a class-only one, or the reverse) must not reuse the old stripped copy
            else digest.update(("|" + Files.size(jar) + "@" + Files.getLastModifiedTime(jar).toMillis()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        for (String pkg : shared) digest.update(pkg.getBytes());
        for (var e : keptBy.entrySet()) digest.update((e.getKey() + "@" + e.getValue().getFileName()).getBytes());
        String key = HexFormat.of().formatHex(digest.digest()).substring(0, 16);

        Path sharedJar = cacheDir.resolve("shared-apis-" + key + ".jar");
        List<Path> out = new ArrayList<>();
        List<Path> toStrip = new ArrayList<>();
        Map<Path, Path> strippedOf = new HashMap<>();
        for (Path jar : jars) {
            Set<String> mine = strippedPackages(jar, packageSizes, shared, keptBy);
            if (mine.isEmpty() && !extras.containsKey(jar)) {
                out.add(jar);
                continue;
            }
            Path stripped = cacheDir.resolve(stripExt(jar.getFileName().toString()) + "-split-" + key + ".jar");
            out.add(stripped);
            strippedOf.put(jar, stripped);
            if (!Files.exists(stripped)) toStrip.add(jar);
        }

        // Warm launch: the merged library and every stripped jar exist, so no class has to be read at all (the key names every input).
        Set<String> sharedOnly = new TreeSet<>(shared);
        sharedOnly.removeAll(keptBy.keySet());
        Path sharedLibrary = sharedOnly.isEmpty() ? null : sharedJar;
        boolean needShared = sharedLibrary != null && !Files.exists(sharedJar);
        Path librariesFile = sharedJar.resolveSibling("shared-apis-" + key + ".libraries.txt");
        if (!needShared && toStrip.isEmpty()) return new Outcome(out, sharedLibrary, sharedOnly, readLibraries(librariesFile));

        // Cold: every jar is independent. The stripped copies and the shared classes are collected in parallel and merged in jar order.
        Set<Path> toRead = new HashSet<>(toStrip);
        if (needShared) toRead.addAll(strippedOf.keySet());
        Map<Path, Map<String, byte[]>> collected = new java.util.concurrent.ConcurrentHashMap<>();
        Map<Path, IOException> failure = new java.util.concurrent.ConcurrentHashMap<>();
        jars.parallelStream().filter(toRead::contains).forEach(jar -> {
            try {
                Set<String> mine = strippedPackages(jar, packageSizes, shared, keptBy);
                Set<String> sharedMine = new HashSet<>(mine);
                sharedMine.removeAll(keptBy.keySet());
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    if (needShared) {
                        Map<String, byte[]> mineClasses = new TreeMap<>();
                        Enumeration<? extends ZipEntry> en = zip.entries();
                        while (en.hasMoreElements()) {
                            ZipEntry e = en.nextElement();
                            String n = e.getName();
                            if (!sharedEntry(n, e.isDirectory(), sharedMine)) continue;
                            try (InputStream in = zip.getInputStream(e)) {
                                mineClasses.put(n, in.readAllBytes());
                            }
                        }
                        collected.put(jar, mineClasses);
                    }
                    if (!Files.exists(strippedOf.get(jar))) {
                        copyWithout(jar, zip, strippedOf.get(jar), mine);
                        if (extras.containsKey(jar)) addExtras(strippedOf.get(jar), extras.get(jar), strippedOf);
                        relocateEntries(zip, strippedOf.get(jar), mine);
                    }
                }
            } catch (IOException e) {
                failure.put(jar, e);
            }
        });
        if (!failure.isEmpty()) throw failure.values().iterator().next();

        if (needShared) {
            Map<String, byte[]> sharedClasses = new TreeMap<>();
            List<String> libraries = new ArrayList<>();
            Map<String, Path> origins = new TreeMap<>();
            sharedCopies(jars, collected, plan, libraries).forEach((n, from) -> {
                sharedClasses.put(n, collected.get(from).get(n));
                if (!n.endsWith(".class")) return;
                // the mod whose own code it is, also when the copy served is the one another mod bundles
                List<Path> holders = new ArrayList<>();
                for (Path jar : jars) if (collected.containsKey(jar) && collected.get(jar).containsKey(n)) holders.add(jar);
                Path owner = ownerOf(holders, packageSizes, n.substring(0, n.lastIndexOf('/')));
                origins.put(n, strippedOf.get(owner != null ? owner : from));
            });
            sharedClasses.put(MOVED_CLASSES, movedClasses(origins));
            Manifest m = new Manifest();
            m.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
            m.getMainAttributes().putValue("FMLModType", "GAMELIBRARY");
            m.getMainAttributes().putValue("Automatic-Module-Name", "legacyconnector.shared.apis");
            Files.write(librariesFile, libraries);
            writeJar(sharedJar, m, sharedClasses);
            return new Outcome(out, sharedLibrary, sharedOnly, libraries);
        }
        return new Outcome(out, sharedLibrary, sharedOnly, readLibraries(librariesFile));
    }

    private static List<String> readLibraries(Path file) throws IOException {
        return Files.isRegularFile(file) ? Files.readAllLines(file) : List.of();
    }

    private static void updateDigest(MessageDigest digest, Path path) throws IOException {
        digest.update(Long.toString(Files.size(path)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buffer = new byte[1 << 16];
            int count;
            while ((count = input.read(buffer)) > 0) digest.update(buffer, 0, count);
        }
    }

    private static final String ENTRY_SUFFIX = "_LcModEntry";

    /** A generated mod entry class ({@code <Main>_LcModEntry}, ModConstructors1201): the class FML finds the jar's {@code @Mod} on. */
    private static boolean isModEntry(String simpleClassFile) {
        return simpleClassFile.endsWith(ENTRY_SUFFIX + ".class");
    }

    /**
     * Where a mod entry goes when its package leaves the jar: a package of its own, named after the main class, so no other jar has it. The runtime
     * finds it from the main class under this name too ({@code Early1201.modEntryOf}, {@code ModAnnotationCompat}); keep the three in step.
     */
    static String relocatedEntry(String entryInternalName) {
        String main = entryInternalName.substring(0, entryInternalName.length() - ENTRY_SUFFIX.length());
        int slash = main.lastIndexOf('/');
        return "legacyconnector_entry/" + main.replace('/', '_') + "/" + main.substring(slash + 1) + ENTRY_SUFFIX;
    }

    /**
     * The jar's own mod entries in packages it loses (ProjectRed's modules each keep their main class in {@code mrtjp/projectred}, so the package goes
     * to one of them): FML wants the {@code @Mod} class in the mod's own file ("contains mod entrypoint class ... which does not exist or is not in the
     * same file"), so each entry is written back under {@link #relocatedEntry}. It only constructs the main class (public, with a public
     * constructor: FML's rule), which is reachable from another package and module.
     */
    private static void relocateEntries(ZipFile zip, Path target, Set<String> packages) throws IOException {
        Map<String, byte[]> add = new TreeMap<>();
        Enumeration<? extends ZipEntry> names = zip.entries();
        while (names.hasMoreElements()) {
            String n = names.nextElement().getName();
            int slash = n.lastIndexOf('/');
            if (slash <= 0 || !packages.contains(n.substring(0, slash)) || !isModEntry(n.substring(slash + 1))) continue;
            String from = n.substring(0, n.length() - 6);
            String to = relocatedEntry(from);
            try (InputStream in = zip.getInputStream(zip.getEntry(n))) {
                org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(in.readAllBytes());
                org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
                reader.accept(new org.objectweb.asm.commons.ClassRemapper(writer, new org.objectweb.asm.commons.SimpleRemapper(from, to)), 0);
                add.put(to + ".class", writer.toByteArray());
            }
        }
        if (add.isEmpty()) return;
        try (java.nio.file.FileSystem fs = java.nio.file.FileSystems.newFileSystem(target)) {
            for (var e : add.entrySet()) {
                Path entry = fs.getPath("/" + e.getKey());
                Files.createDirectories(entry.getParent());
                Files.write(entry, e.getValue());
            }
        }
    }

    /**
     * In a jar that holds classes of other jars: a line per class, its name, a tab and the file name of the jar whose class it is. Java gives a package
     * to one module, so the runtime can not tell from the module which mod such a class belongs to ({@code core.MovedClasses} reads the list).
     */
    static final String MOVED_CLASSES = "META-INF/legacyconnector/moved-classes.txt";

    private static byte[] movedClasses(Map<String, Path> origins) {
        StringBuilder out = new StringBuilder();
        new TreeMap<>(origins).forEach((entry, jar) -> out.append(entry, 0, entry.length() - 6).append('\t').append(jar.getFileName()).append('\n'));
        return out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Adds the class entries of the donor jars to the jar (a copy made by {@link #copyWithout}), and the list of whose they are. */
    private static void addExtras(Path target, Map<Path, List<String>> donors, Map<Path, Path> strippedOf) throws IOException {
        Map<String, byte[]> add = new TreeMap<>();
        Map<String, Path> origins = new TreeMap<>();
        for (var d : donors.entrySet()) {
            try (ZipFile zip = new ZipFile(d.getKey().toFile())) {
                for (String n : d.getValue()) {
                    ZipEntry e = zip.getEntry(n);
                    if (e == null) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        if (add.putIfAbsent(n, in.readAllBytes()) == null && n.endsWith(".class")) origins.put(n, strippedOf.get(d.getKey()));
                    }
                }
            }
        }
        add.put(MOVED_CLASSES, movedClasses(origins));
        try (java.nio.file.FileSystem fs = java.nio.file.FileSystems.newFileSystem(target)) {
            for (var e : add.entrySet()) {
                Path entry = fs.getPath("/" + e.getKey());
                if (entry.getParent() != null) Files.createDirectories(entry.getParent());
                Files.write(entry, e.getValue());
            }
        }
    }

    /** Whether no class file of the package is in two of the jars ({@code package-info} aside). */
    private static boolean disjoint(String pkg, List<Path> candidates, Map<Path, Map<String, Set<String>>> classNames) {
        Set<String> seen = new HashSet<>();
        for (Path jar : candidates) {
            for (String name : classNames.get(jar).get(pkg)) {
                if (!name.equals("package-info.class") && !seen.add(name)) return false;
            }
        }
        return true;
    }

    /** The packages of {@code jar} that are shared and not kept by it: the ones its translated copy loses. */
    private static Set<String> strippedPackages(Path jar, Map<Path, Map<String, Integer>> packageSizes, Set<String> shared, Map<String, Path> keptBy) {
        Set<String> mine = new HashSet<>(packageSizes.get(jar).keySet());
        mine.retainAll(shared);
        mine.removeIf(pkg -> jar.equals(keptBy.get(pkg)));
        return mine;
    }

    /** The jar that owns the root of the package (most classes outside {@code api} packages under the same top-level folder), or null when none does. */
    private static Path ownerOf(List<Path> candidates, Map<Path, Map<String, Integer>> packageSizes, String pkg) {
        String root = pkg.indexOf('/') > 0 ? pkg.substring(0, pkg.indexOf('/') + 1) : pkg + "/";
        Path owner = null;
        int ownerClasses = 0;
        for (Path jar : candidates) {
            int own = 0;
            for (var e : packageSizes.get(jar).entrySet()) {
                if (e.getKey().startsWith(root) && !e.getKey().contains("/api")) own += e.getValue();
            }
            if (own > ownerClasses) {
                owner = jar;
                ownerClasses = own;
            }
        }
        return owner;
    }

    /** First folders too generic to say which mod an API belongs to ({@code com/}, {@code net/}...). */
    private static final Set<String> GENERIC_ROOTS = Set.of("com", "net", "org", "io", "de", "me", "dev", "uk", "fr", "ru", "cn", "jp", "it", "nl",
            "info", "xyz", "team", "ca", "au", "eu", "pl", "br", "tk", "cz", "se", "fi", "es", "at", "ch", "be", "us", "co");

    /**
     * The jar of the mod an API package belongs to: for {@code <root>/api/...} the one candidate with its own code under {@code <root>/} outside the
     * API (Mekanism ships {@code mekanism/api} next to {@code mekanism/common}); null when the root is generic, no candidate or more than one has such
     * code. Its copy is the API the mod's own code was compiled against: an older copy another mod shaded (Pipez 1.16 carries Mekanism's 10.0 API,
     * where ChemicalInfuserRecipe had another super class) may declare more members and must not replace it (VerifyError in Mekanism's machines).
     */
    static Path apiAuthor(String pkg, List<Path> candidates, Map<Path, Map<String, Integer>> packageSizes) {
        int api = pkg.indexOf("/api");
        if (api <= 0 || !(pkg.length() == api + 4 || pkg.charAt(api + 4) == '/')) return null;
        String root = pkg.substring(0, api);
        if (root.indexOf('/') < 0 && GENERIC_ROOTS.contains(root)) return null;
        String prefix = root + "/";
        String apiPrefix = root + "/api";
        Path author = null;
        for (Path jar : candidates) {
            Map<String, Integer> sizes = packageSizes.get(jar);
            if (sizes == null) continue;
            boolean own = false;
            for (String p : sizes.keySet()) {
                if (p.startsWith(prefix) && !(p.equals(apiPrefix) || p.startsWith(apiPrefix + "/"))) {
                    own = true;
                    break;
                }
            }
            if (!own) continue;
            if (author != null) return null;
            author = jar;
        }
        return author;
    }

    /** Declared fields plus methods of a class file (0 when it cannot be read). */
    private static int members(byte[] bytes) {
        try {
            int[] n = {0};
            new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                    n[0]++;
                    return null;
                }

                @Override
                public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    n[0]++;
                    return null;
                }
            }, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
            return n[0];
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /**
     * The authoritative copy of a shared package: the jar of the mod that owns the API (it also has non-shared code
     * under the same root, e.g. {@code forestry/core} next to {@code forestry/api}), else the largest copy. Shaded
     * copies in other mods are often outdated versions of the API.
     */
    private static Path bestCopy(String pkg, List<Path> candidates, Map<Path, Map<String, Integer>> packageSizes) {
        String root = pkg.indexOf('/') > 0 ? pkg.substring(0, pkg.indexOf('/') + 1) : pkg + "/";
        Path owner = null;
        int ownerClasses = 0;
        for (Path jar : candidates) {
            int own = 0;
            for (var e : packageSizes.get(jar).entrySet()) {
                if (e.getKey().startsWith(root) && !e.getKey().contains("/api")) own += e.getValue();
            }
            if (own > ownerClasses) {
                owner = jar;
                ownerClasses = own;
            }
        }
        if (owner != null) return owner;
        return candidates.stream().max((a, b) -> Integer.compare(packageSizes.get(a).get(pkg), packageSizes.get(b).get(pkg))).orElseThrow();
    }

    /**
     * The jar without the classes of the packages: a byte copy of the file whose entries are then deleted in place, which keeps every
     * remaining entry as it is (no inflating and deflating of the 100 MB of textures and sounds a big mod jar holds); streaming a new jar
     * is the fallback.
     */
    private static void copyWithout(Path jar, ZipFile zip, Path target, Set<String> packages) throws IOException {
        List<String> doomed = new ArrayList<>();
        List<String> services = new ArrayList<>();
        Enumeration<? extends ZipEntry> names = zip.entries();
        while (names.hasMoreElements()) {
            String n = names.nextElement().getName();
            int slash = n.lastIndexOf('/');
            if (n.endsWith(".class") && slash > 0 && packages.contains(n.substring(0, slash))) doomed.add(n);
            else if (n.startsWith(SERVICES) && !n.endsWith("/")) services.add(n);
        }
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.copy(jar, tmp, StandardCopyOption.REPLACE_EXISTING);
            try (java.nio.file.FileSystem fs = java.nio.file.FileSystems.newFileSystem(tmp)) {
                for (String n : doomed) Files.deleteIfExists(fs.getPath("/" + n));
                for (String n : services) {
                    Path file = fs.getPath("/" + n);
                    byte[] kept = withoutProviders(Files.readAllBytes(file), packages);
                    if (kept == null) Files.delete(file);
                    else if (kept.length != Files.size(file)) Files.write(file, kept);
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(tmp);
            streamWithout(zip, target, packages);
        }
    }

    private static final String SERVICES = "META-INF/services/";

    /**
     * A service file without the providers whose classes moved to the shared library (a module's provider has to be in the module itself, so a
     * stripped jar that kept the line fails to resolve: "Provider class ... not in JAR file"); null when no provider is left.
     */
    static byte[] withoutProviders(byte[] file, Set<String> packages) {
        String text = new String(file, java.nio.charset.StandardCharsets.UTF_8);
        StringBuilder out = new StringBuilder();
        boolean any = false;
        for (String line : text.split("\\R", -1)) {
            String name = line;
            int hash = name.indexOf('#');
            if (hash >= 0) name = name.substring(0, hash);
            name = name.trim();
            if (!name.isEmpty()) {
                int dot = name.lastIndexOf('.');
                if (dot > 0 && packages.contains(name.substring(0, dot).replace('.', '/'))) continue;
                any = true;
            }
            out.append(line).append(System.lineSeparator());
        }
        if (!any) return null;
        return out.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void streamWithout(ZipFile zip, Path target, Set<String> packages) throws IOException {
        Manifest manifest = null;
        ZipEntry manifestEntry = zip.getEntry(JarFile.MANIFEST_NAME);
        if (manifestEntry != null) {
            try (InputStream in = zip.getInputStream(manifestEntry)) {
                manifest = new Manifest(in);
            }
        }
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream os = new java.io.BufferedOutputStream(Files.newOutputStream(tmp), 1 << 16);
                JarOutputStream jos = new JarOutputStream(os, manifest == null ? new Manifest() : manifest)) {
            jos.setLevel(java.util.zip.Deflater.BEST_SPEED); // a cache file: size does not matter
            Set<String> seen = new HashSet<>();
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (n.equals(JarFile.MANIFEST_NAME) || !seen.add(n)) continue;
                if (e.isDirectory()) { // kept: a mod mounting a folder of its own jar looks the folder entry up
                    ZipEntry d = new ZipEntry(n);
                    d.setTime(0);
                    jos.putNextEntry(d);
                    jos.closeEntry();
                    continue;
                }
                int slash = n.lastIndexOf('/');
                if (n.endsWith(".class") && slash > 0 && packages.contains(n.substring(0, slash))) continue;
                byte[] replaced = null;
                if (n.startsWith(SERVICES)) {
                    try (InputStream in = zip.getInputStream(e)) {
                        replaced = withoutProviders(in.readAllBytes(), packages);
                    }
                    if (replaced == null) continue;
                }
                ZipEntry z = new ZipEntry(n);
                z.setTime(0);
                jos.putNextEntry(z);
                if (replaced != null) {
                    jos.write(replaced);
                } else {
                    try (InputStream in = zip.getInputStream(e)) {
                        in.transferTo(jos);
                    }
                }
                jos.closeEntry();
            }
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void writeJar(Path target, Manifest manifest, Map<String, byte[]> entries) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream os = new java.io.BufferedOutputStream(Files.newOutputStream(tmp), 1 << 16); JarOutputStream jos = new JarOutputStream(os, manifest)) {
            jos.setLevel(java.util.zip.Deflater.BEST_SPEED); // a cache file read once per class: size does not matter
            for (var e : entries.entrySet()) {
                ZipEntry z = new ZipEntry(e.getKey());
                z.setTime(0);
                jos.putNextEntry(z);
                jos.write(e.getValue());
                jos.closeEntry();
            }
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static String stripExt(String s) {
        return s.endsWith(".jar") ? s.substring(0, s.length() - 4) : s;
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
