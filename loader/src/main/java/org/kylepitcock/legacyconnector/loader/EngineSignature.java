package org.kylepitcock.legacyconnector.loader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/**
 * Recognises a jar that looks like an engine or performance mod (the kind {@code engine-mods.tsv} lists: renderer, chunk, lighting, network, chat
 * signing, data fixer or memory patches) without the jar being on that list. It only FLAGS the jar: the jar still loads, and the report and the
 * offline probe name it so that a maintainer can add it to the list (client conveniences must load, so a guess never skips anything).
 *
 * <p>The signature: the jar registers no content (no registry calls of Forge, FML or Architectury) and ships no gameplay data (recipes, loot
 * tables, world generation, block or item tags); a large part of its classes are mixins; and most of its mixins target the game's engine (the
 * packages in {@link #ENGINE_PACKAGES}), not its gameplay (entities, blocks, items, screens). Gameplay tweaks built from mixins (a portal fix, a
 * despawn rule) target gameplay classes and are not flagged.
 */
public final class EngineSignature {
    /** References that mean the jar registers content of its own. */
    private static final String[] CONTENT_REFS = {
            "net/minecraftforge/registries/DeferredRegister", "net/minecraftforge/registries/RegisterEvent", "net/minecraftforge/event/RegistryEvent$Register",
            "net/minecraftforge/registries/RegistryObject", "net/minecraftforge/fml/common/registry/GameRegistry", "cpw/mods/fml/common/registry/GameRegistry",
            "dev/architectury/registry/registries/DeferredRegister", "dev/architectury/registry/registries/RegistrySupplier",
            "net/neoforged/neoforge/registries/DeferredRegister"};

    /** Data folders that mean gameplay content. */
    private static final Pattern GAMEPLAY_DATA = Pattern.compile(
            "^data/[^/]+/(recipes?|loot_tables?|worldgen|structures?|advancements?|forge/biome_modifier|neoforge/biome_modifier|tags/(blocks?|items?|entity_types?))/");

    /** Packages (and classes) of the game's engine: rendering, chunks, lighting, storage, networking, chat signing, data fixing, resource loading, threading. */
    static final List<String> ENGINE_PACKAGES = List.of(
            "com/mojang/blaze3d/", "net/minecraft/client/renderer/", "net/minecraft/client/resources/model/", "net/minecraft/client/multiplayer/",
            "net/minecraft/network/", "net/minecraft/server/network/", "net/minecraft/world/level/chunk/", "net/minecraft/world/level/lighting/",
            "net/minecraft/server/level/", "net/minecraft/world/level/entity/", "net/minecraft/world/level/storage/", "net/minecraft/nbt/",
            "net/minecraft/util/datafix/", "com/mojang/datafixers/", "net/minecraft/server/packs/", "net/minecraft/util/thread/", "net/minecraft/core/",
            "net/minecraft/world/level/block/state/", "net/minecraft/world/phys/shapes/", "net/minecraftforge/", "net/neoforged/", "com/mojang/math/",
            "net/minecraft/client/particle/", "net/minecraft/client/model/geom/", "net/minecraft/client/gui/font/", "net/minecraft/SharedConstants",
            // the multiplayer session: servers, connecting, Realms, the dedicated server, social screens (chat signing and reporting live here)
            "net/minecraft/realms/", "net/minecraft/server/dedicated/", "net/minecraft/client/gui/screens/multiplayer/", "net/minecraft/client/gui/screens/social/",
            // 1.16.5 and older names of the same engine parts
            "net/minecraft/client/renderer/chunk/", "net/minecraft/world/chunk/", "net/minecraft/world/server/", "net/minecraft/util/palette/");

    /** Words in a target's simple name that mark the chat and connection machinery wherever it lives (ChatComponent, ChatScreen, ConnectScreen...). */
    static final List<String> ENGINE_NAME_WORDS = List.of("Chat", "GuiMessage", "Telemetry", "Connect", "Disconnected", "ProfileKey");

    /** Of all classes, at least this share are mixins. */
    static final double MIN_MIXIN_SHARE = 0.15;
    /** Of the mixins, at least this share target only engine classes. */
    static final double MIN_ENGINE_SHARE = 0.6;
    /** A jar with this many engine mixins (a renderer replacement with its own pipeline) needs no minimum share of mixins among its classes. */
    static final int MANY_ENGINE_MIXINS = 20;

    /** Why the jar looks like an engine mod, or null. */
    public record Result(int classes, int mixins, int engineMixins, List<String> examples) {
        public String reason() {
            return "looks like an engine/performance mod (no content registered, " + mixins + " of " + classes + " classes are mixins, " + engineMixins
                    + " of them patch the engine, e.g. " + String.join(", ", examples) + "); it is loaded, but it is not on the engine list (engine-mods.tsv)";
        }
    }

    private EngineSignature() {}

    /** The flag's report text for a jar, or null (not flagged, or unreadable). */
    public static String note(Path jar) {
        try {
            Result r = check(jar);
            return r == null ? null : r.reason();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public static Result check(Path jar) throws IOException {
        Map<String, byte[]> entries = new TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String n = e.getName();
                if (n.endsWith(".class") || n.endsWith(".json") || n.startsWith("data/")) {
                    entries.put(n, n.startsWith("data/") && !n.endsWith(".json") ? new byte[0] : zip.getInputStream(e).readAllBytes());
                }
            }
        }
        return check(entries);
    }

    /** Entries of the jar (path to bytes; data files may be empty). */
    public static Result check(Map<String, byte[]> entries) {
        List<String> classes = new ArrayList<>();
        for (String n : entries.keySet()) {
            if (n.endsWith(".class") && !n.startsWith("META-INF/") && !n.endsWith("module-info.class") && !n.endsWith("package-info.class")) classes.add(n);
            if (GAMEPLAY_DATA.matcher(n).find()) return null;
        }
        if (classes.isEmpty()) return null;
        Set<String> mixinClasses = mixinClasses(entries);
        if (mixinClasses.isEmpty()) return null;
        for (String n : classes) {
            String text = new String(entries.get(n), StandardCharsets.ISO_8859_1);
            for (String ref : CONTENT_REFS) if (text.contains(ref)) return null;
        }
        int mixins = 0, engine = 0;
        List<String> examples = new ArrayList<>();
        for (String n : classes) {
            if (!mixinClasses.contains(n)) continue;
            List<String> targets = targets(entries.get(n));
            if (targets.isEmpty()) continue;
            mixins++;
            if (targets.stream().allMatch(EngineSignature::engineClass)) {
                engine++;
                if (examples.size() < 3) examples.add(targets.get(0).substring(targets.get(0).lastIndexOf('/') + 1));
            }
        }
        if (mixins == 0 || (double) engine / mixins < MIN_ENGINE_SHARE) return null;
        double share = (double) mixins / classes.size();
        if (share < MIN_MIXIN_SHARE && engine < MANY_ENGINE_MIXINS) return null;
        // one engine mixin is too thin a sign, even when it is most of a tiny jar: single-hook client conveniences (a frame-timing fix, a GUI
        // tweak) and single-packet gameplay rules look exactly like that
        if (engine < 2) return null;
        return new Result(classes.size(), mixins, engine, examples);
    }

    static boolean engineClass(String internalName) {
        for (String p : ENGINE_PACKAGES) if (internalName.startsWith(p)) return true;
        String simple = internalName.substring(internalName.lastIndexOf('/') + 1);
        if (internalName.startsWith("net/minecraft/") || internalName.startsWith("com/mojang/")) {
            for (String w : ENGINE_NAME_WORDS) if (simple.contains(w)) return true;
        }
        return false;
    }

    private static final Pattern PACKAGE = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern LIST = Pattern.compile("\"(mixins|client|server)\"\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern NAME = Pattern.compile("\"([^\"]+)\"");

    /** The class files the jar's mixin configs (any JSON with a package and mixin lists) name. */
    static Set<String> mixinClasses(Map<String, byte[]> entries) {
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (!e.getKey().endsWith(".json") || e.getKey().startsWith("data/") || e.getKey().startsWith("assets/")) continue;
            String json = new String(e.getValue(), StandardCharsets.UTF_8);
            Matcher p = PACKAGE.matcher(json);
            if (!p.find()) continue;
            String pkg = p.group(1).replace('.', '/');
            Matcher l = LIST.matcher(json);
            while (l.find()) {
                Matcher n = NAME.matcher(l.group(2));
                while (n.find()) out.add(pkg + "/" + n.group(1).replace('.', '/') + ".class");
            }
        }
        return out;
    }

    /** The @Mixin targets of a class (class values and string targets), internal names; empty when it is not a mixin. */
    static List<String> targets(byte[] bytes) {
        ClassNode node = new ClassNode();
        try {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (RuntimeException e) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        List<AnnotationNode> all = new ArrayList<>();
        if (node.invisibleAnnotations != null) all.addAll(node.invisibleAnnotations);
        if (node.visibleAnnotations != null) all.addAll(node.visibleAnnotations);
        for (AnnotationNode a : all) {
            if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                Object v = a.values.get(i + 1);
                if (!(v instanceof List<?> list)) continue;
                for (Object o : list) {
                    if (o instanceof Type t) out.add(t.getInternalName());
                    else if (o instanceof String s) out.add(s.replace('.', '/'));
                }
            }
        }
        return out;
    }

    /** Offline survey: {@code java EngineSignature <jar or folder>...} prints one line per flagged jar. */
    public static void main(String[] args) throws IOException {
        List<Path> jars = new ArrayList<>();
        for (String a : args) {
            Path p = Path.of(a);
            if (Files.isDirectory(p)) {
                try (var s = Files.list(p)) {
                    s.filter(f -> f.toString().endsWith(".jar")).sorted().forEach(jars::add);
                }
            } else jars.add(p);
        }
        for (Path j : jars) {
            Result r;
            try {
                r = check(j);
            } catch (IOException | RuntimeException e) {
                continue;
            }
            if (r != null) System.out.println(j.getFileName() + "\t" + r.mixins() + "/" + r.classes() + "\t" + r.engineMixins() + "\t" + r.reason());
        }
    }
}
