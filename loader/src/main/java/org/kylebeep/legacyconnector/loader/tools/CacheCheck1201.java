package org.kylebeep.legacyconnector.loader.tools;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyJarInspector;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.LibraryBridges;
import org.kylebeep.legacyconnector.loader.NativeLibraries1201;
import org.kylebeep.legacyconnector.loader.SetAnswers1201;
import org.kylebeep.legacyconnector.loader.SideBySide;
import org.kylebeep.legacyconnector.loader.SideBySidePlanner;
import org.kylebeep.legacyconnector.loader.meta.ModMetadataGenerator;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.transform.LegacyJarTransformer;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Tables;
import org.kylebeep.legacyconnector.loader.transform.PeerClasses;
import org.kylebeep.legacyconnector.loader.transform.TranslationDeps;

/**
 * Developer tool: {@code CacheCheck1201 <shim-index.txt> <list of 1.20.1 jars, one path per line> <folder of native jars> <cache folder>}. Does what a launch
 * does with the translation cache of a 1.20.1 mod set, offline: translates the jars whose recorded answers ({@link TranslationDeps}) changed since the last
 * run on that cache folder and says which and why. Run it on a set, change the set, run it again, and compare the entries with those of a run on an empty
 * folder: they have to be the same byte for byte. Entries are named after the jar's file name and content.
 */
public final class CacheCheck1201 {
    private CacheCheck1201() {}

    public static void main(String[] args) throws Exception {
        ShimIndex index;
        try (InputStream in = Files.newInputStream(Path.of(args[0]))) {
            index = ShimIndex.read(in);
        }
        Path natives = Path.of(args[2]), cache = Path.of(args[3]);
        Files.createDirectories(cache);
        List<LibraryBridges.Bridge> bridges = LibraryBridges.active(natives);
        LegacyVersion.setBridges(bridges);
        Set<String> installed = LibraryBridges.installedModernIds();
        List<LegacyJar> jars = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            if (line.isBlank()) continue;
            LegacyJar jar = LegacyJarInspector.inspect(Path.of(line.strip()));
            if (jar == null || jar.version != LegacyVersion.V1_20_1 || LibraryBridges.replacing(jar, bridges) != null || LibraryBridges.obsoleteReason(jar) != null) continue;
            if (jar.mods.stream().anyMatch(m -> !ids.add(m.modernId()))) continue; // two builds of a mod: the game loads one
            jars.add(jar);
        }
        SideBySide.setCurrent(SideBySidePlanner.plan(jars, installed, new Properties(), List.of()).plan());
        Mc1201Tables.setFallbackRoots(NativeLibraries1201.fallbackRoots(jars, installed));
        Mc1201Tables.setInstalled(installed);
        ModMetadataGenerator.setLoadedMods(jars.stream().flatMap(j -> j.mods.stream()).map(LegacyModDecl::fmlId).toList());
        Map<String, String> hosted = new HashMap<>();
        for (LegacyJar j : jars) for (LegacyModDecl d : j.mods) hosted.putIfAbsent(d.modernId(), (j.sourceVersion != null ? j.sourceVersion : j.version).id());
        ModMetadataGenerator.setHostedVersions(hosted);

        LegacyJarTransformer transformer = new LegacyJarTransformer(index, CacheCheck1201.class.getClassLoader());
        Map<LegacyJar, Path> outs = new LinkedHashMap<>();
        String key = SetAnswers1201.launchKey(bridges, "CLIENT").toString();
        Map<Path, String> digests = new HashMap<>();
        for (LegacyJar jar : jars) digests.put(jar.existing(), TranslationDeps.digest(new String(Files.readAllBytes(jar.existing()), StandardCharsets.ISO_8859_1)));
        for (LegacyJar jar : jars) outs.put(jar, cache.resolve(jar.fileName() + "-" + TranslationDeps.digest(digests.get(jar.existing()) + jar.sourceVersion + key) + ".jar"));
        SetAnswers1201 answers = new SetAnswers1201(transformer, () -> jars, p -> java.util.HexFormat.of().parseHex(digests.get(p)), cache, "check", () -> {});
        org.kylebeep.legacyconnector.loader.transform.RuntimeProviders1201.setIndex(answers::runtimeProviders);

        long start = System.nanoTime();
        Map<LegacyJar, String> stale = new LinkedHashMap<>();
        for (var e : outs.entrySet()) {
            String why = Files.exists(e.getValue()) ? TranslationDeps.mismatch(side(e.getValue(), ".deps.txt"), answers, null) : "(not translated yet)";
            if (why != null) stale.put(e.getKey(), why);
        }
        System.out.println(stale.size() + " of " + jars.size() + " jars are translated (answers checked in " + (System.nanoTime() - start) / 1_000_000 + " ms)");
        Map<String, ClassInfo> peers = Map.of();
        if (!stale.isEmpty()) {
            PeerClasses set = new PeerClasses();
            for (LegacyJar jar : jars) set.add(transformer.scan(jar, Set.of()));
            peers = set.classes();
        }
        Map<String, ClassInfo> all = peers;
        int whole = 0, failed = 0;
        Map<LegacyJar, Future<TranslationDeps>> work = new LinkedHashMap<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (LegacyJar jar : stale.keySet()) {
                Path out = outs.get(jar);
                Callable<TranslationDeps> one = () -> {
                    TranslationDeps deps = new TranslationDeps(answers);
                    LegacyJarTransformer.Result r = deps.during(() -> transformer.transform(jar, out, deps.peers(all)));
                    r.demand.write(side(out, ".synth.txt"));
                    Files.writeString(side(out, ".links.txt"), String.join("\n", r.notes) + "\n" + r.links.render());
                    deps.write(side(out, ".deps.txt"), null);
                    return deps;
                };
                work.put(jar, pool.submit(one));
            }
            for (var e : work.entrySet()) {
                String result = "";
                try {
                    if (e.getValue().get().whole()) {
                        whole++;
                        result = " WHOLE SET";
                    }
                } catch (java.util.concurrent.ExecutionException ex) {
                    failed++;
                    result = " FAILED " + ex.getCause();
                    Files.deleteIfExists(outs.get(e.getKey()));
                }
                System.out.println("  " + e.getKey().fileName() + ": " + stale.get(e.getKey()) + result);
            }
        }
        // the answers given while translating have to be the ones the next launch gives
        Map<String, String> unstable = new TreeMap<>();
        for (LegacyJar jar : stale.keySet()) {
            if (!Files.exists(outs.get(jar))) continue;
            String why = TranslationDeps.mismatch(side(outs.get(jar), ".deps.txt"), answers, null);
            if (why != null) unstable.put(jar.fileName(), why);
        }
        System.out.println("whole " + whole + ", failed " + failed + ", answered differently afterwards " + unstable);
        Files.write(cache.resolve("entries.txt"), outs.values().stream().map(p -> p.getFileName().toString()).toList());
    }

    private static Path side(Path out, String suffix) throws IOException {
        return out.resolveSibling(out.getFileName() + suffix);
    }
}
