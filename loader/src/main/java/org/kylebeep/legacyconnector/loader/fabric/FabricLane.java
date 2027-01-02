package org.kylebeep.legacyconnector.loader.fabric;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.ArchiveBudget;
import org.kylebeep.legacyconnector.loader.ArchivePaths;
import org.kylebeep.legacyconnector.loader.ConnectorPlaceholder;
import org.kylebeep.legacyconnector.loader.SetAnswers1201;
import org.kylebeep.legacyconnector.loader.LoaderFlags;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.tools.ToolTemp;
import org.kylebeep.legacyconnector.loader.transform.NativeClasses1201;
import org.kylebeep.legacyconnector.loader.transform.TranslationDeps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric mods of Minecraft 1.20.1, and first steps for 1.19.2, 1.18.2 and 1.16.5 ({@link FabricSource}), in the game (docs/wiki/Fabric-1.20.1.md; all on by
 * default, {@code versions.fabric1201=false} and so on turn one off). The jars of {@code mods/fabric-1.20.1/} (and {@code mods/fabric-1.19.2/}, {@code mods/fabric-1.18.2/}, {@code mods/fabric-1.16.5/}) are translated into the cache and handed to Sinytra Connector through its {@code connector.additionalModLocations} setting,
 * which it reads after every mod locator has run, so in the same launch. Connector and Forgified Fabric API are the player's to install.
 */
public final class FabricLane {
    /** {@code mods/fabric-1.20.1/}: Connector reads {@code mods/} itself only, so it never sees the untranslated jars here. */
    public static final String FOLDER = FabricSource.MC_1_20_1.folder;
    public static final String CONFIG_KEY = FabricSource.MC_1_20_1.configKey;
    static final String LEAVE_OUT_KEY = CONFIG_KEY + ".leaveOutFailed";
    /** Connector's own setting: files or folders with more Fabric mods, separated by commas. */
    static final String CONNECTOR_LOCATIONS = "connector.additionalModLocations";
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    /** Limits for what is only looked at: a text file, a class, the classes of one jar. */
    static final long MAX_TEXT = 64L << 20;
    private static final long MAX_CLASS = 16L << 20, MAX_CLASSES = 512L << 20;

    private static volatile boolean leaveOutFailed = true;
    private Set<String> hostNames;

    /** Lines for the report: jars not loaded, and what became of the others. */
    public final List<String> notLoaded = new ArrayList<>(), loaded = new ArrayList<>();
    /** The lines of {@link #notLoaded} the player can do something about, for the game's own list of loading problems. */
    public final List<String> notices = new ArrayList<>();
    /** Lines for the game's loading errors: jars left in {@code mods/} that stop the start, each saying where it belongs. */
    public final List<String> errors = new ArrayList<>();
    /** The jars of older versions that could not be moved out of {@code mods/}. */
    private final List<String> stuck = new ArrayList<>();
    /** {@code id=version} of the translated mods older than 1.20.1, for the runtime. */
    public final List<String> olderSources = new ArrayList<>();
    private final List<Path> jars = new ArrayList<>();
    private final Map<Path, FabricSource> sources = new HashMap<>();
    private final FabricNameTable table;
    /** Ids of the mods installed for 1.21.1 (as {@link #key}), those nested in Fabric mods included, to the file they come from. */
    private final Map<String, String> installed = new HashMap<>();
    /** Ids of the jars that were left out, to the file. */
    private final Map<String, String> refused = new HashMap<>();
    /** The jars of {@code mods/} itself that are installed for 1.21.1; what they nest is only read when a dependency is missing. */
    private final List<Path> installedJars = new ArrayList<>();
    /** Per jar: the ids of its nested jars that are left out, and why. */
    private final Map<Path, Map<String, String>> leftOut = new HashMap<>();
    private boolean connector;
    private Path fabricApi, connectorJar;
    /** How many of the jars the last {@link #run} translated (the others came from the cache). */
    int translated;

    public FabricLane() {
        this(null);
    }

    /** @param table the name table instead of the packed one (tests) */
    FabricLane(FabricNameTable table) {
        this.table = table;
    }

    public static void configure(Properties config) {
        FabricSource.configure(config);
        leaveOutFailed = !"false".equalsIgnoreCase(config.getProperty(LEAVE_OUT_KEY, "").trim());
    }

    /** Whether the lane is on for any version. */
    public static boolean enabled() {
        return java.util.Arrays.stream(FabricSource.values()).anyMatch(FabricSource::enabled);
    }

    /** What the report adds for a Fabric jar the lane would take if it were on; empty for any other. */
    public static String hint(Path jar) {
        FabricMetadata meta = FabricMetadata.of(jar);
        FabricSource off = meta == null || meta.source(true) != null ? null : meta.source(false);
        return off != null ? "; " + off.configKey + "=true turns on the experimental translation of Fabric " + off.mc
                + " mods (they need Sinytra Connector and Forgified Fabric API for Minecraft 1.21.1)" : "";
    }

    /**
     * Finds the lane's jars, before the scan of the legacy jars and before Connector looks into {@code mods/}: a Fabric jar of an old version there is moved into the
     * version's folder ({@code sort}, {@code legacy.autoSortMods}).
     */
    public void collect(Path modsDir, boolean sort) {
        if (!enabled()) {
            placeholders(modsDir, sort); // only says what to switch on
            return;
        }
        String loader = FabricLibraryHints.connectorLoader(archives(modsDir));
        List<Path> open = new ArrayList<>(); // jars for 1.20.1 that admit 1.21.1 too
        Map<Path, String> unreadable = new LinkedHashMap<>(); // jars Connector cannot load that are not the lane's
        for (Path jar : archives(modsDir)) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                if (text(zip, "META-INF/services/net.neoforged.neoforgespi.locating.IDependencyLocator").contains("org.sinytra.connector")) {
                    connector = true;
                    connectorJar = jar;
                }
                String toml = text(zip, "META-INF/neoforge.mods.toml");
                if (toml.contains("\"fabric_api\"") && toml.contains("Forgified Fabric API")) fabricApi = jar;
                for (String id : org.kylebeep.legacyconnector.loader.ModsToml.modIds(toml)) installed.put(key(id), jar.getFileName().toString());
                // a jar with a Forge or NeoForge part is that lane's
                if ((!toml.isEmpty() || zip.getEntry("META-INF/mods.toml") != null) && !ConnectorPlaceholder.is(zip)) continue;
            } catch (IOException | RuntimeException e) {
                continue; // an unreadable archive is reported by the scan
            }
            installedJars.add(jar);
            FabricMetadata meta = FabricMetadata.of(jar);
            if (meta == null) continue;
            String tooNew = FabricLibraryHints.tooNew(jar, meta, loader);
            if (tooNew != null) {
                // Connector leaves it out with a line that names neither the jar nor the reason; it counts as not installed
                unreadable.put(jar, tooNew);
                continue;
            }
            FabricSource source = meta.source(true);
            if (source == null) {
                if (meta.openRange()) open.add(jar);
                for (String id : FabricLibraries.ids(meta)) installed.put(key(id), jar.getFileName().toString());
                for (String id : FabricLibraries.nestedIds(jar)) installed.putIfAbsent(key(id), jar.getFileName().toString());
                continue;
            }
            Path target = modsDir.resolve(source.folder).resolve(jar.getFileName());
            String why = !sort ? "legacy.autoSortMods=false" : Files.exists(target) ? "a file of that name is already there" : null;
            if (why == null) {
                try {
                    Files.createDirectories(target.getParent());
                    Files.move(jar, target);
                    LOG.info("Legacy Connector: moved {} (a Fabric mod for Minecraft {}) into mods/{}/", jar.getFileName(), source.mc, source.folder);
                    continue;
                } catch (IOException | RuntimeException e) {
                    why = e.toString();
                }
            }
            refuse(jar, "a Fabric mod for Minecraft " + source.mc + " is translated from mods/" + source.folder + "/ only; move it there yourself (" + why + ")");
            stays(jar, source, why);
        }
        placeholders(modsDir, sort);
        // Connector reads every jar of mods/ itself and stops at the Minecraft version, in words that name no folder: said as an error beside it
        for (String line : stuck) {
            LOG.error("Legacy Connector: {}", line);
            (connector ? errors : notices).add(line);
        }
        Map<String, Path> byId = new HashMap<>();
        for (FabricSource source : FabricSource.values()) if (source.enabled()) collect(modsDir, source, loader, byId);
        for (Path jar : List.copyOf(jars)) libraries(jar);
        // about Connector's own jars the lane speaks only where the player uses it: it has a jar of its own, or a version was switched on
        if (!jars.isEmpty() || java.util.Arrays.stream(FabricSource.values()).anyMatch(s -> !s.byDefault && s.enabled())) {
            if (FabricSource.MC_1_20_1.enabled()) for (Path jar : open) olderNames(jar);
            unreadable.forEach((jar, why) -> {
                refuse(jar, why);
                notices.add(why);
            });
        }
    }

    /**
     * A Fabric mod with a placeholder {@code mods.toml} looks like a Forge mod, so it is put where the Forge mods of its version go ({@code mods/1.20.1/}) as
     * often as anywhere. From there it goes to the Fabric folder like one in {@code mods/}; one whose version is switched off stays, with what to do.
     */
    private void placeholders(Path modsDir, boolean sort) {
        for (FabricSource source : FabricSource.values()) {
            for (Path dir : List.of(modsDir.resolve(source.mc), modsDir)) {
                for (Path jar : archives(dir)) {
                    if (!ConnectorPlaceholder.is(jar)) continue;
                    FabricMetadata meta = FabricMetadata.of(jar);
                    if (meta == null || !meta.isFor(source, !dir.equals(modsDir))) continue;
                    if (!source.enabled()) {
                        String native121 = installed.get(key(meta.id()));
                        String line = jar.getFileName() + ": a Fabric mod for Minecraft " + source.mc + " (its mods.toml only asks for Sinytra Connector)"
                                + (native121 != null ? "; the mod is installed for Minecraft 1.21.1 (" + native121 + "), so remove this jar"
                                : ": if the mod has a build for Minecraft 1.21.1, install that instead; otherwise set " + source.configKey
                                + "=true in config/legacyconnector.properties and install Sinytra Connector and Forgified Fabric API for Minecraft 1.21.1");
                        LOG.warn("Legacy Connector: {}", line);
                        notices.add(line);
                    } else if (!dir.equals(modsDir)) {
                        Path target = modsDir.resolve(source.folder).resolve(jar.getFileName());
                        String why = !sort ? "legacy.autoSortMods=false" : Files.exists(target) ? "a file of that name is already there" : null;
                        if (why == null) {
                            try {
                                Files.createDirectories(target.getParent());
                                Files.move(jar, target);
                                LOG.info("Legacy Connector: moved {} (a Fabric mod for Minecraft {}) into mods/{}/", jar.getFileName(), source.mc, source.folder);
                                continue;
                            } catch (IOException | RuntimeException e) {
                                why = e.toString();
                            }
                        }
                        refuse(jar, "a Fabric mod for Minecraft " + source.mc + " is translated from mods/" + source.folder + "/ only; move it there yourself (" + why + ")");
                    }
                }
            }
        }
    }

    /** The jars of one version's folder. */
    private void collect(Path modsDir, FabricSource source, String loader, Map<String, Path> byId) {
        for (Path jar : archives(modsDir.resolve(source.folder))) {
            FabricMetadata meta = FabricMetadata.of(jar);
            if (meta == null) refuse(jar, "no fabric.mod.json that can be read");
            else if (!meta.isFor(source, true)) refuse(jar, "its fabric.mod.json is for another Minecraft version than " + source.mc);
            else if (FabricLibraryHints.tooNew(jar, meta, loader) != null) {
                String tooNew = FabricLibraryHints.tooNew(jar, meta, loader);
                refuse(jar, tooNew);
                notices.add(tooNew);
            } else if (key(meta.id()).equals("fabric_api") || key(meta.id()).equals("fabric")) {
                refuse(jar, "Fabric API for Minecraft " + source.mc + "; Forgified Fabric API for 1.21.1 takes its place");
            } else if (installed.containsKey(key(meta.id()))) refuse(jar, "the mod is installed for Minecraft 1.21.1 (" + installed.get(key(meta.id())) + "), which is used");
            else {
                Path other = byId.get(key(meta.id()));
                if (other != null) {
                    // two downloads of one mod: the one for the newer Minecraft (fewer steps), else the newer one, like the duplicate rule of the other versions
                    boolean newer = sources.get(other) == source && FabricVersions.compare(meta.version(), FabricMetadata.of(other).version()) > 0;
                    refuse(newer ? other : jar, "the same mod as " + (newer ? jar : other).getFileName() + ", which is used");
                    if (!newer) continue;
                    jars.remove(other);
                }
                byId.put(key(meta.id()), jar);
                jars.add(jar);
                sources.put(jar, source);
            }
        }
    }

    /**
     * What becomes of the libraries a jar carries or needs: a nested one that is installed for 1.21.1 is left out, as a mod of the folder is; one whose copy for
     * 1.20.1 cannot be used ({@code replaced-libraries.tsv}) must be installed, otherwise the jar stays out with a line that says so (Connector would stop the
     * whole game at the missing dependency).
     */
    private void libraries(Path jar) {
        FabricMetadata meta = FabricMetadata.of(jar);
        Set<String> nested = FabricLibraries.nestedIds(jar), missing = new TreeSet<>();
        Map<String, String> out = new java.util.TreeMap<>();
        for (String id : nested) {
            String file = installed.get(key(id));
            FabricLibraries.Library replaced = FabricLibraries.replaced(id);
            if (file != null) out.put(id, file + " is used");
            else if (replaced != null && replaced.nested()) {
                // a module the library no longer has beside its others: no copy of the old one can take its place
                if (installed.keySet().stream().anyMatch(i -> replaced.id().matcher(i.replace('_', '-')).matches())) out.put(id, replaced.name() + " for 1.21.1 is used");
                else missing.add(replaced.name());
            }
        }
        for (String id : meta == null ? Set.<String>of() : meta.depends()) {
            FabricLibraries.Library replaced = FabricLibraries.replaced(id);
            if (replaced == null || installed.containsKey(key(id)) || nested.contains(id) || jars.stream().anyMatch(j -> {
                FabricMetadata other = FabricMetadata.of(j);
                return other != null && FabricLibraries.ids(other).contains(id);
            })) continue;
            missing.add(replaced.name());
        }
        if (!missing.isEmpty()) {
            jars.remove(jar);
            refuse(jar, "it needs " + String.join(" and ", missing) + ": install the version for Minecraft 1.21.1 (Fabric) in mods/");
        } else leftOut.put(jar, out);
    }

    private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile("\\b(?:class|method|field)_[0-9]+\\b");

    /**
     * A jar that says it runs on 1.20.1 and on 1.21.1 ({@code >=1.20}) is Connector's. When its code names things of 1.20.1 that 1.21.1 does not have, by the
     * list in Connector's own jar, the report says where to put it instead.
     */
    private void olderNames(Path jar) {
        if (connectorJar == null) return;
        try {
            if (hostNames == null) {
                hostNames = new HashSet<>();
                try (ZipFile zip = new ZipFile(connectorJar.toFile())) {
                    for (var m = NAME.matcher(text(zip, "mappings/mappings.tiny")); m.find(); ) hostNames.add(m.group());
                }
            }
            if (hostNames.isEmpty()) return;
            Set<String> gone = new TreeSet<>();
            ArchiveBudget budget = new ArchiveBudget(MAX_CLASS, MAX_CLASSES);
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    if (!e.getName().endsWith(".class")) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        for (var m = NAME.matcher(new String(budget.read(in), StandardCharsets.ISO_8859_1)); m.find(); ) if (!hostNames.contains(m.group())) gone.add(m.group());
                    }
                }
            }
            if (gone.isEmpty()) return;
            String line = jar.getFileName() + ": left to Sinytra Connector, because it says it runs on Minecraft 1.21.1 too, but it uses " + gone.size()
                    + " names of 1.20.1 that 1.21.1 does not have; if it does not work, move it into mods/" + FOLDER + "/";
            LOG.warn("Legacy Connector: {}", line);
            loaded.add(line);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not look for the names {} uses", jar.getFileName(), e);
        }
    }

    /** One jar of the set and its cache folder: the translated jar, {@code deps.txt} (written last), {@code facts.txt}, {@code report.txt}. */
    private record Entry(Path jar, String digest, Path dir) {
        Path output() {
            return dir.resolve("mods").resolve(jar.getFileName().toString());
        }

        Path facts() {
            return dir.resolve("facts.txt");
        }

        Path deps() {
            return dir.resolve("deps.txt");
        }

        Path report() {
            return dir.resolve("report.txt");
        }
    }

    /**
     * Translates the collected jars (or takes them from the cache) and tells Connector where they are. Never throws: a failure is a report line. A jar is
     * translated again when it, this build or an answer it got about the other jars and the native mods changed ({@link TranslationDeps}).
     */
    public void run(Path cacheDir, ShimIndex shim, List<Path> nativeMods, String buildId) {
        if (jars.isEmpty()) return;
        if (!connector || fabricApi == null) {
            String need = connector ? "Forgified Fabric API" : fabricApi != null ? "Sinytra Connector" : "Sinytra Connector and Forgified Fabric API";
            List<String> names = jars.stream().map(j -> j.getFileName().toString()).toList();
            for (Path jar : jars) notLoaded.add(jar.getFileName() + ": a Fabric mod: install " + need + " for Minecraft 1.21.1 to load it");
            String line = "Fabric mods of an older Minecraft are not loaded: install " + need + " for Minecraft 1.21.1 (" + String.join(", ", names) + ")";
            LOG.warn("Legacy Connector: {}", line);
            notices.add(line);
            return;
        }
        if (leaveOutFailed) failedStarts(cacheDir.toAbsolutePath().getParent(), nativeMods, buildId);
        broughtLibraries(cacheDir, nativeMods, buildId);
        unmetDependencies(nativeMods);
        if (jars.isEmpty()) return;
        Path work = null;
        try (GameCode game = GameCode.installed()) {
            Path root = Files.createDirectories(cacheDir.resolve("fabric"));
            Set<Path> used = new HashSet<>();
            // the modules of Fabric API, and what the native mods' mixins add: kept until one of those jars changes
            Path api = root.resolve("api-" + stamp(List.of(fabricApi)));
            used.add(api);
            List<Path> natives = new ArrayList<>(nativeMods);
            natives.addAll(unpacked(fabricApi, api));
            for (Path jar : nativeMods) {
                if (!FabricLibraries.is(jar)) continue;
                // the libraries in an installed Fabric mod (Cardinal Components is only a jar of jars): a mod links against them as against the mod itself
                Path dir = root.resolve("nested-" + stamp(List.of(jar)));
                used.add(dir);
                natives.addAll(unpacked(jar, dir));
            }
            NativeClasses1201.setJars(natives, names(connectorJar)); // the scan of the legacy jars sets its own list again after this
            List<Path> read = new ArrayList<>(natives);
            read.add(connectorJar); // the names
            Path nativeFactsFile = root.resolve("native-" + hash(buildId + "|" + stamp(read)) + ".txt");
            used.add(nativeFactsFile);
            Map<String, ClassInfo> platform = null;
            FabricFacts nativeFacts = FabricFacts.read(nativeFactsFile);
            if (nativeFacts == null) {
                platform = mixinAdditions(natives);
                nativeFacts = FabricFacts.of(platform.values(), null);
                nativeFacts.write(nativeFactsFile);
            }

            // a library the set brings itself changes how every jar of the set is translated (FabricTranslator.useOwnLibraries)
            Set<String> ownLibraries = new java.util.TreeSet<>();
            Set<String> shipped = new java.util.TreeSet<>(); // and so do some classes it ships, nested ones too (FabricTranslator.setWide)
            for (Path jar : jars) shipped.addAll(FabricTranslator.setWide(jar));
            for (Path jar : jars) {
                FabricMetadata meta = FabricMetadata.of(jar);
                if (meta != null && org.kylebeep.legacyconnector.loader.NativeLibraries1201.table().containsKey(meta.id())) ownLibraries.add(meta.id());
            }

            List<Entry> entries = new ArrayList<>();
            for (Path jar : jars) {
                String digest = digest(jar);
                Path dir = root.resolve(hash(buildId + "|" + switches() + "|" + side() + "|" + game.id() + "|" + sources.get(jar) + "|" + jar.getFileName() + "|" + digest + "|" + leftOut.get(jar) + "|" + ownLibraries + shipped));
                used.add(dir);
                entries.add(new Entry(jar, digest, dir));
            }
            Map<Entry, FabricFacts> facts = new LinkedHashMap<>();
            for (Entry e : entries) facts.put(e, FabricFacts.read(e.facts()));
            FabricTranslator translator = null;
            if (facts.containsValue(null)) {
                if (platform == null) platform = mixinAdditions(natives);
                translator = translator(shim, work = work(cacheDir), platform, game, entries, facts);
                for (Entry e : entries) {
                    if (facts.get(e) != null) continue;
                    facts.put(e, translator.facts(e.jar, e.digest));
                    Files.createDirectories(e.dir);
                    facts.get(e).write(e.facts());
                }
            }
            List<FabricFacts> set = new ArrayList<>(facts.values());
            set.add(nativeFacts);
            TranslationDeps.Answers answers = (kind, q) -> answer(set, kind, q);
            byte[] whole = hash(entries.stream().map(Entry::digest).sorted().toList() + stamp(natives)).getBytes(StandardCharsets.UTF_8);
            List<Entry> stale = new ArrayList<>();
            for (Entry e : entries) {
                String changed = Files.exists(e.output()) ? TranslationDeps.mismatch(e.deps(), answers, whole) : "(not translated yet)";
                if (changed == null) continue;
                if (Files.exists(e.output())) LOG.info("Legacy Connector: {} is translated again: what it used of the other mods changed ({})", e.jar.getFileName(), changed);
                stale.add(e);
            }
            if (!stale.isEmpty() && translator == null) {
                if (platform == null) platform = mixinAdditions(natives);
                translator = translator(shim, work = work(cacheDir), platform, game, entries, facts);
            }
            translated = stale.size();
            Set<String> ids = new java.util.LinkedHashSet<>();
            for (Entry e : entries) {
                if (stale.contains(e) && !translate(translator, e, answers, whole)) continue;
                if (failed != null) failed.translated(e.jar, e.output());
                // starts the 1.20.1 runtime; the id as the mod's namespaces have it, and as its container has it
                FabricMetadata meta = FabricMetadata.of(e.jar);
                if (meta != null && !("SERVER".equals(side()) && meta.clientOnly())) {   // a server never loads it: not a failed mod there
                    ids.add(meta.id());
                    ids.add(key(meta.id()));
                    LoaderFlags.FABRIC1201_MODS.set(String.join(",", ids));
                    if (sources.get(e.jar) != FabricSource.MC_1_20_1) {
                        for (String id : new java.util.LinkedHashSet<>(List.of(meta.id(), key(meta.id())))) olderSources.add(id + "=" + sources.get(e.jar).mc);
                    }
                }
                loaded.add(e.jar.getFileName() + ": translated for Minecraft 1.21.1, loaded by Sinytra Connector (experimental)");
                for (String line : Files.readAllLines(e.report())) loaded.add("  " + line);
                String before = System.getProperty(CONNECTOR_LOCATIONS);
                // the folder, not the file: the setting is split at commas, which a jar's name may hold
                System.setProperty(CONNECTOR_LOCATIONS, (before == null || before.isBlank() ? "" : before + ",") + e.output().getParent().toAbsolutePath());
            }
            clear(root, used);
            LOG.info("Legacy Connector: {} Fabric mods for Sinytra Connector, {} of them translated now", entries.size(), translated);
        } catch (IOException | RuntimeException | LinkageError e) {
            LOG.error("Legacy Connector: could not translate the Fabric mods", e);
            for (Path jar : jars) {
                String name = jar.getFileName() + ": ";
                if (java.util.stream.Stream.concat(loaded.stream(), notLoaded.stream()).noneMatch(l -> l.startsWith(name))) notLoaded.add(name + "could not be translated (" + e + ")");
            }
        } finally {
            if (work != null) ToolTemp.deleteTree(work);
        }
    }

    /** Null when nothing is remembered. */
    private FailedStarts failed;

    /** Takes the jars out that ended the last start, and has this one's failures noted when the game closes. */
    private void failedStarts(Path dir, List<Path> nativeMods, String buildId) {
        String installed;
        try {
            List<Path> all = new ArrayList<>(nativeMods);
            all.addAll(jars);
            installed = stamp(all);
        } catch (IOException e) {
            installed = "-";
        }
        failed = new FailedStarts(dir, buildId, installed);
        Map<Path, String> ids = new LinkedHashMap<>();
        for (Path jar : List.copyOf(jars)) {
            FabricMetadata meta = FabricMetadata.of(jar);
            String id = meta == null ? "" : meta.id(), why = failed.reason(jar, id);
            if (why == null) ids.put(jar, id);
            else {
                jars.remove(jar);
                refuse(jar, why);
                notices.add(jar.getFileName() + " is left out: " + why);
            }
        }
        failed.watch(ids);
    }

    /** Takes the jars out that use a library which only another mod brought (they would stop the start at the first missing class). */
    private void broughtLibraries(Path cacheDir, List<Path> nativeMods, String buildId) {
        try {
            Map<Path, String> stamps = new LinkedHashMap<>();
            for (Path jar : jars) stamps.put(jar, hash(buildId + "|" + stamp(List.of(jar))));
            Files.createDirectories(cacheDir);
            FabricLibraryHints.missing(stamps, nativeMods, cacheDir.resolve("fabric-libraries.tsv")).forEach((jar, library) -> {
                String why = "it needs " + library + ", which it expects another mod to bring, and no installed mod does; put " + library
                        + " for Fabric " + sources.get(jar).mc + " into mods/" + sources.get(jar).folder + "/ to try it";
                jars.remove(jar);
                refuse(jar, why);
                notices.add(jar.getFileName() + " is not loaded: " + why);
            });
        } catch (IOException e) {
            LOG.debug("Legacy Connector: could not look for the libraries the Fabric mods use", e);
        }
    }

    /** Ids a Fabric mod may name that no jar in {@code mods/} carries: the game, the loaders, Fabric API's modules (Forgified Fabric API has them). */
    private static final java.util.regex.Pattern HOSTED = java.util.regex.Pattern.compile(
            "minecraft|java|fabricloader|fabric_loader|mixinextras|connector|neoforge|forge|fabric|fabric_api|fabric_api_base|fabric_.+_v[0-9]+|fabric_renderer_indigo");
    /** Ids Connector takes for one another (its default {@code globalModAliases}), as {@link #key}. */
    private static final Map<String, String> ALIASES = Map.of("cloth_config2", "cloth_config", "player_animator", "playeranimator");

    /**
     * Takes the jars out that require a mod which is not there, or is left out itself. Connector would stop the whole game at it, and the native Fabric mods
     * it then does not load would be all the screen names ("is a Fabric mod and cannot be loaded").
     */
    private void unmetDependencies(List<Path> nativeMods) {
        Set<String> nested = null;
        for (boolean changed = true; changed; ) {
            changed = false;
            Set<String> here = new HashSet<>();
            for (Path jar : jars) {
                for (String id : FabricLibraries.ids(FabricMetadata.of(jar))) here.add(key(id));
                for (String id : FabricLibraries.nestedIds(jar)) here.add(key(id));
            }
            for (Path jar : List.copyOf(jars)) {
                FabricMetadata meta = FabricMetadata.of(jar);
                if (meta == null) continue;
                List<String> missing = new ArrayList<>();
                for (String id : new TreeSet<>(meta.depends())) {
                    String k = key(id), other = ALIASES.getOrDefault(k, k);
                    if (HOSTED.matcher(k).matches() || here.contains(k) || here.contains(other) || installed.containsKey(k) || installed.containsKey(other)) continue;
                    if (nested == null) {
                        List<Path> all = new ArrayList<>(installedJars);
                        all.addAll(nativeMods);
                        nested = new HashSet<>();
                        for (Path mod : all) for (String found : FabricLibraries.nestedModIds(mod)) nested.add(key(found));
                    }
                    if (!nested.contains(k) && !nested.contains(other)) missing.add(id);
                }
                if (missing.isEmpty()) continue;
                List<String> what = new ArrayList<>();
                for (String id : missing) {
                    String file = refused.get(key(id));
                    what.add(file == null ? id + ", which is not installed" : id + ", and " + file + " is not loaded");
                }
                FabricSource source = sources.get(jar);
                String why = "it needs " + String.join("; ", what) + ": put a build for Minecraft 1.21.1 into mods/, or the Fabric " + source.mc
                        + " one into mods/" + source.folder + "/";
                jars.remove(jar);
                refuse(jar, why);
                notices.add(jar.getFileName() + " is not loaded: " + why);
                changed = true;
            }
        }
    }

    private static Path work(Path cacheDir) throws IOException {
        return Files.createTempDirectory(cacheDir, "fabric-work");
    }

    /** The set, read; a jar that cannot be read is taken out of it with a report line. */
    private FabricTranslator translator(ShimIndex shim, Path work, Map<String, ClassInfo> platform, GameCode game, List<Entry> entries, Map<Entry, FabricFacts> facts) {
        FabricTranslator translator = new FabricTranslator(shim, work, table).platform(platform).game(game).side(side());
        for (var it = entries.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            try {
                translator.installed(leftOut.getOrDefault(e.jar, Map.of())).add(e.jar, sources.get(e.jar));
            } catch (IOException | RuntimeException ex) {
                LOG.error("Legacy Connector: could not read the Fabric mod {}", e.jar.getFileName(), ex);
                notLoaded.add(e.jar.getFileName() + ": could not be read (" + ex + ")");
                facts.remove(e);
                it.remove();
            }
        }
        return translator;
    }

    /** False when the jar cannot be translated: it stays out, and the next launch tries again. */
    private boolean translate(FabricTranslator translator, Entry e, TranslationDeps.Answers answers, byte[] whole) throws IOException {
        Files.deleteIfExists(e.deps());
        TranslationDeps deps = new TranslationDeps(answers);
        FabricTranslator.Result r = translator.translate(e.jar, e.output().getParent(), deps, answers);
        if (r.failure != null) {
            LOG.error("Legacy Connector: could not translate the Fabric mod {}", r.file, r.failure);
            notLoaded.add(r.file + ": could not be translated (" + r.failure + ")");
            return false;
        }
        Files.write(e.report(), r.report);
        deps.write(e.deps(), whole);
        return true;
    }

    /** The answers of this launch to a translation's recorded questions (as {@link SetAnswers1201}, on this set). */
    private static String answer(List<FabricFacts> set, String kind, String q) {
        String own = FabricFacts.answer(set, kind, q);
        return own != null ? own : SetAnswers1201.launch(kind, q);
    }

    /** {@code CLIENT} or {@code SERVER}; null outside a game. */
    private static String side() {
        try {
            Object dist = Class.forName("net.neoforged.fml.loading.FMLLoader").getMethod("getDist").invoke(null);
            return dist == null ? null : "CLIENT".equals(dist.toString()) ? "CLIENT" : "SERVER";
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    /** The developer switches that change a translation. */
    private static String switches() {
        StringBuilder sb = new StringBuilder();
        for (LoaderFlags f : LoaderFlags.values()) {
            if (f.category() != LoaderFlags.Category.COMPAT && f.category() != LoaderFlags.Category.WORKAROUND && f.category() != LoaderFlags.Category.DEBUG) continue;
            if (f.type() != LoaderFlags.Type.PATH && f != LoaderFlags.FABRIC1201 && f != LoaderFlags.FABRIC1192 && f != LoaderFlags.FABRIC1182 && f != LoaderFlags.FABRIC1165 && f.nonDefaultValue() != null) sb.append(f.property()).append('=').append(f.nonDefaultValue()).append(' ');
        }
        return sb.toString();
    }

    /** The ids a Fabric mod for 1.21.1 brings, its nested jars' too, to the report's reason (tools). */
    public static Map<String, String> idsOf(Path jar) {
        Map<String, String> out = new HashMap<>();
        for (String id : FabricLibraries.ids(FabricMetadata.of(jar))) out.put(id, jar.getFileName() + " is used");
        for (String id : FabricLibraries.nestedIds(jar)) out.put(id, jar.getFileName() + " is used");
        return out;
    }

    private static List<Path> unpacked(Path jar, Path dir) throws IOException {
        Path done = dir.resolve("done.txt");
        if (!Files.exists(done)) {
            ToolTemp.deleteTree(dir);
            List<Path> level = modules(jar, Files.createDirectories(dir));
            for (int depth = 0; depth < 3 && !level.isEmpty(); depth++) {
                List<Path> next = new ArrayList<>();
                for (Path inner : level) next.addAll(modules(inner, dir));
                level = next;
            }
            Files.writeString(done, "");
        }
        return archives(dir);
    }

    /** The modules of Fabric API (nested jars), unpacked: the translation reads their classes. */
    public static List<Path> modules(Path api, Path dir) throws IOException {
        List<Path> out = new ArrayList<>();
        ArchiveBudget budget = new ArchiveBudget();
        try (ZipFile zip = new ZipFile(api.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".jar")) continue;
                Path target = ArchivePaths.child(dir, ArchivePaths.plainArchiveName(e.getName()));
                if (target == null) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    budget.copyTo(in, target);
                }
                out.add(target);
            }
        }
        return out;
    }

    /** Renames classes of Fabric mods for the installed game to Mojang's names, by the table in Connector's jar (read when the first such class is). */
    public static java.util.function.UnaryOperator<byte[]> names(Path connectorJar) {
        FabricNames[] names = new FabricNames[1];
        return data -> {
            synchronized (names) {
                if (names[0] == null) names[0] = new FabricNames(FabricNameTable.installed(connectorJar));
            }
            return names[0].renameClass(data);
        };
    }

    /**
     * The mixin classes of the installed native mods and of the jars in them: what they add to Minecraft classes (Fabric API's injected interfaces) links for a
     * translated mod. The jars must be {@link NativeClasses1201}'s: the interfaces the mixins implement are looked up there.
     */
    public static Map<String, ClassInfo> mixinAdditions(List<Path> natives) {
        Map<String, ClassInfo> out = new HashMap<>();
        for (Path jar : natives) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    boolean nested = NativeClasses1201.nestedJar(zip, e.getName());
                    if (!nested && !mixinName(e.getName())) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        if (!nested) mixinAddition(in.readAllBytes(), out);
                        else try (var inner = new java.util.zip.ZipInputStream(in)) {
                            ArchiveBudget budget = new ArchiveBudget(MAX_CLASS, MAX_CLASSES);
                            for (ZipEntry c; (c = inner.getNextEntry()) != null; ) if (mixinName(c.getName())) mixinAddition(budget.read(inner), out);
                        }
                    }
                }
            } catch (IOException | RuntimeException e) {
                // an unreadable native jar is FML's to report
            }
        }
        return out;
    }

    private static boolean mixinName(String entry) {
        return entry.endsWith(".class") && entry.toLowerCase(java.util.Locale.ROOT).contains("mixin");
    }

    private static void mixinAddition(byte[] data, Map<String, ClassInfo> out) {
        try {
            ClassInfo info = org.kylebeep.legacyconnector.loader.transform.SoftLink1201.mixinInfo(NativeClasses1201.named(data));
            if (info != null) out.putIfAbsent(info.name, info);
        } catch (RuntimeException e) {
            // one class that cannot be read leaves the others
        }
    }

    /** Fabric's {@code my-mod} is {@code my_mod} on NeoForge. */
    private static String key(String id) {
        return id.replace('-', '_');
    }

    private void stays(Path jar, FabricSource source, String why) {
        stuck.add("mods/" + jar.getFileName() + " is a Fabric mod for Minecraft " + source.mc + " and cannot start from mods/: move it into mods/" + source.folder
                + "/, or delete it (Legacy Connector did not move it: " + why + ")");
    }

    private void refuse(Path jar, String why) {
        LOG.warn("Legacy Connector: {} is not loaded: {}", jar.getFileName(), why);
        notLoaded.add(jar.getFileName() + ": " + why);
        for (String id : FabricLibraries.ids(FabricMetadata.of(jar))) refused.putIfAbsent(key(id), jar.getFileName().toString());
    }

    private static String hash(String text) {
        return HexFormat.of().formatHex(sha256().digest(text.getBytes(StandardCharsets.UTF_8)), 0, 12);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String digest(Path jar) throws IOException {
        MessageDigest md = sha256();
        byte[] buffer = new byte[1 << 16];
        try (InputStream in = Files.newInputStream(jar)) {
            for (int n; (n = in.read(buffer)) >= 0; ) md.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(md.digest(), 0, 12);
    }

    /** Names, sizes and times of jars this lane does not translate. */
    private static String stamp(List<Path> files) throws IOException {
        List<String> all = new ArrayList<>();
        for (Path jar : files) all.add(jar.getFileName() + ":" + Files.size(jar) + ":" + Files.getLastModifiedTime(jar).toMillis());
        all.sort(null);
        return hash(all.toString());
    }

    /** What no jar of this launch uses. */
    private static void clear(Path root, Set<Path> used) throws IOException {
        try (Stream<Path> old = Files.list(root)) {
            for (Path p : old.toList()) {
                if (used.contains(p)) continue;
                if (Files.isDirectory(p)) ToolTemp.deleteTree(p);
                else Files.deleteIfExists(p);
            }
        }
    }

    private static List<Path> archives(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".jar") && Files.isRegularFile(f))
                    .sorted(Comparator.comparing(f -> f.getFileName().toString().toLowerCase(java.util.Locale.ROOT))).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static String text(ZipFile zip, String entry) throws IOException {
        ZipEntry e = zip.getEntry(entry);
        if (e == null) return "";
        try (InputStream in = zip.getInputStream(e)) {
            return new String(new ArchiveBudget(MAX_TEXT, MAX_TEXT).read(in), StandardCharsets.UTF_8);
        }
    }
}
