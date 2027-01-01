package lccheck;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * Applies the mixins of the jars Connector wrote to the game's classes, with Mixin itself and without the game, so that every mixin that does not apply
 * shows at once. No code of the mods runs: the configs' plugins are taken out (a mixin a plugin would have turned off can so be reported here).
 */
final class MixinApply {
    private MixinApply() {}

    /** One line per mixin that did not apply: {@code [jar, "apply" or "apply-optional", mixin, what]}. */
    static List<String[]> run(List<Path> jars, List<URL> gameAndMods, MixinEnvironment.Side side, Path work) throws Exception {
        Path configs = Files.createDirectories(work.resolve("mixin-configs"));
        Map<String, String> configJar = new LinkedHashMap<>();
        Set<String> targets = new LinkedHashSet<>(), required = new LinkedHashSet<>();
        int n = 0;
        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (String config : configsOf(zip)) {
                    JsonObject json = read(zip, config);
                    if (json == null || !json.has("package")) continue;
                    String name = "lc" + n++ + "-" + config.replace('/', '-');
                    json.remove("plugin");
                    boolean must = !json.has("required") || json.get("required").getAsBoolean();
                    json.addProperty("required", false);
                    if (must) required.add(name);
                    if (json.has("refmap")) {
                        String refmap = json.get("refmap").getAsString();
                        ZipEntry e = zip.getEntry(refmap);
                        if (e != null) {
                            try (InputStream in = zip.getInputStream(e)) {
                                Files.write(configs.resolve(name + ".refmap"), in.readAllBytes());
                            }
                            json.addProperty("refmap", name + ".refmap");
                        }
                    }
                    Files.writeString(configs.resolve(name), json.toString(), StandardCharsets.UTF_8);
                    configJar.put(name, jar.getFileName().toString());
                    targetsOf(zip, json, side, targets);
                }
            }
        }
        List<URL> urls = new ArrayList<>(gameAndMods);
        urls.add(configs.toUri().toURL());
        URLClassLoader classes = new URLClassLoader(urls.toArray(new URL[0]), MixinApply.class.getClassLoader());
        MixinStandIn.classes = classes;
        // the transformer first: MixinExtras adds its parts to it
        IMixinTransformer transformer = MixinStandIn.factory.createTransformer();
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(side);
        try {
            // the layer's own injection point selector (@legacyconnector:lambda), registered by its mixin plugin in the game
            var register = classes.loadClass("org.kylebeep.legacyconnector.mixinplugin.LambdaSelector").getDeclaredMethod("register");
            register.setAccessible(true);
            register.invoke(null);
        } catch (ClassNotFoundException noLayer) {
            System.out.println("mixins applied without the layer's classes: hooks into them fail");
        }
        configJar.keySet().forEach(Mixins::addConfiguration);
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.INIT);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        List<String[]> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Map<String, byte[]> applied = new LinkedHashMap<>(), before = new LinkedHashMap<>();
        for (String target : targets) {
            MixinStandIn.problems.clear();
            try (InputStream in = classes.getResourceAsStream(target + ".class")) {
                if (in == null) continue; // another mod's class, or one only the other side has
                byte[] game = in.readAllBytes();
                byte[] mixed = transformer.transformClass(MixinEnvironment.getCurrentEnvironment(), target.replace('/', '.'), game);
                before.put(target, game);
                applied.put(target, mixed);
            } catch (Throwable t) {
                Throwable root = t;
                while (root.getCause() != null && root.getCause() != root) root = root.getCause();
                MixinStandIn.problems.add(root.toString());
            }
            for (String problem : MixinStandIn.problems) {
                String line = problem.replaceAll("\\s+", " ");
                if (!seen.add(line)) continue;
                String config = configJar.keySet().stream().filter(line::contains).findFirst().orElse(null);
                out.add(new String[] {config == null ? "-" : configJar.get(config), config == null || required.contains(config) ? "apply" : "apply-optional",
                        target.replace('/', '.'), line.substring(0, Math.min(line.length(), 700))});
            }
        }
        // the game's classes as the mixins left them: one the verifier refuses ends the game when it is first used. One loader for them, the mods and the
        // layer: a class two loaders define is two classes, and the verifier then refuses what the game takes
        Map<String, String> refused = new LinkedHashMap<>();
        try (URLClassLoader merged = loader(work.resolve("applied"), applied, gameAndMods); URLClassLoader plain = loader(work.resolve("unapplied"), before, gameAndMods)) {
            for (String target : applied.keySet()) {
                String problem = ConnectorCheck.problem(merged, applied.get(target), target);
                if (problem == null || ConnectorCheck.problem(plain, before.get(target), target) != null) continue;
                // one bad method of a superclass is reported by every subclass: once
                int at = problem.indexOf("Location:"), end = problem.indexOf('@', at + 1);
                if (refused.putIfAbsent(at < 0 || end < 0 ? problem : problem.substring(at, end), target) == null) {
                    out.add(new String[] {"-", "apply-verify", target.replace('/', '.'), problem});
                }
            }
        }
        System.out.println("mixins applied: " + configJar.size() + " configs, " + targets.size() + " target classes");
        return out;
    }

    private static URLClassLoader loader(Path dir, Map<String, byte[]> classes, List<URL> rest) throws IOException {
        for (var e : classes.entrySet()) {
            Path file = dir.resolve(e.getKey() + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, e.getValue());
        }
        Files.createDirectories(dir);
        List<URL> urls = new ArrayList<>();
        urls.add(dir.toUri().toURL());
        urls.addAll(rest);
        return new URLClassLoader(urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader());
    }

    private static List<String> configsOf(ZipFile zip) throws IOException {
        JsonObject meta = read(zip, "fabric.mod.json");
        List<String> out = new ArrayList<>();
        if (meta == null || !meta.has("mixins") || !meta.get("mixins").isJsonArray()) return out;
        for (JsonElement e : meta.getAsJsonArray("mixins")) {
            out.add(e.isJsonObject() ? e.getAsJsonObject().get("config").getAsString() : e.getAsString());
        }
        return out;
    }

    private static JsonObject read(ZipFile zip, String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("﻿", "")).getAsJsonObject();
        } catch (RuntimeException broken) {
            return null;
        }
    }

    private static void targetsOf(ZipFile zip, JsonObject config, MixinEnvironment.Side side, Set<String> into) throws IOException {
        String root = config.get("package").getAsString().replace('.', '/') + "/";
        for (String list : new String[] {"mixins", side == MixinEnvironment.Side.CLIENT ? "client" : "server"}) {
            JsonArray names = config.has(list) ? config.getAsJsonArray(list) : null;
            if (names == null) continue;
            for (JsonElement name : names) {
                ZipEntry e = zip.getEntry(root + name.getAsString().replace('.', '/') + ".class");
                if (e == null) continue;
                ClassNode node = new ClassNode();
                try (InputStream in = zip.getInputStream(e)) {
                    new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
                }
                for (List<AnnotationNode> annotations : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
                    if (annotations == null) continue;
                    for (AnnotationNode a : annotations) {
                        if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
                        for (int i = 0; i + 1 < a.values.size(); i += 2) {
                            if (!(a.values.get(i + 1) instanceof List<?> l)) continue;
                            for (Object o : l) into.add(o instanceof Type t ? t.getInternalName() : String.valueOf(o).replace('.', '/'));
                        }
                    }
                }
            }
        }
    }
}
