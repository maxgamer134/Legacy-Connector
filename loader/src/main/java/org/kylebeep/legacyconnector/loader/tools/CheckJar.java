package org.kylebeep.legacyconnector.loader.tools;

import org.kylebeep.legacyconnector.loader.LoaderFlags;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.kylebeep.legacyconnector.loader.LegacyDependencies;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LibraryBridges;
import org.kylebeep.legacyconnector.loader.transform.LinkReport;
import org.kylebeep.legacyconnector.loader.BetaJars;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyJarInspector;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.shim.ShimLiveness;
import org.kylebeep.legacyconnector.loader.synth.SynthDemand;
import org.kylebeep.legacyconnector.loader.synth.SynthJarBuilder;
import org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer;

/**
 * Developer tool: {@code CheckJar <shim-index.txt> <legacy mod jar>...}. Translates jars offline, as one modset (so
 * mods that extend each other link), prints which references cannot be linked, then generates the synthesized
 * legacy API and verifies every generated class against the real shim.
 *
 * <p>With {@code -Dlegacyconnector.check.json=<file>} it also writes one machine-readable record per jar (the probe results
 * behind the compatibility site, see {@code tools/compat/probe.py}).</p>
 */
public final class CheckJar {
    private CheckJar() {}

    /** The archive itself, or the mod archives it wraps, or one jar per install root when its classes sit under several folders. */
    static List<Path> expand(Path archive, Path dir) {
        String low = archive.getFileName().toString().toLowerCase();
        if (!low.endsWith(".zip") && !low.endsWith(".jar")) return List.of(archive);
        try {
            List<Path> bundled = org.kylebeep.legacyconnector.loader.LegacyModLocator.bundledMods(archive, dir);
            if (bundled.isEmpty()) bundled = org.kylebeep.legacyconnector.loader.TwoBuildArchive.split(archive, dir); // as the game does
            if (!bundled.isEmpty()) return bundled;
            java.util.Map<String, List<String>> byRoot = new java.util.LinkedHashMap<>();
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive.toFile())) {
                var en = zip.entries();
                while (en.hasMoreElements()) {
                    java.util.zip.ZipEntry e = en.nextElement();
                    if (e.isDirectory() || !e.getName().endsWith(".class") || e.getName().startsWith("__MACOSX/")) continue;
                    String cn;
                    try (InputStream in = zip.getInputStream(e)) {
                        cn = new org.objectweb.asm.ClassReader(in).getClassName();
                    }
                    String suffix = cn + ".class";
                    if (!e.getName().endsWith(suffix)) continue;
                    byRoot.computeIfAbsent(e.getName().substring(0, e.getName().length() - suffix.length()), k -> new ArrayList<>()).add(e.getName());
                }
                if (byRoot.isEmpty() || (byRoot.size() == 1 && byRoot.keySet().iterator().next().isEmpty())) return List.of(archive); // one root: a single folder is stripped (SDKs Mods: minecraft/mod_SdkFps.class)
                List<Path> out = new ArrayList<>();
                int n = 0;
                for (String r : byRoot.keySet()) {
                    // only roots that hold a ModLoader entry class count as installs; helper folders of a mod stay with their root
                    boolean mod = byRoot.get(r).stream().anyMatch(c -> c.substring(r.length()).matches("(.*/)?mod_[^/]*\\.class"));
                    if (!mod) continue;
                    Path target = dir.resolve(low.replaceAll("[.](zip|jar)$", "") + "-root" + (n++) + ".jar");
                    try (java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(Files.newOutputStream(target))) {
                        var en2 = zip.entries();
                        while (en2.hasMoreElements()) {
                            java.util.zip.ZipEntry e = en2.nextElement();
                            if (e.isDirectory() || !e.getName().startsWith(r) || e.getName().startsWith("__MACOSX/")) continue;
                            zo.putNextEntry(new java.util.zip.ZipEntry(e.getName().substring(r.length())));
                            try (InputStream in = zip.getInputStream(e)) {
                                in.transferTo(zo);
                            }
                            zo.closeEntry();
                        }
                    }
                    out.add(target);
                }
                return out.isEmpty() ? List.of(archive) : out;
            }
        } catch (IOException | RuntimeException e) {
            return List.of(archive);
        }
    }

    /** As in the game ({@code LibraryBridges}): the real library is in the set, so the layer's stand-in is not used. */
    private static boolean holdsCodeChickenLib(List<LegacyJar> jars) {
        return jars.stream().anyMatch(j -> j.fileName().toLowerCase(java.util.Locale.ROOT).startsWith("codechickenlib") || LibraryBridges.isLegacyCodeChickenLib(j.path));
    }

    public static void main(String[] args) throws Exception {
        BytecodeCheck.probeMissingAssign = !"false".equalsIgnoreCase(LoaderFlags.CHECK_VERIFY.get());
        // the bridges that need no modern mod (CoFH RF) are always active in the game: the shim replaces the shaded copies of their API
        LegacyVersion.setBridges(org.kylebeep.legacyconnector.loader.LibraryBridges.KNOWN.stream().filter(b -> b.modernModId() == null).toList());
        ShimIndex index;
        try (InputStream in = Files.newInputStream(Path.of(args[0]))) {
            index = ShimIndex.read(in);
        }
        // the layer's own classes with their members, so the 1.20.1 lane's link check reports a member a stand-in lacks (SoftLink1201.layerIndex)
        String layerClasses = LoaderFlags.CHECK_LAYER_CLASSES.get();
        if (layerClasses != null && !layerClasses.isBlank()) {
            ShimIndex layer = org.kylebeep.legacyconnector.loader.shim.ShimIndexGenerator.index(Path.of(layerClasses), "org/kylebeep/legacyconnector/");
            org.kylebeep.legacyconnector.loader.transform.SoftLink1201.layerIndex(layer);
        }
        String jsonPath = LoaderFlags.CHECK_JSON.get();
        JsonArray records = new JsonArray();
        Path out = ToolTemp.createDirectory("legacyconnector-check");
        LegacyJarTransformer transformer = new LegacyJarTransformer(index, CheckJar.class.getClassLoader());
        // the liveness index (what the layer does with the shim) sits next to the shim index; without it the translation audit is skipped
        ShimLiveness liveness = ShimLiveness.empty();
        Path livenessFile = Path.of(args[0]).resolveSibling("shim-liveness.txt");
        if (Files.isRegularFile(livenessFile)) {
            try (InputStream in = Files.newInputStream(livenessFile)) {
                liveness = ShimLiveness.read(in);
            }
        }
        List<LegacyJar> jars = new ArrayList<>();
        // "@list.txt" names a file with one jar path per line (a few hundred jars overflow the Windows command line)
        List<String> jarArgs = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            if (args[i].startsWith("@")) jarArgs.addAll(Files.readAllLines(Path.of(args[i].substring(1))).stream().filter(l -> !l.isBlank()).toList());
            else jarArgs.add(args[i]);
        }
        // an archive that only wraps mod archives (Smart Moving, MineFactory Reloaded) or holds several install roots (an SMP and an SSP folder) is several mods, as the game would load it / a user would install it
        Path expanded = ToolTemp.createDirectory("legacyconnector-check-expanded");
        List<String> flat = new ArrayList<>();
        // -PcheckRate=<file>: only these jars are translated and reported, the rest of the set answers for its classes and mod ids (a fork rated in a further pass of the probe)
        String rateList = LoaderFlags.CHECK_RATE.get();
        java.util.Set<String> rate = rateList == null || rateList.isBlank() || "unset".equals(rateList) ? null
                : new java.util.HashSet<>(Files.readAllLines(Path.of(rateList)).stream().filter(l -> !l.isBlank()).toList());
        java.util.Set<String> ratedNames = new java.util.HashSet<>();
        for (String jarArg : jarArgs) {
            for (Path p : expand(Path.of(jarArg), expanded)) {
                flat.add(p.toString());
                if (rate == null || rate.contains(jarArg)) ratedNames.add(p.getFileName().toString());
            }
        }
        for (String jarArg : flat) {
            Path jarPath = Path.of(jarArg);
            LegacyJar jar;
            try {
                jar = LegacyJarInspector.inspect(jarPath);
            } catch (IOException | RuntimeException e) {
                // a truncated or corrupt archive (ZipException: zip END header not found) must not stop the check of the other jars
                String reason = "unreadable archive, skipped: " + e;
                System.out.println(jarPath.getFileName() + ": " + reason);
                JsonObject r = new JsonObject();
                r.addProperty("jar", jarPath.getFileName().toString());
                r.addProperty("result", "skipped");
                r.addProperty("reason", reason);
                records.add(r);
                continue;
            }
            if (jar == null) {
                // a modern library of the set (Curios, GeckoLib...): legacy mods link against it, so the verifier needs its type relations
                readModernLibrary(jarPath);
                System.out.println(jarPath.getFileName() + ": not a legacy Forge mod");
                JsonObject r = new JsonObject();
                r.addProperty("jar", jarPath.getFileName().toString());
                r.addProperty("result", "not-legacy");
                records.add(r);
            } else jars.add(jar);
        }
        // b1.7.3 client + server builds of one mod: offline the client build is checked (as on a client)
        Map<LegacyJar, String> otherBuilds = BetaJars.selectBuilds(jars, "CLIENT");
        for (var e : otherBuilds.entrySet()) {
            System.out.println(e.getKey().fileName() + " [" + e.getKey().version.id() + "]: not loaded with this set: " + e.getValue());
            records.add(record(e.getKey(), "skipped", e.getValue(), null, 0));
        }
        jars.removeAll(otherBuilds.keySet());
        // Minecraft 1.2.5 client + server builds likewise
        Map<LegacyJar, String> otherBuilds125 = org.kylebeep.legacyconnector.loader.Mc125Builds.select(jars, "CLIENT");
        for (var e : otherBuilds125.entrySet()) {
            System.out.println(e.getKey().fileName() + " [" + (e.getKey().sourceVersion != null ? e.getKey().sourceVersion.id() : "1.2.5") + "]: not loaded with this set: " + e.getValue());
            records.add(record(e.getKey(), "skipped", e.getValue(), null, 0));
        }
        jars.removeAll(otherBuilds125.keySet());
        // built for a Minecraft release the layer has no obfuscation table for (1.6.2 ...): reported, not linked
        for (var it = jars.iterator(); it.hasNext(); ) {
            LegacyJar j = it.next();
            if (j.otherVersionReason == null) continue;
            System.out.println(j.fileName() + " [" + j.version.id() + "]: " + j.otherVersionReason);
            records.add(record(j, "other-version", j.otherVersionReason, null, 0));
            it.remove();
        }
        org.kylebeep.legacyconnector.loader.transform.Notch125To147.registerSet(jars);
        // As in a pack with Jade, JEI, Curios and Patchouli installed: bridged libraries are not translated, their API is relocated into the shim
        // (-Pbridges=false checks the legacy jars as plain mods instead).
        if (!"false".equalsIgnoreCase(LoaderFlags.CHECK_BRIDGES.get())) {
            boolean realCcl = holdsCodeChickenLib(jars);
            List<LibraryBridges.Bridge> bridges = LibraryBridges.KNOWN.stream().filter(b -> !(realCcl && "codechicken/lib/".equals(b.apiRoot()))).toList();
            LegacyVersion.setBridges(bridges);
            for (LegacyJar jar : List.copyOf(jars)) {
                LibraryBridges.Bridge replaced = LibraryBridges.replacing(jar, bridges);
                if (replaced != null) {
                    System.out.println(jar.fileName() + ": replaced by the " + replaced.configKey() + " bridge");
                    jars.remove(jar);
                    // the site says what stands for it (JEI 4: the modern JEI); an API built into the layer (Redstone Flux) has no mod to name
                    JsonObject r = record(jar, "obsolete", "replaced by " + (replaced.modernModId() == null ? "the layer" : replaced.modernModId()), null, 0);
                    if (replaced.modernModId() != null) r.addProperty("bridge", replaced.modernModId());
                    records.add(r);
                }
            }
            LegacyVersion.setHostedRoots(LibraryBridges.hostedRoots(jars, bridges));
        }
        // a 1.20.1 library jar in the set is the fallback its callers link against (as the locator decides in the game); one a bridge has replaced is
        // not loaded, so the rows for the native library apply to its callers (a pack's old JEI with today's JEI assumed installed)
        org.kylebeep.legacyconnector.loader.transform.Mc1201Tables.setFallbackRoots(
                org.kylebeep.legacyconnector.loader.NativeLibraries1201.fallbackRoots(jars, java.util.Set.of()));
        // required dependencies that are not in the set (a jar that FML would not have started)
        Map<LegacyJar, List<String>> missingDeps = new java.util.LinkedHashMap<>();
        {
            List<LibraryBridges.Bridge> inUse = "false".equalsIgnoreCase(LoaderFlags.CHECK_BRIDGES.get()) ? List.of()
                    : LibraryBridges.KNOWN.stream().filter(b -> !(holdsCodeChickenLib(jars)
                            && "codechicken/lib/".equals(b.apiRoot()))).toList();
            List<String> apiIds = jars.stream().flatMap(j -> j.apis.stream()).map(a -> a[0]).toList();
            java.util.Set<String> have = LegacyDependencies.presentIds(jars, inUse, java.util.Set.of(), apiIds);
            for (var p : LegacyDependencies.check(jars, have, inUse, true)) {
                LegacyJar owner = jars.stream().filter(j -> j.mods.contains(p.mod())).findFirst().orElse(null);
                if (!p.fatal() || owner == null) continue;
                missingDeps.computeIfAbsent(owner, k -> new ArrayList<>()).add(p.message());
                System.out.println(owner.fileName() + ": " + p.message());
            }
        }
        // -PapiLibraries=<mods folder>: its 1.12.2/api jars are API libraries of native mods, as in a pack that has those native mods
        String apiLibraries = LoaderFlags.CHECK_API_LIBRARIES.get();
        if (apiLibraries != null && !apiLibraries.isBlank() && !"unset".equals(apiLibraries)) {
            Path modsDir = Path.of(apiLibraries);
            java.util.Set<String> natives = new java.util.HashSet<>();
            try (var files = Files.list(modsDir.resolve("1.12.2").resolve("api"))) {
                for (Path p : files.filter(f -> f.toString().endsWith(".jar")).toList()) {
                    LegacyJar api = LegacyJarInspector.inspect(p);
                    if (api != null) api.mods.forEach(m -> natives.add(LibraryBridges.alias(m.modernId())));
                }
            }
            var units = org.kylebeep.legacyconnector.loader.LegacyApiLibraries1122.discover(modsDir, out.resolve("api"), natives, jars);
            org.kylebeep.legacyconnector.loader.SideBySide.setCurrent(org.kylebeep.legacyconnector.loader.SideBySidePlanner.plan(
                    jars, java.util.Set.of(), new java.util.Properties(), units).plan());
            units.forEach(u -> System.out.println("API library " + u.modId() + ": " + u.roots()));
            org.kylebeep.legacyconnector.loader.transform.compat.TinkersLoaded1122.prepare(jars, false);
        }
        // a set of several legacy versions: each version's copy of a shared package and the calls between them, as in the game
        if (jars.stream().map(j -> j.version.family()).distinct().count() > 1 && !"false".equalsIgnoreCase(LoaderFlags.CROSS_VERSION.get())) {
            var shared = new org.kylebeep.legacyconnector.loader.transform.CrossVersionPackages();
            for (LegacyJar jar : jars) {
                try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.existing().toFile())) {
                    zip.stream().map(java.util.zip.ZipEntry::getName).filter(e -> e.endsWith(".class") && !e.startsWith("META-INF/"))
                            .forEach(e -> shared.add(jar.version, e.substring(0, e.length() - ".class".length())));
                }
            }
            shared.done();
            if (!shared.isEmpty()) transformer.crossVersion(shared);
            var fit = org.kylebeep.legacyconnector.loader.transform.CrossVersionFit.compute(jars, null,
                    org.kylebeep.legacyconnector.loader.transform.CrossFillTable.table(name -> CheckJar.class.getResourceAsStream("/" + name)), transformer.strippedAhead(jars));
            transformer.crossVersionFit(fit);
            System.out.println("cross-version: these count as loaded (family:mod): " + fit.fit());
            fit.notes().forEach(x -> System.out.println("cross-version: " + x));
        }
        transformer.presentMods(jars.stream().flatMap(j -> java.util.stream.Stream.concat(j.mods.stream().map(m -> m.legacyId), j.containerModIds.stream())).toList());
        transformer.installedMods(jars.stream().flatMap(j -> j.mods.stream()).toList());
        transformer.accessTransformers(org.kylebeep.legacyconnector.loader.transform.LegacyAccessTransformers.of(jars));
        transformer.annotationMixins(jars);
        // -Pcoremods=true: the set's coremod class transformers run over every class of every jar, as in the game (a coremod that adds a field or an interface to
        // another mod's class: the jar that uses the member links only with it)
        String coremodFlag = LoaderFlags.CHECK_COREMODS.get();
        if (coremodFlag != null && !coremodFlag.equalsIgnoreCase("false") && !coremodFlag.equals("unset") && !coremodFlag.isBlank()) {
            // "true": an empty game directory; a path: that game directory (its config/ files decide what an opt-in coremod patches)
            Path coremodDir = coremodFlag.equalsIgnoreCase("true") ? ToolTemp.createDirectory("legacyconnector-check-coremods") : Path.of(coremodFlag).toAbsolutePath();
            // the shim's FML Loader (which a transformer asks whether a mod is loaded) reads the game directory
            try {
                net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(coremodDir);
            } catch (RuntimeException | LinkageError e) {
                System.out.println("  coremods: no game directory set up: " + e);
            }
            var loaded = new EnumMap<LegacyVersion, org.kylebeep.legacyconnector.loader.transform.LegacyCoreModTransformers>(LegacyVersion.class);
            List<LegacyJar> coremodJars = List.copyOf(jars);
            transformer.patcher((jar, name, bytes) -> {
                if (!org.kylebeep.legacyconnector.loader.transform.LegacyCoreModTransformers.supports(jar.version)) return bytes;
                LegacyVersion api = org.kylebeep.legacyconnector.loader.transform.LegacyCoreModTransformers.apiFor(jar.version);
                synchronized (loaded) {
                    var t = loaded.computeIfAbsent(api, a -> org.kylebeep.legacyconnector.loader.transform.LegacyCoreModTransformers.load(
                            coremodJars, coremodDir, coremodDir, "CLIENT", null, a));
                    byte[] result = t.apply(name, bytes);
                    if (result != bytes) System.out.println("  coremod patched " + jar.fileName() + ": " + name);
                    return result;
                }
            });
            // and the mods' own code answers which of its mixins it wants, as in the game
            transformer.mixinDecisions((jar, mods) -> {
                synchronized (loaded) {
                    var t = loaded.computeIfAbsent(jar.version, a -> org.kylebeep.legacyconnector.loader.transform.LegacyCoreModTransformers.load(
                            coremodJars, coremodDir, coremodDir, "CLIENT", null, a));
                    if (jar.version != LegacyVersion.V1_7_10) return t.mixinQueue() == null ? null : t.mixinQueue().decide(jar.existing(), mods);
                    return t.lateMixins() == null ? null : t.lateMixins().decide(jar.existing(), jar.coreModClass,
                            coremodJars.stream().filter(j -> j.version == LegacyVersion.V1_7_10 && j.coreModClass != null).map(j -> j.coreModClass.trim()).toList(), mods, "CLIENT");
                }
            });
        }
        Map<LegacyVersion, java.util.Set<String>> peerNames = new EnumMap<>(LegacyVersion.class);
        for (LegacyJar jar : jars) {
            // every shim version, as LegacyModLocator.scanPeers does in the game: with a real CodeChickenLib in the set, a 1.7.10 jar scanned without its class
            // names got the shim copy's types in its signatures, and every jar calling it was rated by a gap that does not exist (1.20.1 scans ignore the names)
            if (jar.version != LegacyVersion.V1_20_1 && LibraryBridges.obsoleteReason(jar) == null)
                peerNames.computeIfAbsent(jar.version, v -> new java.util.HashSet<>()).addAll(transformer.originalClassNames(jar));
        }
        Map<LegacyVersion, org.kylebeep.legacyconnector.loader.transform.PeerClasses> peerSets = new EnumMap<>(LegacyVersion.class);
        for (LegacyJar jar : jars) {
            if (LibraryBridges.obsoleteReason(jar) != null) continue;
            peerSets.computeIfAbsent(jar.version, v -> new org.kylebeep.legacyconnector.loader.transform.PeerClasses())
                    .add(transformer.scan(jar, peerNames.getOrDefault(jar.version, java.util.Set.of())));
        }
        Map<LegacyVersion, Map<String, ClassInfo>> peers = new EnumMap<>(LegacyVersion.class);
        peerSets.forEach((v, set) -> peers.put(v, set.classes()));
        // the mod set's data generation classes built at run time, as a launch computes them (RuntimeProviders1201)
        List<List<String>> runtimeFacts = new ArrayList<>();
        for (LegacyJar jar : jars) {
            if (jar.version != LegacyVersion.V1_20_1 || LibraryBridges.obsoleteReason(jar) != null) continue;
            try {
                runtimeFacts.add(transformer.runtimeProviderFacts1201(jar));
            } catch (IOException | RuntimeException e) {
                System.out.println(jar.fileName() + ": run-time data generation facts unreadable: " + e);
            }
        }
        if (!runtimeFacts.isEmpty()) {
            var runtimeIndex = new org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.Index(
                    org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.closure(runtimeFacts),
                    org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.candidates(runtimeFacts));
            org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.setIndex(() -> runtimeIndex);
        }
        Map<LegacyVersion, SynthDemand> demand = new EnumMap<>(LegacyVersion.class);
        Map<Path, JsonObject> recordsByOutJar = new java.util.LinkedHashMap<>();
        List<Path> originals = new ArrayList<>();
        for (LegacyJar j : jars) ALL_ORIGINALS.add(j.existing());
        // the jars translate in parallel, as in the game (LegacyModLocator's TranslationPool: a jar whose worker translation fails is translated again
        // here); the checks below and the report keep the jars' order. -Dlegacyconnector.translationThreads=N sets the threads (1 = one at a time).
        Map<LegacyJar, Path> outJars = new java.util.IdentityHashMap<>();
        int n = 0;
        if (rate != null) jars.removeIf(j -> !ratedNames.contains(j.fileName())); // everything above has read the whole set
        for (LegacyJar jar : jars) {
            if (LibraryBridges.obsoleteReason(jar) == null) outJars.put(jar, out.resolve("out-" + (n++) + ".jar"));
        }
        int threads = org.kylebeep.legacyconnector.loader.TranslationPool.defaultThreads(outJars.size());
        System.out.println("translating " + outJars.size() + " jar(s) on " + threads + " thread(s)");
        try (var pool = new org.kylebeep.legacyconnector.loader.TranslationPool(transformer, threads)) {
        for (LegacyJar jar : jars) {
            if (outJars.containsKey(jar)) pool.submit(jar, outJars.get(jar), peers.get(jar.version));
        }
        for (LegacyJar jar : jars) {
            String obsolete = LibraryBridges.obsoleteReason(jar);
            if (obsolete != null) {
                records.add(record(jar, "obsolete", obsolete, null, 0));
                System.out.println(jar.fileName() + ": obsolete on 1.21.1 (" + obsolete + ")");
                continue;
            }
            Path outJar = outJars.get(jar);
            org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer.Result result;
            try {
                result = pool.take(jar, outJar, peers.get(jar.version));
            } catch (IOException | RuntimeException e) {
                // a jar the translator cannot write (a method past the JVM's 64 KB limit after a rewrite, a malformed class) fails alone:
                // it is rated as failing, and the rest of the set is still checked
                JsonObject failed = record(jar, "unresolved", "translation failed: " + e, null, 0);
                failed.addProperty("translationFailed", true);
                records.add(failed);
                System.out.println(jar.fileName() + ": translation failed (" + e + ")");
                continue;
            }
            checkAccess(jar, outJar, peers.get(jar.version), result.links);
            JsonObject rec = record(jar, result.links.errorCount() == 0 ? "links" : "unresolved", null, result.links, result.classes);
            if (missingDeps.containsKey(jar)) {
                // not a defect of the layer: the pack lacks a library the mod declares as required
                // the mod still loads in the game (FML would not have started it); true when everything else it uses links
                if (result.links.errorCount() == 0) rec.addProperty("linksWithoutDependency", true);
                rec.addProperty("result", "missing-dependency");
                JsonArray deps = new JsonArray();
                missingDeps.get(jar).forEach(deps::add);
                rec.add("missingDependencies", deps);
                rec.addProperty("reason", missingDeps.get(jar).get(0));
            }
            leftOut(rec, result);
            records.add(rec);
            recordsByOutJar.put(outJar, rec);
            // -Dlegacyconnector.check.keep=<dir>: keep the translated jars (for ./gradlew textureReport)
            String keep = LoaderFlags.CHECK_KEEP.get();
            if (keep != null && !keep.isBlank() && Files.isRegularFile(outJar)) {
                Files.createDirectories(Path.of(keep));
                Files.copy(outJar, Path.of(keep).resolve(jar.fileName().replaceAll("[^A-Za-z0-9._-]", "_") + ".translated.jar"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            if (jsonPath != null) rec.add("stubbedSuperOnly", superOnly(outJar, result.links.stubbedMembers.keySet()));
            verifyBytecode(index, jar, outJar, peers.get(jar.version), rec);
            auditJar(index, liveness, jar, outJar, rec);
            originals.add(jar.existing());
            demand.computeIfAbsent(jar.version, v -> new SynthDemand()).merge(result.demand);
            System.out.println(jar.fileName() + " [" + jar.version.id() + ", " + jar.versionEvidence + "]: " + result.classes + " classes, "
                    + result.links.errorCount() + " unresolved, " + result.links.synthesizedClasses.size() + " synthesized classes, "
                    + result.links.stubbedMembers.size() + " synthesized members");
            if (Files.isRegularFile(outJar)) {
                var absent = MissingStandInMembers.of(outJar, index);
                if (!absent.isEmpty()) {
                    JsonArray list = new JsonArray();
                    absent.forEach(list::add);
                    rec.add("missingStandInMembers", list);
                    absent.forEach(member -> System.out.println("  missing on a stand-in: " + member));
                }
            }
            if (jar.coreModClass != null) System.out.println("  coremod: " + jar.coreModClass + " (not executed)");
            for (String note : result.notes) System.out.println("  note: " + note);
            for (String handler : result.mixinsInPlace) System.out.println("  mixin handler: " + handler); // tab-separated: handler, kind, classes, methods, verdict
            for (String w : result.links.missingClassAssign) System.out.println("  warning: " + w);
            if (!result.links.missingClassAssign.isEmpty()) { JsonArray wl = new JsonArray(); result.links.missingClassAssign.forEach(wl::add); rec.add("missingClassAssign", wl); }
            if (!"-q".equals(LoaderFlags.CHECK_QUIET.get(""))) System.out.print(result.links.render());
        }
        }
        // each jar linked against its own classes first; what a pack holding two of the jars would break in their shared packages is listed beside that
        sharedConflicts(outJars, recordsByOutJar);
        openAbstracts(recordsByOutJar);
        checkAssets(recordsByOutJar, originals);
        if (!"false".equalsIgnoreCase(LoaderFlags.CHECK_VERIFY.get())) {
            System.out.println("verify: " + VERIFY_TOTALS[0] + " classes, " + VERIFY_TOTALS[1] + " methods, " + VERIFY_TOTALS[2] + " findings in " + VERIFY_TOTALS[3] + " groups (all jars)");
            if (!GLOBAL_UNKNOWN.isEmpty()) {
                // by package prefix (first three segments): mostly optional integrations with mods that are not in the set
                Map<String, Integer> byPrefix = new java.util.TreeMap<>();
                for (String u : GLOBAL_UNKNOWN) {
                    String[] seg = u.split("/");
                    byPrefix.merge(String.join("/", java.util.Arrays.copyOf(seg, Math.min(3, seg.length - 1 < 1 ? 1 : seg.length - 1))), 1, Integer::sum);
                }
                System.out.println("  " + GLOBAL_UNKNOWN.size() + " distinct unknown types treated as assignable (the verifier is blind there), by package: "
                        + byPrefix.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12).map(e -> e.getKey() + " " + e.getValue()).toList());
            }
            GLOBAL_GROUPS.forEach((k, g) -> {
                System.out.println("  " + g.sites + " site(s) in " + g.jars.size() + " jar(s): " + k);
                if (g.example != null) System.out.println("    e.g. " + g.example);
                System.out.println("    jars: " + String.join(", ", g.jars.stream().limit(8).toList()) + (g.jars.size() > 8 ? ", ..." : ""));
            });
        }
        if (jsonPath != null) {
            if (rate != null) {
                JsonArray rated = new JsonArray();
                for (var r : records) if (ratedNames.contains(r.getAsJsonObject().get("jar").getAsString())) rated.add(r);
                records = rated;
            }
            Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
            Files.writeString(Path.of(jsonPath), gson.toJson(records) + "\n");
        }
        for (var e : demand.entrySet()) {
            Map<String, byte[]> classes = new SynthJarBuilder(e.getKey(), index, CheckJar.class.getClassLoader(), e.getValue()).build();
            System.out.println("Synthesized " + classes.size() + " " + e.getKey().id() + " classes (" + e.getValue().helperCount() + " helpers)");
            verify(classes);
            keepSynthesized(e.getKey(), classes);
        }
        // -Dlegacyconnector.check.verify.fail=true: a non-zero exit code when the bytecode verification found anything (CI use)
        if ("true".equalsIgnoreCase(LoaderFlags.CHECK_VERIFY_FAIL.get()) && VERIFY_TOTALS[2].get() > 0) System.exit(1);
    }

    /** The conflicts of the translated jars' shared packages ({@code SplitPackageResolver.conflicts}), printed and added to the records as "sharedConflicts". */
    private static void sharedConflicts(Map<LegacyJar, Path> outJars, Map<Path, JsonObject> records) {
        List<Path> translated = new ArrayList<>();
        Map<Path, java.util.Set<String>> ids = new java.util.HashMap<>();
        Map<Path, LegacyJar> jarOf = new java.util.HashMap<>();
        for (var e : outJars.entrySet()) {
            if (records.containsKey(e.getValue())) jarOf.put(e.getValue(), e.getKey());
        }
        for (Path p : records.keySet()) { // the set's order
            if (!jarOf.containsKey(p) || !Files.isRegularFile(p)) continue;
            translated.add(p);
            ids.put(p, new java.util.HashSet<>(jarOf.get(p).mods.stream().map(m -> m.legacyId).filter(java.util.Objects::nonNull).toList()));
        }
        try {
            for (var c : org.kylebeep.legacyconnector.loader.SplitPackageResolver.conflicts(translated, ids)) {
                String with = jarOf.get(c.servedBy()).fileName();
                System.out.println(conflictLine(jarOf.get(c.jar()).fileName(), with, c.members()));
                records.get(c.jar()).asMap().computeIfAbsent("sharedConflicts", k -> new JsonArray()).getAsJsonArray().add(conflictJson(with, c.members()));
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("Shared package check failed: " + e);
        }
    }

    static String conflictLine(String jar, String with, List<String> members) {
        return "shared packages: " + jar + " together with " + with + ": the game serves the copy of " + with + ", which lacks " + members.size() + " member(s) it uses: "
                + String.join(", ", members.subList(0, Math.min(3, members.size()))) + (members.size() > 3 ? ", ..." : "");
    }

    private static JsonObject conflictJson(String with, List<String> members) {
        JsonObject o = new JsonObject();
        o.addProperty("with", with);
        o.addProperty("count", members.size());
        JsonArray examples = new JsonArray();
        members.stream().limit(5).forEach(examples::add);
        o.add("members", examples);
        return o;
    }

    /**
     * Rendering smoke test of every translated jar ({@link ResourceCheck}): missing textures, models and blockstate models, added to each record
     * as "assets". Needs the vanilla 1.21.1 client jar ({@code -Dlegacyconnector.check.vanillaJar=...}, found in the Gradle cache otherwise);
     * without it the check is skipped. {@code -Dlegacyconnector.check.assets=false} switches it off.
     */
    private static void checkAssets(Map<Path, JsonObject> records, List<Path> originals) {
        if ("false".equalsIgnoreCase(LoaderFlags.CHECK_ASSETS.get()) || records.isEmpty()) return;
        Path vanilla = vanillaJar();
        if (vanilla == null) {
            System.out.println("Asset check skipped: the vanilla 1.21.1 client jar was not found (set -Dlegacyconnector.check.vanillaJar)");
            return;
        }
        try (ResourceCheck.Index index = new ResourceCheck.Index()) {
            index.add(vanilla);
            for (Path jar : records.keySet()) index.add(jar);
            for (Path jar : originals) index.addOriginal(jar);
            int withProblems = 0, layer = 0, mod = 0;
            for (var e : records.entrySet()) {
                JsonObject assets = ResourceCheck.check(e.getKey(), index);
                e.getValue().add("assets", assets);
                int l = assets.get("layer").getAsInt();
                if (l > 0) withProblems++;
                layer += l;
                mod += assets.get("mod").getAsInt();
            }
            System.out.println("Asset check: " + withProblems + " of " + records.size() + " jars have asset references the translation lost ("
                    + layer + " in total); " + mod + " more are missing from the mods' own jars too");
        } catch (IOException | RuntimeException e) {
            System.out.println("Asset check failed: " + e);
        }
    }

    private static Path vanillaJar() {
        String configured = LoaderFlags.CHECK_VANILLA_JAR.get();
        if (configured != null && !configured.isBlank()) return Files.isRegularFile(Path.of(configured)) ? Path.of(configured) : null;
        Path cached = Path.of(System.getProperty("user.home"), ".gradle", "caches", "neoformruntime", "artifacts", "minecraft_1.21.1_client.jar");
        if (Files.isRegularFile(cached)) return cached;
        // a fresh checkout (CI): the dev environment's own copy of the client resources, created by the build
        try (var jars = Files.list(Path.of("build", "moddev", "artifacts"))) {
            return jars.filter(j -> j.getFileName().toString().contains("minecraft-resources") && j.toString().endsWith(".jar")).findFirst().orElse(null);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static JsonObject record(LegacyJar jar, String result, String reason, LinkReport links, int classes) {
        JsonObject r = new JsonObject();
        r.addProperty("jar", jar.fileName());
        r.addProperty("mc", jar.version.id());
        r.addProperty("result", result);
        JsonArray mods = new JsonArray();
        for (LegacyModDecl m : jar.listedMods()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", m.legacyId);
            o.addProperty("name", m.name);
            o.addProperty("version", m.version);
            if (m.containerOnly) o.addProperty("source", "coremod container");
            mods.add(o);
        }
        r.add("mods", mods);
        if (reason != null) r.addProperty("reason", reason);
        if (jar.coreModClass != null) r.addProperty("coremod", jar.coreModClass);
        if (links != null) {
            r.addProperty("classes", classes);
            r.addProperty("unresolved", links.errorCount());
            r.addProperty("synthesizedClasses", links.synthesizedClasses.size());
            r.addProperty("synthesizedMembers", links.stubbedMembers.size());
            r.add("missing", members(links.missingClasses, links.missingShimMembers, links.missingLibraryMembers, links.missingLwjglClasses, links.inaccessibleMembers));
            // legacy API the layer generated as empty stubs: it links but does nothing, so it is a gap in behaviour (tools/compat/missing_report.py)
            r.add("stubbed", members(links.stubbedMembers));
            // calls to @Optional.Method members removed for an absent mod: guarded optional integrations, not failures
            r.add("optional", members(links.optionalMembers));
        }
        return r;
    }

    /** The in-place lanes call the game directly: what they use must be open to them ({@link AccessCheck}); the older lanes go through the shim. */
    private static void checkAccess(LegacyJar jar, Path outJar, Map<String, ClassInfo> peers, org.kylebeep.legacyconnector.loader.transform.LinkReport links) {
        if (jar.version != LegacyVersion.V1_20_1 || !Files.isRegularFile(outJar)) return;
        try {
            Map<String, ClassInfo> known = new java.util.HashMap<>(MODERN_LIBS);
            if (peers != null) known.putAll(peers);
            var access = new AccessCheck(AccessCheck.classpath(CheckJar.class.getClassLoader()), known);
            for (var urls = CheckJar.class.getClassLoader().getResources("META-INF/accesstransformer.cfg"); urls.hasMoreElements(); ) {
                try (InputStream in = urls.nextElement().openStream()) {
                    access.transformer(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            for (Path other : ALL_ORIGINALS) access.transformerOf(other);
            access.transformerOf(outJar);
            links.inaccessibleMembers.putAll(access.check(outJar));
        } catch (IOException | RuntimeException e) {
            System.out.println(jar.fileName() + ": access check failed: " + e);
        }
    }

    /**
     * What "result" does not count on the in-place lanes: the references replaced by stand-ins ("links" with them is not "everything exists"; mixin
     * handler bodies included) and, as their own kind, the mixin targets and members the translation dropped. Neither changes the result.
     */
    static void leftOut(JsonObject rec, org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer.Result result) {
        add(rec, "softSymbols", result.softSymbols);
        add(rec, "mixinDropped", result.mixinDropped());
    }

    private static void add(JsonObject rec, String key, List<String> values) {
        if (values.isEmpty()) return;
        JsonArray a = new JsonArray();
        values.forEach(v -> a.add(v.replace('/', '.')));
        rec.add(key, a);
    }

    /** The stubbed methods the jar only reaches as {@code super.x()} from its own override of x ({@code tools/compat/copy_survey.py}). */
    private static JsonArray superOnly(Path outJar, java.util.Set<String> stubbed) {
        JsonArray a = new JsonArray();
        if (stubbed.isEmpty()) return a;
        try {
            org.kylebeep.legacyconnector.loader.tools.copysurvey.SuperCalls.only(outJar, stubbed).forEach(m -> a.add(m.replace('/', '.')));
        } catch (IOException | RuntimeException e) {
            System.out.println(outJar.getFileName() + ": super calls unreadable: " + e);
        }
        return a;
    }

    /** Every reference of the groups (the site's notes only show the first few; tools/compat/missing_report.py ranks all of them). */
    @SafeVarargs
    private static JsonArray members(Map<String, TreeSet<String>>... groups) {
        JsonArray a = new JsonArray();
        for (var g : groups) {
            for (var e : g.entrySet()) a.add(e.getKey().replace('/', '.'));
        }
        return a;
    }

    /** Game classes whose {@code final} an access transformer removes: the layer's own, the loaded jars' (the set), and the checked jar's. */
    private static final java.util.Set<String> UNFINAL = new java.util.TreeSet<>();
    private static boolean unfinalLoaded;

    private static java.util.Set<String> unfinalClasses(Path translatedJar) {
        synchronized (UNFINAL) {
            if (!unfinalLoaded) {
                unfinalLoaded = true;
                try {
                    for (var urls = CheckJar.class.getClassLoader().getResources("META-INF/accesstransformer.cfg"); urls.hasMoreElements(); ) {
                        try (InputStream in = urls.nextElement().openStream()) {
                            BytecodeCheck.parseFinalRemovals(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), UNFINAL);
                        }
                    }
                } catch (IOException ignored) {
                    // classpath resources only
                }
                for (Path jar : ALL_ORIGINALS) addAccessTransformer(jar, UNFINAL);
            }
        }
        java.util.Set<String> all = new java.util.TreeSet<>(UNFINAL);
        addAccessTransformer(translatedJar, all);
        return all;
    }

    private static void addAccessTransformer(Path jar, java.util.Set<String> into) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            var e = zip.getEntry("META-INF/accesstransformer.cfg");
            if (e != null) {
                try (InputStream in = zip.getInputStream(e)) {
                    BytecodeCheck.parseFinalRemovals(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), into);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // not a zip or unreadable: the other checks report it
        }
    }

    /** The original jars of the set, read once for their access transformers. */
    private static final List<Path> ALL_ORIGINALS = new ArrayList<>();

    /** Class headers of the non-legacy jars of the set (modern libraries), for the verifier's type relations. */
    private static final Map<String, ClassInfo> MODERN_LIBS = new java.util.HashMap<>();

    private static void readModernLibrary(Path jar) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                var entry = en.nextElement();
                if (!entry.getName().endsWith(".class") || entry.getName().startsWith("META-INF/")) continue;
                try (InputStream in = zip.getInputStream(entry)) {
                    var node = new org.objectweb.asm.tree.ClassNode();
                    new org.objectweb.asm.ClassReader(in.readAllBytes()).accept(node, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
                    ClassInfo info = new ClassInfo(node.name, node.superName, node.interfaces == null ? List.of() : node.interfaces, node.access);
                    for (var m : node.methods) info.methods.put(m.name + m.desc, m.access);
                    MODERN_LIBS.put(node.name, info);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // not a zip: reported as not-legacy anyway
        }
    }

    /** One finding group over the whole set (the same type pair in several jars is one group), for the closing report. */
    private static final class GlobalGroup {
        int sites;
        final java.util.Set<String> jars = new java.util.TreeSet<>();
        String example;
    }

    /** Types no jar, shim or classpath entry could resolve (assumed assignable): the verifier is blind there. */
    private static final java.util.Set<String> GLOBAL_UNKNOWN = new java.util.TreeSet<>();

    private static final Map<String, GlobalGroup> GLOBAL_GROUPS = new java.util.LinkedHashMap<>();

    /** Totals over all jars, for the closing "verify:" line. */
    private static final java.util.concurrent.atomic.AtomicInteger[] VERIFY_TOTALS = {new java.util.concurrent.atomic.AtomicInteger(), new java.util.concurrent.atomic.AtomicInteger(),
            new java.util.concurrent.atomic.AtomicInteger(), new java.util.concurrent.atomic.AtomicInteger()};

    /**
     * Data-flow verification of the translated classes ({@link BytecodeCheck}); on by default, {@code -Dlegacyconnector.check.verify=false}
     * (Gradle {@code -Pverify=false}) skips it. Failures are listed in the record as {@code verifyErrors} and grouped in {@code verify}.
     */
    private static void verifyBytecode(ShimIndex index, LegacyJar jar, Path outJar, Map<String, ClassInfo> peers, JsonObject rec) {
        if ("false".equalsIgnoreCase(LoaderFlags.CHECK_VERIFY.get())) return;
        try {
            Map<String, ClassInfo> known = new java.util.HashMap<>(MODERN_LIBS);
            if (peers != null) known.putAll(peers);
            var hierarchy = new org.kylebeep.legacyconnector.loader.transform.Hierarchy(index, CheckJar.class.getClassLoader(), known, jar.version);
            BytecodeCheck check = BytecodeCheck.run(outJar, hierarchy, unfinalClasses(outJar));
            VERIFY_TOTALS[0].addAndGet(check.classesChecked);
            VERIFY_TOTALS[1].addAndGet(check.methodsChecked);
            VERIFY_TOTALS[2].addAndGet(check.findingCount);
            for (BytecodeCheck.Group g : check.groups.values()) {
                String key = g.expected.isEmpty() ? g.message : g.found + " is not assignable to " + g.expected;
                GlobalGroup gg = GLOBAL_GROUPS.computeIfAbsent(key, k -> new GlobalGroup());
                gg.sites += g.sites;
                gg.jars.add(jar.fileName());
                if (gg.example == null && !g.examples.isEmpty()) gg.example = g.examples.get(0).site();
            }
            VERIFY_TOTALS[3].set(GLOBAL_GROUPS.size());
            GLOBAL_UNKNOWN.addAll(check.unknownTypes);
            rec.addProperty("verifyFailures", check.failureCount);
            rec.add("verify", check.toJson());
            System.out.println("  " + check.summary());
            if (check.failureCount > 0) {
                JsonArray list = new JsonArray();
                check.failures.forEach(list::add);
                rec.add("verifyErrors", list);
                for (BytecodeCheck.Group g : check.groups.values()) {
                    System.out.println("    " + g.sites + " site(s): " + g.describe());
                    for (BytecodeCheck.Finding f : g.examples) System.out.println("      " + f.site());
                }
            }
        } catch (Exception | LinkageError e) {
            System.out.println("  bytecode verification skipped: " + e);
        }
    }

    /**
     * {@link OpenAbstracts} over every translated jar of the set, each seeing the others' classes: listed in the record as {@code abstractOpen}. The jar's
     * result is not changed by it (the method may never be called).
     */
    private static void openAbstracts(Map<Path, JsonObject> records) {
        Map<Path, List<byte[]>> classes = new java.util.LinkedHashMap<>();
        Map<String, ClassInfo> known = new java.util.HashMap<>(MODERN_LIBS);
        for (Path outJar : records.keySet()) {
            if (!Files.isRegularFile(outJar)) continue;
            List<byte[]> own = new ArrayList<>();
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(outJar.toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    var entry = en.nextElement();
                    if (!entry.getName().endsWith(".class") || entry.getName().startsWith("META-INF/")) continue;
                    try (InputStream in = zip.getInputStream(entry)) {
                        own.add(in.readAllBytes());
                    }
                }
                for (byte[] b : own) {
                    ClassInfo info = OpenAbstracts.read(b);
                    known.put(info.name, info);
                }
                classes.put(outJar, own);
            } catch (IOException | RuntimeException e) {
                System.out.println(outJar.getFileName() + ": abstract method check skipped: " + e);
            }
        }
        var others = OpenAbstracts.classpath(CheckJar.class.getClassLoader(), known);
        classes.forEach((outJar, own) -> {
            List<String> open = OpenAbstracts.find(own, others);
            if (open.isEmpty()) return;
            JsonObject rec = records.get(outJar);
            JsonArray a = new JsonArray();
            open.forEach(a::add);
            rec.add("abstractOpen", a);
            System.out.println(rec.get("jar").getAsString() + ": abstract methods left open (AbstractMethodError when called): " + open.size());
            int limit = "-q".equals(LoaderFlags.CHECK_QUIET.get("")) ? 5 : open.size();
            open.stream().limit(limit).forEach(o -> System.out.println("    " + o));
        });
    }

    private static final org.kylebeep.legacyconnector.loader.audit.AuditAllowlist ALLOWLIST = org.kylebeep.legacyconnector.loader.audit.AuditAllowlist.load();

    /** The translation-time audit ({@link org.kylebeep.legacyconnector.loader.audit.TranslationAudit}); on by default, {@code -Pauditoff} would skip it by an empty liveness index. */
    private static void auditJar(ShimIndex index, ShimLiveness liveness, LegacyJar jar, Path outJar, JsonObject rec) {
        if (liveness.isEmpty() || !Files.isRegularFile(outJar)) return;
        try {
            var audit = org.kylebeep.legacyconnector.loader.audit.TranslationAudit.run(outJar, jar.version, index, liveness, ALLOWLIST);
            rec.add("audit", audit.json());
            System.out.print(audit.text(3, "  "));
        } catch (Exception | LinkageError e) {
            System.out.println("  translation audit skipped: " + e);
        }
    }

    /** Defines and links every generated class; VerifyError / IncompatibleClassChangeError mean a generator bug. */
    /**
     * With {@code -Dlegacyconnector.check.keep=<dir>}: writes the synthesized API of one legacy version to {@code <dir>/synth/synth-<version>.jar}, the
     * classes the game generates for the set at launch, so a class path audit of the kept jars ({@code tools/dev/LinkAudit.java}) can put them on its
     * platform list. The subfolder keeps it out of the folder of mod jars.
     */
    static void keepSynthesized(LegacyVersion version, Map<String, byte[]> classes) throws IOException {
        String keep = LoaderFlags.CHECK_KEEP.get();
        if (keep == null || keep.isBlank() || classes.isEmpty()) return;
        Path dir = Path.of(keep).resolve("synth");
        Files.createDirectories(dir);
        Path jar = dir.resolve("synth-" + version.id() + ".jar");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
            for (var c : new java.util.TreeMap<>(classes).entrySet()) {
                zip.putNextEntry(new java.util.zip.ZipEntry(c.getKey().replace('.', '/') + ".class"));
                zip.write(c.getValue());
                zip.closeEntry();
            }
        }
        System.out.println("Kept the synthesized " + version.id() + " API in " + jar);
    }

    private static void verify(Map<String, byte[]> classes) {
        ClassLoader loader = new URLClassLoader(new URL[0], CheckJar.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = classes.get(name.replace('.', '/'));
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        int ok = 0;
        List<String> bad = new ArrayList<>();
        for (String name : classes.keySet()) {
            try {
                Class<?> c = Class.forName(name.replace('/', '.'), false, loader);
                // getDeclaredMethods links the class (verifies it) without running static initializers.
                c.getDeclaredMethods();
                ok++;
            } catch (VerifyError | ClassFormatError | IncompatibleClassChangeError e) {
                bad.add(name + ": " + e);
            } catch (Throwable t) {
                ok++; // missing client classes on this classpath etc. - not a generator problem
            }
        }
        System.out.println("  verified " + ok + "/" + classes.size() + " generated classes" + (bad.isEmpty() ? "" : ", FAILURES:"));
        for (String b : bad) System.out.println("    " + b);
    }
}
