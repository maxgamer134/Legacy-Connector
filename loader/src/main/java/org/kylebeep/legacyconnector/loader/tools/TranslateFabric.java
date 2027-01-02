package org.kylebeep.legacyconnector.loader.tools;

import org.kylebeep.legacyconnector.loader.transform.mixin1201.HandlerSources;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.loader.LoaderFlags;
import org.kylebeep.legacyconnector.loader.fabric.FabricLane;
import org.kylebeep.legacyconnector.loader.fabric.FabricSource;
import org.kylebeep.legacyconnector.loader.fabric.FabricTranslator;
import org.kylebeep.legacyconnector.loader.fabric.GameCode;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.shim.ShimIndexGenerator;
import org.kylebeep.legacyconnector.loader.transform.NativeClasses1201;
import org.kylebeep.legacyconnector.loader.transform.SoftLink1201;

/**
 * Developer tool: {@code TranslateFabric <shim-index.txt> <output folder> <Fabric jar>...} translates jars as one mod set without the game, writes
 * the jars Connector would get and prints, per jar, the notes and the Minecraft symbols without a counterpart (stand-ins). {@code @list.txt} names a file
 * with one jar path per line. {@code mc=1.19.2} says of which Minecraft version the jars after it are (default 1.20.1). {@code api=<forgified-fabric-api jar>} before the jars makes the translation read the installed Fabric API, as in the game (a
 * class or injected method it does not have is then reported). {@code game=<Mojang's 1.21.1 jar>;<NeoForge's patched one>} (deobfuscated) finds injections
 * without a place in 1.21.1, as in the game. {@code side=CLIENT|SERVER} takes out what only the other side has, as in the game. {@code -Dlegacyconnector.check.layerClasses=<classes folder>} lets the link check see the layer's own helpers.
 */
public final class TranslateFabric {
    private TranslateFabric() {}

    public static void main(String[] args) throws Exception {
        ShimIndex index;
        try (InputStream in = Files.newInputStream(Path.of(args[0]))) {
            index = ShimIndex.read(in);
        }
        String layer = LoaderFlags.CHECK_LAYER_CLASSES.get();
        if (layer != null && !layer.isBlank()) SoftLink1201.layerIndex(ShimIndexGenerator.index(Path.of(layer), "org/kylebeep/legacyconnector/"));
        Map<Path, FabricSource> jars = new java.util.LinkedHashMap<>();
        FabricSource source = FabricSource.MC_1_20_1;
        Path work = ToolTemp.createDirectory("legacyconnector-fabric");
        Map<String, ClassInfo> platform = Map.of();
        GameCode game = GameCode.NONE;
        String side = null;
        List<Path> natives = List.of();
        Map<String, String> installed = new java.util.HashMap<>();
        for (int i = 2; i < args.length; i++) {
            if (args[i].startsWith("api=")) {
                List<Path> modules = FabricLane.modules(Path.of(args[i].substring(4)), Files.createDirectory(work.resolve("api")));
                NativeClasses1201.setJars(modules);
                natives = modules;
                platform = FabricLane.mixinAdditions(modules);
            } else if (args[i].startsWith("native=")) { // native=<Connector's jar>;<a Fabric mod for 1.21.1>;... after api=
                List<Path> files = java.util.Arrays.stream(args[i].substring(7).split(";")).map(Path::of).toList();
                natives = new ArrayList<>(natives);
                for (Path mod : files.subList(1, files.size())) {
                    natives.add(mod);
                    natives.addAll(FabricLane.modules(mod, Files.createDirectory(work.resolve("native" + natives.size()))));
                    installed.putAll(FabricLane.idsOf(mod));
                }
                NativeClasses1201.setJars(natives, FabricLane.names(files.get(0)));
                platform = FabricLane.mixinAdditions(natives);
            } else if (args[i].startsWith("game=")) {
                String[] two = args[i].substring(5).split(";");
                game = new GameCode(Path.of(two[0]), Path.of(two[1]));
            } else if (args[i].startsWith("mc=")) {
                String mc = args[i].substring(3);
                source = java.util.Arrays.stream(FabricSource.values()).filter(s -> s.mc.equals(mc)).findAny().orElseThrow(() -> new IllegalArgumentException("no Fabric lane for " + mc));
            } else if (args[i].startsWith("side=")) side = args[i].substring(5);
            else if (args[i].startsWith("@")) {
                for (String l : Files.readAllLines(Path.of(args[i].substring(1)))) if (!l.isBlank()) jars.put(Path.of(l), source);
            } else jars.put(Path.of(args[i]), source);
        }
        FabricTranslator translator = new FabricTranslator(index, work).platform(platform).game(game).side(side).installed(installed);
        for (var jar : jars.entrySet()) translator.add(jar.getKey(), jar.getValue());
        Map<String, Integer> missing = new TreeMap<>();
        for (FabricTranslator.Result r : translator.translate(Path.of(args[1]))) {
            System.out.println("== " + r.file + " -> " + (r.failure == null ? r.output : "FAILED"));
            if (r.failure != null) r.failure.printStackTrace(System.out);
            for (String line : r.report) if (r.units.stream().noneMatch(u -> u.notes.contains(line))) System.out.println("  " + line);
            for (var unit : r.units) {
                for (String note : unit.notes) System.out.println("  " + note);
                for (String s : unit.softSymbols) {
                    System.out.println("  missing: " + s);
                    missing.merge(s, 1, Integer::sum);
                }
            }
            Path original = jars.keySet().stream().filter(p -> p.getFileName().toString().equals(r.file)).findFirst().orElse(null);
            if (r.failure == null && original != null) {
                HandlerSources.added(original, r.output).forEach((handler, call) -> System.out.println("  HANDLER WITHOUT ONE SOURCE (Connector's adapter stops): "
                        + handler + " at " + call));
            }
        }
        System.out.println(jars.size() + " jars translated, " + missing.size() + " distinct symbols without a counterpart");
    }
}
