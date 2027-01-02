package org.kylebeep.legacyconnector.loader.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LoaderFlags;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A small Fabric 1.20.1 mod (entrypoint, block, mixin with refmap, accessor, access widener, nested library), made here, through the whole lane. */
class FabricTranslatorTest {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/";

    /** Obfuscated names are made up; the join only has to agree with itself. */
    private static final List<String> TINY = List.of("tiny\t2\t0\tofficial\tintermediary",
            "c\ta\tnet/minecraft/class_2248", "\tm\t(Lb;)La;\tc\tmethod_9564", "\tf\tI\tc\tfield_10640",
            "c\tb\tnet/minecraft/class_4970$class_2251", "\tm\t()Lb;\ta\tmethod_9637",
            "c\td\tnet/minecraft/class_1297", "\tm\t()V\ta\tmethod_5773", "\tf\tI\tb\tfield_6012",
            "c\te\tnet/minecraft/class_1845", "\tm\t(Lf;Lg;Lf;)V\ta\tmethod_8074", "c\tf\tnet/minecraft/class_1842", "c\tg\tnet/minecraft/class_1792");
    private static final List<String> MOJANG = List.of("# made for the test",
            "net.minecraft.world.level.block.Block -> a:", "    12:14:net.minecraft.world.level.block.Block make(net.minecraft.world.level.block.state.BlockBehaviour$Properties) -> c",
            "    int size -> c",
            "net.minecraft.world.level.block.state.BlockBehaviour$Properties -> b:", "    1:1:net.minecraft.world.level.block.state.BlockBehaviour$Properties of():20:20 -> a",
            "net.minecraft.world.entity.Entity -> d:", "    5:6:void tick() -> a", "    int tickCount -> b",
            "net.minecraft.world.item.alchemy.PotionBrewing -> e:", "    7:8:void addMix(net.minecraft.world.item.alchemy.Potion,net.minecraft.world.item.Item,net.minecraft.world.item.alchemy.Potion) -> a",
            "net.minecraft.world.item.alchemy.Potion -> f:", "net.minecraft.world.item.Item -> g:");

    private static FabricNameTable table() throws Exception {
        List<String> report = new ArrayList<>();
        StringBuilder rows = new StringBuilder();
        FabricNameTable.join(TINY, MOJANG, report).forEach((k, v) -> rows.append(k).append('\t').append(v).append('\n'));
        FabricNameTable t = new FabricNameTable();
        t.read(new BufferedReader(new StringReader(rows.toString())));
        return t;
    }

    /** FabricMC's jar without a classifier, which the build reads, holds tiny v1; read as v2 it gave an empty table and the lane had no names. */
    @org.junit.jupiter.api.Test
    void tinyV1GivesTheSameRowsAsV2() {
        List<String> v1 = List.of("v1\tofficial\tintermediary", "CLASS\ta\tnet/minecraft/class_2248", "CLASS\tb\tnet/minecraft/class_4970$class_2251",
                "CLASS\td\tnet/minecraft/class_1297", "FIELD\ta\tI\tc\tfield_10640", "FIELD\td\tI\tb\tfield_6012",
                "METHOD\ta\t(Lb;)La;\tc\tmethod_9564", "METHOD\tb\t()Lb;\ta\tmethod_9637", "METHOD\td\t()V\ta\tmethod_5773",
                "CLASS\te\tnet/minecraft/class_1845", "CLASS\tf\tnet/minecraft/class_1842", "CLASS\tg\tnet/minecraft/class_1792", "METHOD\te\t(Lf;Lg;Lf;)V\ta\tmethod_8074");
        var rows = FabricNameTable.join(v1, MOJANG, new ArrayList<>());
        org.junit.jupiter.api.Assertions.assertEquals(FabricNameTable.join(TINY, MOJANG, new ArrayList<>()), rows);
        org.junit.jupiter.api.Assertions.assertEquals("tickCount", rows.get("m\tfield_6012"));
    }

    @AfterEach
    void off() {
        FabricLane.configure(new Properties());
        System.clearProperty(FabricLane.CONNECTOR_LOCATIONS);
        LoaderFlags.FABRIC1201_MODS.clear();
    }

    private static byte[] main() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "my/mod/Main", null, "java/lang/Object", new String[] {"net/fabricmc/api/ModInitializer"});
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "onInitialize", "()V", null, null);
        m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, "my/mod/MyBlock");
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/class_4970$class_2251", "method_9637", "()Lnet/minecraft/class_4970$class_2251;", false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "my/mod/MyBlock", "<init>", "(Lnet/minecraft/class_4970$class_2251;)V", false);
        m.visitInsn(Opcodes.POP);
        m.visitLdcInsn("net.minecraft.class_1297");
        m.visitInsn(Opcodes.POP);
        m.visitLdcInsn("method_5773");
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static byte[] block() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "my/mod/MyBlock", null, "net/minecraft/class_2248", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Lnet/minecraft/class_4970$class_2251;)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "net/minecraft/class_2248", "<init>", "(Lnet/minecraft/class_4970$class_2251;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static byte[] mixin() {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "my/mod/mixin/EntityMixin", null, "java/lang/Object", null);
        AnnotationNode mixin = new AnnotationNode(MIXIN + "Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/class_1297")))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "onTick", "(L" + "org/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        AnnotationNode at = new AnnotationNode(MIXIN + "injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD", "remap", false));
        AnnotationNode inject = new AnnotationNode(MIXIN + "injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("baseTick")), "at", new ArrayList<>(List.of(at))));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 2);
        n.methods.add(m);
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return w.toByteArray();
    }

    private static byte[] accessor() {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE, "my/mod/mixin/EntityAccessor", null, "java/lang/Object", null);
        AnnotationNode mixin = new AnnotationNode(MIXIN + "Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType("net/minecraft/class_1297")))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getAge", "()I", null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(FabricNames.ACCESSOR)));
        n.methods.add(m);
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return w.toByteArray();
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] jar(String minecraft) throws Exception {
        Map<String, byte[]> nested = new LinkedHashMap<>();
        nested.put("fabric.mod.json", bytes("{\"schemaVersion\":1,\"id\":\"mylib\",\"version\":\"1\"}"));
        nested.put("lib/data.txt", bytes("kept"));
        Map<String, byte[]> e = new LinkedHashMap<>();
        e.put("fabric.mod.json", bytes("{\"schemaVersion\":1,\"id\":\"my-mod\",\"version\":\"1.0\",\"entrypoints\":{\"main\":[\"my.mod.Main\"]},\"mixins\":[\"my.mixins.json\"],"
                + "\"accessWidener\":\"my.accesswidener\",\"jars\":[{\"file\":\"META-INF/jars/mylib.jar\"}],"
                + "\"depends\":{\"minecraft\":\"" + minecraft + "\",\"fabric-rendering-v0\":\"*\",\"fabricloader\":\">=0.14\",\"java\":\">=17\"}}"));
        e.put("my.mixins.json", bytes("{\"package\":\"my.mod.mixin\",\"refmap\":\"my-refmap.json\",\"mixins\":[\"EntityMixin\",\"EntityAccessor\"]}"));
        e.put("my-refmap.json", bytes("{\"mappings\":{\"my/mod/mixin/EntityMixin\":{\"baseTick\":\"Lnet/minecraft/class_1297;method_5773()V\"},"
                + "\"my/mod/mixin/EntityAccessor\":{\"age\":\"field_6012:I\"}}}"));
        e.put("my.accesswidener", bytes("accessWidener v2 intermediary\naccessible field net/minecraft/class_1297 field_6012 I\n"));
        e.put("my/mod/Main.class", main());
        e.put("my/mod/MyBlock.class", block());
        e.put("my/mod/mixin/EntityMixin.class", mixin());
        e.put("my/mod/mixin/EntityAccessor.class", accessor());
        e.put("META-INF/jars/mylib.jar", FabricTranslator.zip(nested));
        return FabricTranslator.zip(e);
    }

    private static ClassNode node(byte[] data) {
        assertNotNull(data);
        ClassNode n = new ClassNode();
        new ClassReader(data).accept(n, 0);
        return n;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static MethodNode method(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    @Test
    void translatesAModForConnector(@TempDir Path temp) throws Exception {
        Path jar = temp.resolve("mymod.jar");
        Files.write(jar, jar("~1.20"));
        FabricTranslator t = new FabricTranslator(ShimIndex.empty(), Files.createDirectory(temp.resolve("work")), table());
        t.add(jar);
        var results = t.translate(temp.resolve("out"));
        assertEquals(1, results.size());
        assertNull(results.get(0).failure);
        Map<String, byte[]> out = FabricTranslator.read(Files.readAllBytes(results.get(0).output));

        ClassNode main = node(out.get("my/mod/Main.class"));
        MethodNode init = method(main, "onInitialize");
        List<String> calls = new ArrayList<>();
        List<Object> texts = new ArrayList<>();
        for (var in : init.instructions) {
            if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name);
            if (in instanceof LdcInsnNode l) texts.add(l.cst);
        }
        assertTrue(calls.contains("net/minecraft/world/level/block/state/BlockBehaviour$Properties.of"), calls.toString());
        assertTrue(texts.contains("net.minecraft.world.entity.Entity"), texts.toString());
        assertTrue(texts.contains("tick"), texts.toString());
        assertEquals("net/minecraft/world/level/block/Block", node(out.get("my/mod/MyBlock.class")).superName);

        // the selector is what the refmap said, in Mojang names, and no string is left for Connector to resolve
        AnnotationNode inject = method(node(out.get("my/mod/mixin/EntityMixin.class")), "onTick").visibleAnnotations.get(0);
        String selector = String.valueOf(((List<?>) value(inject, "method")).get(0));
        assertTrue(selector.contains("tick") && !selector.contains("method_") && !selector.contains("baseTick"), selector);
        Object at = value(inject, "at");
        assertNull(value((AnnotationNode) (at instanceof List<?> l ? l.get(0) : at), "remap"));
        AnnotationNode accessor = method(node(out.get("my/mod/mixin/EntityAccessor.class")), "getAge").visibleAnnotations.get(0);
        assertEquals("tickCount", value(accessor, "value"));
        JsonObject config = JsonParser.parseString(new String(out.get("my.mixins.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(FabricTranslator.REFMAP, config.get("refmap").getAsString());
        assertNotNull(out.get(FabricTranslator.REFMAP));
        assertNull(out.get("my-refmap.json"), "read into the annotations, asked no more");

        String access = new String(out.get("META-INF/accesstransformer.cfg"), StandardCharsets.UTF_8);
        assertTrue(access.contains("public net.minecraft.world.entity.Entity tickCount"), access);
        JsonObject meta = JsonParser.parseString(new String(out.get("fabric.mod.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertFalse(meta.has("accessWidener"));
        assertEquals("1.21.1", meta.getAsJsonObject("depends").get("minecraft").getAsString());
        assertEquals("*", meta.getAsJsonObject("depends").get("fabric-api").getAsString());
        assertFalse(meta.getAsJsonObject("depends").has("fabric-rendering-v0"));
        assertEquals("my.mod.Main", meta.getAsJsonObject("entrypoints").getAsJsonArray("main").get(0).getAsString());
        assertNull(out.get("META-INF/neoforge.mods.toml")); // Connector skips a jar that has one
        JsonObject provenance = JsonParser.parseString(new String(out.get(org.kylebeep.legacyconnector.loader.Provenance.RESOURCE), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("fabric", provenance.get("modLoader").getAsString(), "written for the plain game, not for Forge's");

        Map<String, byte[]> nested = FabricTranslator.read(out.get("META-INF/jars/mylib.jar"));
        assertEquals("kept", new String(nested.get("lib/data.txt"), StandardCharsets.UTF_8));
    }

    /** An invoker of a method 1.21.1 lacks has the helper of the plain call, found by its Mojang name (the refmap's intermediary one lost the brewing recipes). */
    @Test
    void anInvokerOfAGoneMethodCallsTheHelperOfThePlainCall(@TempDir Path temp) throws Exception {
        String desc = "(Lnet/minecraft/class_1842;Lnet/minecraft/class_1792;Lnet/minecraft/class_1842;)V";
        ClassNode invoker = node(accessor());
        invoker.name = "my/mod/mixin/BrewingInvoker";
        invoker.invisibleAnnotations.get(0).values.set(1, new ArrayList<>(List.of(Type.getObjectType("net/minecraft/class_1845"))));
        invoker.methods.clear();
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "invokeAddMix", desc, null, null);
        AnnotationNode a = new AnnotationNode(FabricNames.INVOKER);
        a.values = new ArrayList<>(List.of("value", "addMix"));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 3);
        invoker.methods.add(m);
        ClassNode main = new ClassNode();
        main.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "my/mod/Main", null, "java/lang/Object", null);
        MethodNode brew = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "brew", desc, null, null);
        for (int i = 0; i < 3; i++) brew.visitVarInsn(Opcodes.ALOAD, i);
        brew.visitMethodInsn(Opcodes.INVOKESTATIC, invoker.name, "invokeAddMix", desc, true);
        brew.visitInsn(Opcodes.RETURN);
        brew.visitMaxs(3, 3);
        main.methods.add(brew);
        Map<String, byte[]> e = new LinkedHashMap<>();
        e.put("fabric.mod.json", bytes("{\"schemaVersion\":1,\"id\":\"brews\",\"version\":\"1.0\",\"mixins\":[\"b.mixins.json\"],\"depends\":{\"minecraft\":\"~1.20\"}}"));
        e.put("b.mixins.json", bytes("{\"package\":\"my.mod.mixin\",\"refmap\":\"b-refmap.json\",\"mixins\":[\"BrewingInvoker\",null],\"client\":[null]}"));
        e.put("b-refmap.json", bytes("{\"mappings\":{\"my/mod/mixin/BrewingInvoker\":{\"addMix\":\"method_8074" + desc + "\"}}}"));
        for (ClassNode n : List.of(invoker, main)) {
            ClassWriter w = new ClassWriter(0);
            n.accept(w);
            e.put(n.name + ".class", w.toByteArray());
        }
        Path jar = temp.resolve("brews.jar");
        Files.write(jar, FabricTranslator.zip(e));
        FabricTranslator t = new FabricTranslator(ShimIndex.empty(), Files.createDirectory(temp.resolve("work")), table());
        t.add(jar);
        var result = t.translate(temp.resolve("out")).get(0);
        assertNull(result.failure);
        Map<String, byte[]> out = FabricTranslator.read(Files.readAllBytes(result.output));
        assertFalse(new String(out.get("b.mixins.json"), StandardCharsets.UTF_8).contains("null"), "an empty place in a list is no mixin");
        List<String> calls = new ArrayList<>();
        for (MethodNode x : node(out.get("my/mod/Main.class")).methods) {
            for (var in : x.instructions) if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name);
        }
        assertTrue(calls.contains("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyBrewing.addPotionMix"), calls.toString());
    }

    @Test
    void anInjectionPointClassOfTheModIsTakenOut() {
        ClassNode n = node(mixin());
        AnnotationNode at = (AnnotationNode) ((List<?>) value(n.methods.get(0).visibleAnnotations.get(0), "at")).get(0);
        at.values.set(1, "my.mod.BeforeFoo");
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        List<String> notes = new ArrayList<>();
        ClassNode out = node(ConnectorMixins.fit(w.toByteArray(), java.util.Set.of("my/mod/BeforeFoo"), GameCode.NONE, notes));
        assertTrue(out.methods.get(0).visibleAnnotations == null || out.methods.get(0).visibleAnnotations.isEmpty());
        assertEquals(1, notes.size());
        // the points Mixin knows stay
        assertEquals(1, node(ConnectorMixins.fit(mixin(), java.util.Set.of("my/mod/BeforeFoo"), GameCode.NONE, notes)).methods.get(0).visibleAnnotations.size());
    }

    private static Path gameJar(Path file, String... calls) throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "net/minecraft/world/entity/Entity", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        m.visitCode();
        for (String c : calls) {
            if (c.startsWith("split.")) {
                var other = w.visitMethod(Opcodes.ACC_PUBLIC, "other", "()V", null, null);
                other.visitCode();
                other.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/A", c.substring(6), "()V", false);
                other.visitInsn(Opcodes.RETURN);
                other.visitMaxs(0, 0);
                other.visitEnd();
                continue;
            }
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/A", c, c.startsWith("asks") ? "()Z" : "()V", false);
            if (c.startsWith("asks")) m.visitInsn(Opcodes.POP);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return Files.write(file, FabricTranslator.zip(Map.of("net/minecraft/world/entity/Entity.class", w.toByteArray())));
    }

    @Test
    void aDevelopmentLaunchNamesTheGamesClassesItself(@TempDir Path dir) throws Exception {
        Path clean = gameJar(Files.createDirectories(dir.resolve("a b")).resolve("clean.jar"), "both"), host = gameJar(dir.resolve("a b/host.jar"), "both");
        java.net.URL at = java.net.URI.create("jar:" + host.toUri() + "!/net/minecraft/world/entity/Entity.class").toURL();
        try (GameCode game = GameCode.development(clean.toString(), at)) {
            assertTrue(game.known());
            assertEquals("clean.jar|host.jar", game.id());
        }
        assertEquals(GameCode.NONE, GameCode.development(null, at));
        assertEquals(GameCode.NONE, GameCode.development(dir.resolve("none.jar").toString(), at));
        assertEquals(GameCode.NONE, GameCode.development(clean.toString(), null));
    }

    /** The handler of {@link #mixin} with an {@code INVOKE} point in {@code method}; whether its injection is kept. */
    private static boolean kept(GameCode game, String method, String target, int ordinal) {
        ClassNode n = node(mixin());
        AnnotationNode inject = n.methods.get(0).visibleAnnotations.get(0);
        inject.values.set(1, new ArrayList<>(List.of(method)));
        ((AnnotationNode) n.invisibleAnnotations.get(0)).values.set(1, new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/entity/Entity"))));
        AnnotationNode at = (AnnotationNode) ((List<?>) value(inject, "at")).get(0);
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", target, "ordinal", ordinal));
        MethodNode other = new MethodNode(Opcodes.ACC_PRIVATE, "onTick", "()V", null, null);
        other.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(MIXIN + "injection/Surrogate;")));
        other.visitInsn(Opcodes.RETURN);
        other.visitMaxs(0, 1);
        n.methods.add(other);
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        List<String> notes = new ArrayList<>();
        ClassNode out = node(ConnectorMixins.fit(w.toByteArray(), java.util.Set.of(), game, notes));
        boolean kept = out.methods.get(0).visibleAnnotations != null && !out.methods.get(0).visibleAnnotations.isEmpty();
        boolean optional = kept && Integer.valueOf(0).equals(value(out.methods.get(0).visibleAnnotations.get(0), "require"));
        assertEquals(kept && !target.contains(";moved(") && !method.startsWith("gone(") ? 0 : 1, notes.size());
        assertEquals(kept && (!target.contains(";gone(") || method.startsWith("gone(") && game.known()), optional, "Connector's doubts about a place that exists, or that it has to find, do not stop the start");
        assertEquals(kept ? 2 : 1, out.methods.size(), "the surrogate goes with its handler");
        return kept;
    }

    @Test
    void anInjectorThatCapturesVariablesStaysRequired(@TempDir Path temp) throws Exception {
        try (GameCode game = new GameCode(gameJar(temp.resolve("clean.jar"), "both", "moved", "changed"), gameJar(temp.resolve("patched.jar"), "both", "split.moved"))) {
            for (boolean captures : new boolean[] {false, true}) {
                ClassNode n = node(mixin());
                ((AnnotationNode) n.invisibleAnnotations.get(0)).values.set(1, new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/entity/Entity"))));
                AnnotationNode inject = n.methods.get(0).visibleAnnotations.get(0);
                inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("tick()V")),
                        "at", new ArrayList<>(List.of(at("value", "INVOKE", "target", "Lnet/minecraft/A;both()V")))));
                if (captures) inject.values.addAll(List.of("locals", new String[] {MIXIN + "injection/callback/LocalCapture;", "CAPTURE_FAILHARD"}));
                ClassWriter w = new ClassWriter(0);
                n.accept(w);
                AnnotationNode out = node(ConnectorMixins.fit(w.toByteArray(), java.util.Set.of(), game, new ArrayList<>())).methods.get(0).visibleAnnotations.get(0);
                assertEquals(captures ? null : 0, value(out, "require"));
                for (String place : new String[] {"moved", "changed"}) {
                    ((AnnotationNode) ((List<?>) value(inject, "at")).get(0)).values.set(3, "Lnet/minecraft/A;" + place + "()V");
                    w = new ClassWriter(0);
                    n.accept(w);
                    MethodNode moved = node(ConnectorMixins.fit(w.toByteArray(), java.util.Set.of(), game, new ArrayList<>())).methods.get(0);
                    assertEquals(captures && place.equals("moved"), moved.visibleAnnotations == null || moved.visibleAnnotations.isEmpty(),
                            "the variables of another method are not the ones it wants");
                }
            }
        }
    }

    @Test
    void anArgumentOfAQuestionNeoForgeAsksAnotherWayIsTakenOut(@TempDir Path temp) throws Exception {
        try (GameCode game = new GameCode(gameJar(temp.resolve("clean.jar"), "asks", "asksBoth", "moved"), gameJar(temp.resolve("patched.jar"), "asksBoth"))) {
            for (String[] c : new String[][] {{"ModifyArg", "asks()Z", "false"}, {"ModifyArg", "asksBoth()Z", "true"}, {"ModifyArg", "moved()V", "true"}, {"Redirect", "asks()Z", "true"}}) {
                ClassNode n = node(mixin());
                ((AnnotationNode) n.invisibleAnnotations.get(0)).values.set(1, new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/entity/Entity"))));
                AnnotationNode a = new AnnotationNode(MIXIN + "injection/" + c[0] + ";");
                a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("tick()V")), "at", at("value", "INVOKE", "target", "Lnet/minecraft/A;" + c[1])));
                n.methods.get(0).visibleAnnotations = new ArrayList<>(List.of(a));
                ClassWriter w = new ClassWriter(0);
                n.accept(w);
                MethodNode out = node(ConnectorMixins.fit(w.toByteArray(), java.util.Set.of(), game, new ArrayList<>())).methods.get(0);
                assertEquals(Boolean.valueOf(c[2]), out.visibleAnnotations != null && !out.visibleAnnotations.isEmpty(), String.join(" ", c));
            }
        }
    }

    @Test
    void anInjectionWithoutAPlaceIn1211IsTakenOut(@TempDir Path temp) throws Exception {
        try (GameCode game = new GameCode(gameJar(temp.resolve("clean.jar"), "both", "moved"), gameJar(temp.resolve("patched.jar"), "both", "added"))) {
            String tick = "Lnet/minecraft/world/entity/Entity;tick()V";
            assertTrue(kept(game, tick, "Lnet/minecraft/A;both()V", 0));
            assertTrue(kept(game, "tick", "Lnet/minecraft/A;both()V", 0));
            assertTrue(kept(game, tick, "Lnet/minecraft/A;moved()V", 0), "Connector's adapter finds what NeoForge moved");
            assertTrue(kept(game, tick, "Lnet/minecraft/A;added()V", 0));
            assertFalse(kept(game, tick, "Lnet/minecraft/A;gone()V", 0));
            assertFalse(kept(game, tick, "Lnet/minecraft/A;both()V", 1), "the second call of one");
            assertTrue(kept(game, "gone()V", "Lnet/minecraft/A;gone()V", 0), "no such method: nothing to take out, and not required");
            assertTrue(kept(GameCode.NONE, tick, "Lnet/minecraft/A;gone()V", 0));
        }
    }

    /** The handler {@code h} of a redirect in {@code Entity.tick()}, as {@link ConnectorMixins} leaves it. */
    private static MethodNode redirect(GameCode game, AnnotationNode at, MethodNode h) {
        ClassNode n = node(mixin());
        ((AnnotationNode) n.invisibleAnnotations.get(0)).values.set(1, new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/entity/Entity"))));
        AnnotationNode redirect = new AnnotationNode(MIXIN + "injection/Redirect;");
        redirect.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("tick()V")), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(redirect));
        n.methods.clear();
        n.methods.add(h);
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return node(ConnectorMixins.fit(w.toByteArray(), java.util.Set.of(), game, new ArrayList<>())).methods.get(0);
    }

    private static AnnotationNode at(Object... values) {
        AnnotationNode at = new AnnotationNode(MIXIN + "injection/At;");
        at.values = new ArrayList<>(List.of(values));
        return at;
    }

    private static MethodNode handler(String desc, int locals, int... reads) {
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "handler", desc, null, null);
        for (int slot : reads) {
            h.visitVarInsn(Opcodes.ALOAD, slot);
            h.visitInsn(Opcodes.POP);
        }
        h.visitInsn(Opcodes.RETURN);
        h.visitMaxs(1, locals);
        return h;
    }

    @Test
    void aMovedRedirectLosesTheParametersItNeverReads(@TempDir Path temp) throws Exception {
        try (GameCode game = new GameCode(gameJar(temp.resolve("clean.jar"), "both", "moved"), gameJar(temp.resolve("patched.jar"), "both"))) {
            String s = "Ljava/lang/String;", desc = "(" + s + "J" + s + "D" + s + ")V";
            // slots: this 0, String 1, long 2, String 4, double 5, String 7; a variable of the body at 8
            MethodNode h = handler(desc, 9, 4);
            h.instructions.insert(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ASTORE, 8));
            h.instructions.insert(new org.objectweb.asm.tree.InsnNode(Opcodes.ACONST_NULL));
            MethodNode out = redirect(game, at("value", "INVOKE", "target", "Lnet/minecraft/A;moved()V"), h);
            assertEquals("(" + s + "J" + s + ")V", out.desc);
            assertEquals(6, out.maxLocals);
            List<Integer> vars = new ArrayList<>();
            for (var in : out.instructions) if (in instanceof org.objectweb.asm.tree.VarInsnNode v) vars.add(v.var);
            assertEquals(List.of(5, 4), vars, "the body's own variable moves down");
            assertEquals(List.of(0, 1, 2, 4), out.localVariables.stream().map(v -> v.index).sorted().toList());
            // the last one is read, or the place is where it was: nothing to fit
            assertEquals(desc, redirect(game, at("value", "INVOKE", "target", "Lnet/minecraft/A;moved()V"), handler(desc, 8, 7)).desc);
            assertEquals(desc, redirect(game, at("value", "INVOKE", "target", "Lnet/minecraft/A;both()V"), handler(desc, 8)).desc);
        }
    }

    @Test
    void everyParameterOfAHandlerHasALocalVariableEntry() {
        MethodNode h = handler("(Ljava/lang/String;JLjava/lang/String;)V", 5);
        var start = new org.objectweb.asm.tree.LabelNode();
        var end = new org.objectweb.asm.tree.LabelNode();
        h.instructions.insert(start);
        h.instructions.add(end);
        h.localVariables = new ArrayList<>(List.of(new org.objectweb.asm.tree.LocalVariableNode("name", "Ljava/lang/String;", null, start, end, 1)));
        MethodNode out = redirect(GameCode.NONE, at("value", "HEAD"), h);
        assertEquals(List.of("0 this", "1 name", "2 lc$arg1", "4 lc$arg2"), out.localVariables.stream().map(v -> v.index + " " + v.name).sorted().toList());
        assertEquals(3, out.parameters.size());
    }

    @Test
    void constantsAndConstructionsArePlacesToo(@TempDir Path temp) throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "net/minecraft/world/entity/Entity", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        m.visitCode();
        m.visitInsn(Opcodes.FCONST_1);
        m.visitInsn(Opcodes.POP);
        m.visitLdcInsn(5F);
        m.visitInsn(Opcodes.POP);
        m.visitTypeInsn(Opcodes.NEW, "net/minecraft/B");
        m.visitLdcInsn("x");
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "net/minecraft/B", "<init>", "(Ljava/lang/String;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        Path jar = temp.resolve("game.jar");
        java.nio.file.Files.write(jar, FabricTranslator.zip(Map.of("net/minecraft/world/entity/Entity.class", w.toByteArray())));
        try (GameCode game = new GameCode(jar, jar)) {
            for (var e : Map.of("floatValue=1.0F", true, "floatValue=5.0F", true, "floatValue=3.0F", false, "intValue=0", true, "nullValue=true", true).entrySet()) {
                MethodNode out = redirect(game, at("value", "CONSTANT", "args", new ArrayList<>(List.of(e.getKey()))), handler("()V", 1));
                assertEquals(e.getValue(), out.visibleAnnotations != null && !out.visibleAnnotations.isEmpty(), e.getKey());
            }
            for (var e : Map.of("(Ljava/lang/String;)Lnet/minecraft/B;", true, "()Lnet/minecraft/B;", false, "net/minecraft/B", true, "net/minecraft/C", false).entrySet()) {
                MethodNode out = redirect(game, at("value", "NEW", "target", e.getKey()), handler("()V", 1));
                assertEquals(e.getValue(), out.visibleAnnotations != null && !out.visibleAnnotations.isEmpty(), e.getKey());
            }
        }
    }

    @Test
    void whatEndsConnectorsAdapterInAnErrorIsTakenOff(@TempDir Path temp) throws Exception {
        String entity = "net/minecraft/world/entity/Entity";
        List<Path> jars = new ArrayList<>();
        for (boolean patched : new boolean[] {false, true}) { // Mojang's code asks for an ArrayList and calls old(int), NeoForge's does neither
            ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, entity, null, "java/lang/Object", null);
            var m = w.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
            m.visitCode();
            var start = new org.objectweb.asm.Label();
            var end = new org.objectweb.asm.Label();
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitVarInsn(Opcodes.ASTORE, 1);
            m.visitLabel(start);
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitTypeInsn(Opcodes.INSTANCEOF, patched ? "java/util/LinkedList" : "java/util/ArrayList");
            m.visitMethodInsn(Opcodes.INVOKESTATIC, entity, patched ? "now" : "old", "(I)V", false);
            m.visitInsn(Opcodes.RETURN);
            m.visitLabel(end);
            m.visitLocalVariable("one", "Ljava/util/Optional;", null, start, end, 1);
            m.visitMaxs(0, 0);
            m.visitEnd();
            w.visitEnd();
            Path jar = temp.resolve(patched + ".jar");
            Files.write(jar, FabricTranslator.zip(Map.of(entity + ".class", w.toByteArray())));
            jars.add(jar);
        }
        String wrap = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", variable = MIXIN + "injection/ModifyVariable;";
        try (GameCode game = new GameCode(jars.get(0), jars.get(1))) {
            for (String kind : List.of("list", "optional", "constant", "constant here", "marked", "unmarked", "dotted", "dotted here")) {
                AnnotationNode a = new AnnotationNode(kind.equals("list") || kind.equals("optional") ? variable : wrap);
                a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("tick()V"))));
                String type = kind.equals("list") ? "Ljava/util/List;" : "Ljava/util/Optional;";
                if (a.desc.equals(variable)) a.values.addAll(List.of("at", at("value", "STORE"), "ordinal", 0));
                else if (kind.startsWith("constant")) {
                    AnnotationNode c = new AnnotationNode(MIXIN + "injection/Constant;");
                    c.values = new ArrayList<>(List.of("classValue", Type.getObjectType(kind.equals("constant") ? "java/util/ArrayList" : "java/util/LinkedList")));
                    a.values.addAll(List.of("constant", new ArrayList<>(List.of(c))));
                } else a.values.addAll(List.of("at", new ArrayList<>(List.of(at("value", "INVOKE", "target",
                        kind.startsWith("dotted") ? entity + (kind.equals("dotted") ? ".never(I)V" : ".now(I)V") : "L" + entity + ";old(I)V")))));
                MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "handler", "(" + type + ")" + type, null, null);
                h.visitVarInsn(Opcodes.ALOAD, 1);
                h.visitInsn(Opcodes.ARETURN);
                h.visitMaxs(1, 2);
                h.visibleAnnotations = new ArrayList<>(List.of(a));
                if (kind.equals("marked")) h.visitParameterAnnotation(0, "Lcom/llamalad7/mixinextras/sugar/Local;", false).visitEnd();
                ClassNode n = node(mixin());
                ((AnnotationNode) n.invisibleAnnotations.get(0)).values.set(1, new ArrayList<>(List.of(Type.getObjectType(entity))));
                n.methods.clear();
                n.methods.add(h);
                ClassWriter out = new ClassWriter(0);
                n.accept(out);
                List<String> notes = new ArrayList<>();
                MethodNode now = node(ConnectorMixins.fit(out.toByteArray(), java.util.Set.of(), game, notes)).methods.get(0);
                boolean stays = now.visibleAnnotations != null && !now.visibleAnnotations.isEmpty();
                assertEquals(List.of("optional", "constant here", "unmarked", "dotted here").contains(kind), stays, kind + " " + notes);
            }
        }
    }

    @Test
    void aVariableOfAKindTheMethodDoesNotHaveIsNoPlace(@TempDir Path temp) throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "net/minecraft/world/entity/Entity", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        m.visitCode();
        m.visitInsn(Opcodes.FCONST_1);
        m.visitVarInsn(Opcodes.FSTORE, 1);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        Path jar = temp.resolve("game.jar");
        Files.write(jar, FabricTranslator.zip(Map.of("net/minecraft/world/entity/Entity.class", w.toByteArray())));
        try (GameCode game = new GameCode(jar, jar)) {
            for (String kind : List.of("F STORE true", "D STORE false", "F LOAD false")) {
                String[] k = kind.split(" ");
                ClassNode n = node(mixin());
                ((AnnotationNode) n.invisibleAnnotations.get(0)).values.set(1, new ArrayList<>(List.of(Type.getObjectType("net/minecraft/world/entity/Entity"))));
                AnnotationNode change = new AnnotationNode(MIXIN + "injection/ModifyVariable;");
                change.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("tick()V")), "at", at("value", k[1])));
                MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "handler", "(" + k[0] + ")" + k[0], null, null);
                h.visitVarInsn(k[0].equals("F") ? Opcodes.FLOAD : Opcodes.DLOAD, 1);
                h.visitInsn(k[0].equals("F") ? Opcodes.FRETURN : Opcodes.DRETURN);
                h.visitMaxs(2, 3);
                h.visibleAnnotations = new ArrayList<>(List.of(change));
                n.methods.clear();
                n.methods.add(h);
                ClassWriter out = new ClassWriter(0);
                n.accept(out);
                MethodNode fitted = node(ConnectorMixins.fit(out.toByteArray(), java.util.Set.of(), game, new ArrayList<>())).methods.get(0);
                assertEquals(Boolean.parseBoolean(k[2]), fitted.visibleAnnotations != null && !fitted.visibleAnnotations.isEmpty(), kind);
            }
        }
    }

    private static byte[] nesting(String id, String path, byte[] inner) throws Exception {
        return FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"" + id + "\",\"version\":\"1\",\"jars\":[{\"file\":"
                + new JsonPrimitive(path) + "}]}"), path, inner));
    }

    @Test
    void membersOfTheOtherSideAreTakenOut() {
        ClassNode n = node(mixin());
        String environment = "Lnet/fabricmc/api/Environment;", type = "Lnet/fabricmc/api/EnvType;";
        int before = n.methods.size();
        MethodNode client = new MethodNode(Opcodes.ACC_PRIVATE, "offset", "()D", null, null), server = new MethodNode(Opcodes.ACC_PRIVATE, "console", "()V", null, null);
        client.visitAnnotation(environment, false).visitEnum("value", type, "CLIENT");
        client.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/client/Minecraft", "getInstance", "()Lnet/minecraft/client/Minecraft;", false);
        client.visitInsn(Opcodes.POP);
        client.visitInsn(Opcodes.DCONST_0);
        client.visitInsn(Opcodes.DRETURN);
        client.visitMaxs(2, 1);
        server.visitAnnotation(environment, false).visitEnum("value", type, "SERVER");
        server.visitInsn(Opcodes.RETURN);
        server.visitMaxs(0, 1);
        n.methods.addAll(List.of(client, server));
        // a constant only a client uses, set in the initializer both sides run, and one nothing uses
        for (String name : List.of("FORMAT", "UNUSED")) {
            var f = new org.objectweb.asm.tree.FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, "Ljava/lang/String;", null, null);
            f.visitAnnotation(environment, false).visitEnum("value", type, "CLIENT");
            n.fields.add(f);
        }
        MethodNode initializer = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        initializer.visitLdcInsn("0");
        initializer.visitFieldInsn(Opcodes.PUTSTATIC, n.name, "FORMAT", "Ljava/lang/String;");
        initializer.visitInsn(Opcodes.RETURN);
        initializer.visitMaxs(1, 0);
        n.methods.add(initializer);
        before++;
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        byte[] data = w.toByteArray();
        for (String side : List.of("SERVER", "CLIENT")) {
            ClassNode out = node(FabricTranslator.withoutOtherSide(data, side));
            assertEquals(before + 1, out.methods.size());
            assertEquals(side.equals("SERVER"), out.methods.stream().anyMatch(m -> m.name.equals("console")));
            assertEquals(side.equals("CLIENT"), out.fields.stream().anyMatch(f -> f.name.equals("UNUSED")));
            var format = out.fields.stream().filter(f -> f.name.equals("FORMAT")).findFirst().orElseThrow();
            assertEquals(side.equals("SERVER"), format.invisibleAnnotations == null || format.invisibleAnnotations.isEmpty(), "Connector would take it out");
        }
        assertEquals(before + 2, node(FabricTranslator.withoutOtherSide(data, null)).methods.size());
    }

    @Test
    void callsToFabricApisAccessorsGetTheirNamesOf1211() throws Exception {
        FabricNames names = new FabricNames(table());
        String owner = "net/fabricmc/fabric/mixin/object/builder/";
        assertEquals("getProperties", names.mapMethodName(owner + "AbstractBlockAccessor", "getSettings", "()Lnet/minecraft/class_4970$class_2251;"));
        assertEquals("getDestroyTime", names.mapMethodName(owner + "AbstractBlockSettingsAccessor", "getHardness", "()F"));
        assertEquals("getHardness", names.mapMethodName("my/Mod", "getHardness", "()F"));
    }

    /** A mod's eye height for the client alone: nothing the translation adds beside it may call it on a server, where it is taken out. */
    @Test
    void aClientOnlyOverrideIsGoneBeforeTheTranslationReadsIt(@TempDir Path temp) throws Exception {
        String desc = "(Lnet/minecraft/world/entity/Pose;)F";
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "my/mod/Mob", null, "net/minecraft/world/entity/LivingEntity", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "getEyeHeight", desc, null, null);
        var mark = m.visitAnnotation("Lnet/fabricmc/api/Environment;", false);
        mark.visitEnum("value", "Lnet/fabricmc/api/EnvType;", "CLIENT");
        mark.visitEnd();
        m.visitCode();
        m.visitInsn(Opcodes.FCONST_1);
        m.visitInsn(Opcodes.FRETURN);
        m.visitMaxs(1, 2);
        w.visitEnd();
        Path jar = Files.write(temp.resolve("mob.jar"), FabricTranslator.zip(Map.of("fabric.mod.json",
                bytes("{\"schemaVersion\":1,\"id\":\"mymob\",\"version\":\"1\",\"depends\":{\"minecraft\":\"~1.20\"}}"), "my/mod/Mob.class", w.toByteArray())));
        FabricTranslator t = new FabricTranslator(ShimIndex.empty(), Files.createDirectory(temp.resolve("work")), table()).side("SERVER");
        t.add(jar);
        var r = t.translate(temp.resolve("out")).get(0);
        assertNull(r.failure);
        ClassNode out = node(FabricTranslator.read(Files.readAllBytes(r.output)).get("my/mod/Mob.class"));
        for (MethodNode method : out.methods) {
            assertFalse(method.name.contains("PoseEyeHeight"), method.name);
            for (var in : method.instructions) if (in instanceof MethodInsnNode c) assertFalse(c.name.contains("PoseEyeHeight"), method.name + " calls " + c.name);
        }
    }

    @Test
    void namesOfNestedJarsDoNotLeadOutOfTheFolder(@TempDir Path temp) throws Exception {
        byte[] lib = FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"lib\",\"version\":\"1\"}"), "x.txt", bytes("x")));
        for (String path : List.of("..\\..\\evil.jar", "META-INF/jars/..\\..\\..\\evil.jar", "../../evil.jar", "C:evil.jar", "C:\\evil.jar", "META-INF/jars/", "jars/con.jar",
                "jars/x.jar:s")) {
            Path base = Files.createTempDirectory(temp, "t");
            Path work = Files.createDirectories(base.resolve("a/b/work"));
            Path jar = Files.write(base.resolve("mod.jar"), nesting("mod", path, lib));
            FabricTranslator t = new FabricTranslator(ShimIndex.empty(), work, table());
            t.add(jar);
            var r = t.translate(base.resolve("a/b/out")).get(0);
            assertNull(r.failure, path);
            Map<String, byte[]> out = FabricTranslator.read(Files.readAllBytes(r.output));
            assertFalse(new String(out.get("fabric.mod.json"), StandardCharsets.UTF_8).contains("evil"), path);
            try (var files = Files.walk(base)) {
                assertEquals(List.of(), files.filter(f -> f.getFileName().toString().contains("evil")).toList(), path);
            }
        }
        assertFalse(Files.exists(Path.of("evil.jar")));
        // the modules of Fabric API
        Path api = Files.write(temp.resolve("api.jar"), FabricTranslator.zip(Map.of("META-INF/jars/..\\..\\evil.jar", lib, "META-INF/jars/ok.jar", lib)));
        Path dir = Files.createDirectories(temp.resolve("x/y/api"));
        assertEquals(List.of(dir.resolve("ok.jar")), FabricLane.modules(api, dir));
        assertFalse(Files.exists(temp.resolve("x/evil.jar")));
    }

    @Test
    void depthAndUnpackedSizeAreBounded(@TempDir Path temp) throws Exception {
        byte[] jar = FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"deepest\",\"version\":\"1\"}")));
        for (int i = 0; i < 6; i++) jar = nesting("m" + i, "jars/n" + i + ".jar", jar);
        Path deep = Files.write(temp.resolve("deep.jar"), jar);
        FabricTranslator t = new FabricTranslator(ShimIndex.empty(), Files.createDirectory(temp.resolve("work")), table());
        t.add(deep);
        var r = t.translate(temp.resolve("out")).get(0);
        assertNull(r.failure);
        assertEquals(1, r.report.size(), r.report.toString());
        assertTrue(r.report.get(0).contains("n2.jar") && r.report.get(0).contains("too deep"), r.report.get(0));

        // 4 MB of zeros in a few KB, nested: the bytes that come out count, over all levels
        Path bomb = Files.write(temp.resolve("bomb.jar"), nesting("bomb", "jars/b.jar", FabricTranslator.zip(Map.of("a", new byte[2 << 20], "b", new byte[2 << 20]))));
        assertThrows(java.io.IOException.class, () -> t.add(bomb, FabricSource.MC_1_20_1, new org.kylebeep.legacyconnector.loader.ArchiveBudget(1 << 20, 64 << 20)));
        assertThrows(java.io.IOException.class, () -> t.add(bomb, FabricSource.MC_1_20_1, new org.kylebeep.legacyconnector.loader.ArchiveBudget(3 << 20, 3 << 20)));
        assertEquals(1, t.translate(temp.resolve("out2")).size(), "a refused jar leaves nothing in the set");
    }

    @Test
    void commonTagsGetTheir1211Names() {
        assertEquals("c:ingots/iron", FabricTags.map("item", "c:iron_ingots"));
        assertEquals("c:raw_materials/tin", FabricTags.map("block", "c:raw_tin_ores"));
        assertEquals("c:storage_blocks/raw_tin", FabricTags.map("item", "c:raw_tin_blocks"));
        assertEquals("c:glass_blocks", FabricTags.map("item", "c:glass_blocks"));
        assertEquals("c:dyes/light_blue", FabricTags.map("item", "c:light_blue_dyes"));
        assertEquals("c:wooden_pressure_plates", FabricTags.map("item", "c:wooden_pressure_plates"));
        assertEquals("c:ingots/iron", FabricTags.map("item", "c:ingots/iron"));
        assertEquals("c:strings", FabricTags.map("item", "c:string"), "by the Forge lane's names");
        assertEquals("c:is_desert", FabricTags.map("worldgen/biome", "c:desert"));
        assertEquals("c:boats", FabricTags.map("entity_type", "c:boats"));
        assertEquals("my:iron_ingots", FabricTags.map("item", "my:iron_ingots"));

        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("data/c/tags/items/iron_ingots.json", bytes("{\"values\":[\"my:iron\"]}"));
        in.put("data/c/tags/items/ingots/iron.json", bytes("{\"values\":[\"my:iron2\"]}"));
        in.put("data/c/tags/worldgen/biome/badlands.json", bytes("{\"values\":[{\"id\":\"#c:mesa\",\"required\":false},\"my:red\"]}"));
        in.put("data/my/recipes/a.json", bytes("{\"ingredient\":[{\"tag\":\"c:axes\"},{\"tag\":\"c:copper_ingots\"}],\"note\":\"c:copper_ingots\"}"));
        in.put("data/my/worldgen/x.json", bytes("{\"biomes\":\"#c:in_nether\"}"));
        in.put("assets/my/a.json", bytes("{\"tag\":\"c:axes\"}"));
        Map<String, String> out = new LinkedHashMap<>();
        FabricTags.data(in).forEach((k, v) -> out.put(k, new String(v, StandardCharsets.UTF_8)));
        String iron = out.get("data/c/tags/items/ingots/iron.json");
        assertTrue(iron.contains("my:iron\"") && iron.contains("my:iron2"), iron);
        assertFalse(out.containsKey("data/c/tags/items/iron_ingots.json"));
        assertEquals("{\"values\":[\"my:red\"]}", out.get("data/c/tags/worldgen/biome/is_badlands.json"));
        assertEquals("{\"ingredient\":[{\"tag\":\"c:axes\"},{\"tag\":\"c:ingots/copper\"}],\"note\":\"c:copper_ingots\"}", out.get("data/my/recipes/a.json"));
        assertTrue(out.get("data/c/tags/items/axes.json").contains("minecraft:iron_axe"), "a tag without a counterpart comes with its items");
        assertEquals("{\"biomes\":\"#c:is_nether\"}", out.get("data/my/worldgen/x.json"));
        assertEquals("{\"tag\":\"c:axes\"}", out.get("assets/my/a.json"));
    }

    @Test
    void anOldModMenuEntryPointIsTheNewOne() throws Exception {
        FabricNames names = new FabricNames(table());
        assertEquals("com/terraformersmc/modmenu/api/ModMenuApi", names.map("io/github/prospector/modmenu/api/ModMenuApi"));
        assertEquals("com/terraformersmc/modmenu/api/ConfigScreenFactory", names.map("io/github/prospector/modmenu/api/ConfigScreenFactory"));
    }

    @Test
    void fabricsToolTagsAreVanillas() {
        assertEquals("minecraft:pickaxes", FabricTags.map("item", "fabric:pickaxes"));
        assertEquals("c:tools/shear", FabricTags.map("item", "fabric:shears"));
        assertEquals("fabric:boots", FabricTags.map("item", "fabric:boots"));
        assertEquals("fabric:pickaxes", FabricTags.map("fluid", "fabric:pickaxes"));

        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("data/fabric/tags/items/pickaxes.json", bytes("{\"values\":[\"my:pick\"]}"));
        in.put("data/minecraft/tags/items/pickaxes.json", bytes("{\"values\":[\"#fabric:pickaxes\",\"my:pick2\"]}"));
        in.put("data/fabric/tags/items/shears.json", bytes("{\"values\":[\"my:shears\"]}"));
        in.put("data/fabric/tags/items/boots.json", bytes("{\"values\":[\"my:boots\"]}"));
        in.put("data/my/recipes/a.json", bytes("{\"tool\":{\"tag\":\"fabric:axes\"}}"));
        Map<String, String> out = new LinkedHashMap<>();
        FabricTags.data(in).forEach((k, v) -> out.put(k, new String(v, StandardCharsets.UTF_8)));
        String picks = out.get("data/minecraft/tags/items/pickaxes.json");
        assertTrue(picks.contains("my:pick\"") && picks.contains("my:pick2") && !picks.contains("#"), picks);
        assertTrue(out.containsKey("data/c/tags/items/tools/shear.json") && out.containsKey("data/fabric/tags/items/boots.json"));
        assertFalse(out.containsKey("data/fabric/tags/items/pickaxes.json"));
        assertEquals("{\"tool\":{\"tag\":\"minecraft:axes\"}}", out.get("data/my/recipes/a.json"));
    }

    /** A class of {@code id}'s own package, calling into {@code other}. */
    /** A set that brings Create itself links against that Create; only a set without it gets the names of the Create installed for 1.21.1. */
    @Test
    void theRowsOfALibraryTheSetBringsItselfStayOff(@TempDir Path temp) throws Exception {
        String serializer = "com/simibubi/create/content/processing/recipe/ProcessingRecipeSerializer";
        for (boolean own : new boolean[] {true, false}) {
            String id = own ? "create" : "addon", name = (own ? "com/simibubi/create/content" : "addon/code/here") + "/Machine";
            ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
            var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "use", "(L" + serializer + ";Lnet/minecraft/class_2248;)V", null, null); // a class without Minecraft code stays as it is
            m.visitCode();
            m.visitInsn(Opcodes.RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
            w.visitEnd();
            Path jar = temp.resolve(id + ".jar");
            Files.write(jar, FabricTranslator.zip(Map.of(name + ".class", w.toByteArray(), "fabric.mod.json",
                    bytes("{\"id\":\"" + id + "\",\"version\":\"1\",\"depends\":{\"minecraft\":\"1.20.1\"}}"))));
            FabricTranslator t = new FabricTranslator(ShimIndex.empty(), Files.createDirectory(temp.resolve("work-" + id)), table());
            t.add(jar);
            var result = t.translate(temp.resolve("out-" + id)).get(0);
            assertNull(result.failure);
            ClassNode machine = node(FabricTranslator.read(Files.readAllBytes(result.output)).get(name + ".class"));
            String desc = method(machine, "use").desc;
            assertEquals(own, desc.startsWith("(L" + serializer + ";"), desc);
        }
    }

    /** Forge Config API Port ships Forge's config classes under their names, nested in the mods built on it. */
    @Test
    void forgeNamedClassesTheSetShipsKeepTheirNames(@TempDir Path temp) throws Exception {
        String config = "net/minecraftforge/fml/config/ModConfig", type = config + "$Type";
        String desc = "(L" + type + ";Lnet/minecraft/class_2248;)V";
        for (boolean shipped : new boolean[] {true, false}) {
            ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "mod/Main", null, "java/lang/Object", null);
            var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "use", desc, null, null);
            m.visitCode();
            m.visitInsn(Opcodes.RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
            w.visitEnd();
            Map<String, byte[]> entries = new java.util.LinkedHashMap<>();
            entries.put("mod/Main.class", w.toByteArray());
            String nested = "";
            if (shipped) {
                Map<String, byte[]> library = new java.util.LinkedHashMap<>();
                for (String name : List.of(config, type)) {
                    ClassWriter c = new ClassWriter(0);
                    c.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
                    c.visitEnd();
                    library.put(name + ".class", c.toByteArray());
                }
                library.put("fabric.mod.json", bytes("{\"id\":\"forgeconfigapiport\",\"version\":\"1\"}"));
                entries.put("META-INF/jars/port.jar", FabricTranslator.zip(library));
                nested = ",\"jars\":[{\"file\":\"META-INF/jars/port.jar\"}]";
            }
            entries.put("fabric.mod.json", bytes("{\"id\":\"mod\",\"version\":\"1\",\"depends\":{\"minecraft\":\"1.19.2\"}" + nested + "}"));
            Path jar = temp.resolve(shipped + ".jar");
            Files.write(jar, FabricTranslator.zip(entries));
            assertEquals(shipped ? java.util.Set.of(config, type) : java.util.Set.of(), FabricTranslator.setWide(jar));
            FabricTranslator translator = new FabricTranslator(ShimIndex.empty(), Files.createDirectory(temp.resolve("work-" + shipped)), table());
            translator.add(jar);
            var result = translator.translate(temp.resolve("out-" + shipped)).get(0);
            assertNull(result.failure);
            var out = FabricTranslator.read(Files.readAllBytes(result.output));
            String now = method(node(out.get("mod/Main.class")), "use").desc;
            assertEquals(shipped, now.startsWith("(L" + type + ";"), now);
            if (shipped) assertTrue(FabricTranslator.read(out.get("META-INF/jars/port.jar")).containsKey(config + ".class"));
        }
    }

    /** Trinkets nests Cardinal Components 5: the rows for 6 must not rewrite the calls of that library, or components are never read or written. */
    @Test
    void anOlderComponentLibraryTheSetNestsKeepsItsSignatures(@TempDir Path temp) throws Exception {
        String component = "org/ladysnake/cca/api/v3/component/Component", tag = "(Lnet/minecraft/nbt/CompoundTag;)V";
        ClassWriter api = new ClassWriter(0);
        api.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, component, null, "java/lang/Object", null);
        api.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "readFromNbt", tag, null, null).visitEnd();
        api.visitEnd();
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "org/ladysnake/cca/impl/Holder", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "load", "(L" + component + ";Lnet/minecraft/nbt/CompoundTag;)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, component, "readFromNbt", tag, true);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        // the library's own container calls its own interface; the mod nests the library
        byte[] library = FabricTranslator.zip(Map.of(component + ".class", api.toByteArray(), "org/ladysnake/cca/impl/Holder.class", w.toByteArray(), "fabric.mod.json",
                bytes("{\"id\":\"cardinal-components-base\",\"version\":\"5.2.0\"}")));
        Path jar = temp.resolve("mod.jar");
        Files.write(jar, FabricTranslator.zip(Map.of("META-INF/jars/cca.jar", library, "fabric.mod.json",
                bytes("{\"id\":\"mod\",\"version\":\"1\",\"depends\":{\"minecraft\":\"1.20.1\"},\"jars\":[{\"file\":\"META-INF/jars/cca.jar\"}]}"))));
        assertEquals(java.util.Set.of(component), FabricTranslator.setWide(jar));
        FabricTranslator translator = new FabricTranslator(ShimIndex.empty(), Files.createDirectory(temp.resolve("work")), table());
        translator.add(jar);
        var result = translator.translate(temp.resolve("out")).get(0);
        assertNull(result.failure);
        var nested = FabricTranslator.read(FabricTranslator.read(Files.readAllBytes(result.output)).get("META-INF/jars/cca.jar"));
        var calls = java.util.Arrays.stream(method(node(nested.get("org/ladysnake/cca/impl/Holder.class")), "load").instructions.toArray())
                .filter(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode m2 && m2.name.equals("readFromNbt"))
                .map(i -> ((org.objectweb.asm.tree.MethodInsnNode) i).desc).toList();
        assertEquals(List.of("(Lnet/minecraft/nbt/CompoundTag;)V"), calls);
    }

    private static byte[] small(String id, String other, String text) throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, id + "/Main", null, other == null ? "java/lang/Object" : other + "/Main", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "run", "(Lnet/minecraft/class_2248;)V", null, null);
        m.visitCode();
        m.visitLdcInsn(text);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return FabricTranslator.zip(Map.of(id + "/Main.class", w.toByteArray(), "fabric.mod.json",
                bytes("{\"id\":\"" + id + "\",\"version\":\"1\",\"depends\":{\"minecraft\":\"1.20.1\"}}")));
    }

    /** A library for 1.21.1 in Fabric's own form: intermediary names, the mixin in a nested jar, its members in an interface. */
    @Test
    void whatAnInstalledFabricModAddsThroughAnInterfaceIsKnownInMojangsNames(@TempDir Path temp) throws Exception {
        ClassWriter api = new ClassWriter(0);
        api.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, "lib/Api", null, "java/lang/Object", null);
        api.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "standingOn", "(Lnet/minecraft/class_2248;)Z", null, null).visitEnd();
        api.visitEnd();
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "lib/mixin/EntityMixin", null, "java/lang/Object", new String[] {"lib/Api"});
        var a = w.visitAnnotation(MIXIN + "Mixin;", false).visitArray("value");
        a.visit(null, org.objectweb.asm.Type.getObjectType("net/minecraft/class_1297"));
        a.visitEnd();
        w.visitEnd();
        byte[] inner = FabricTranslator.zip(Map.of("lib/Api.class", api.toByteArray(), "lib/mixin/EntityMixin.class", w.toByteArray()));
        Path jar = temp.resolve("lib.jar"), connector = temp.resolve("connector.jar");
        Files.write(jar, FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"lib\"}"), "META-INF/jars/inner.jar", inner)));
        Files.write(connector, FabricTranslator.zip(Map.of("mappings/mappings.tiny", bytes("v1\tofficial\tintermediary\tmojang\n"
                + "CLASS\ta\tnet/minecraft/class_2248\tnet/minecraft/world/level/block/Block\nCLASS\td\tnet/minecraft/class_1297\tnet/minecraft/world/entity/Entity\n"
                + "METHOD\td\t()V\ta\tmethod_5773\ttick\nFIELD\td\tI\tb\tfield_1\tx\nFIELD\td\tLa;\tb\tfield_1\ty\n"))));
        FabricNameTable host = FabricNameTable.installed(connector);
        assertEquals("tick", host.member("method_5773", "()V"));
        assertEquals("y", host.member("field_1", "Lnet/minecraft/class_2248;"), "an id of two members, told apart by the descriptor");
        FabricNames names = new FabricNames(host);
        try {
            org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.setJars(List.of(jar), names::renameClass);
            var added = FabricLane.mixinAdditions(List.of(jar)).get("lib/mixin/EntityMixin");
            assertEquals(List.of("net/minecraft/world/entity/Entity"), added.mixinTargets);
            assertEquals(java.util.Set.of("standingOn(Lnet/minecraft/world/level/block/Block;)Z"), added.mixinMethods);
        } finally {
            org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.setJars(List.of());
        }
    }

    private static FabricLane launch(Path mods, int translated) throws Exception {
        System.clearProperty(FabricLane.CONNECTOR_LOCATIONS);
        FabricLane lane = new FabricLane(table());
        lane.collect(mods, true);
        lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
        assertEquals(List.of(), lane.notLoaded);
        assertEquals(translated, lane.translated);
        return lane;
    }

    @Test
    void onlyJarsWhoseAnswersChangedAreTranslatedAgain(@TempDir Path mods) throws Exception {
        installConnector(mods);
        Path folder = Files.createDirectories(mods.resolve(FabricLane.FOLDER));
        Files.write(folder.resolve("lib.jar"), small("lib", null, "1"));
        Files.write(folder.resolve("addon.jar"), small("addon", "lib", "1"));
        Files.write(folder.resolve("alone.jar"), small("alone", null, "1"));
        launch(mods, 3);
        launch(mods, 0);
        Files.write(folder.resolve("alone.jar"), small("alone", null, "2"));
        launch(mods, 1);
        Files.write(folder.resolve("new.jar"), small("fresh", null, "1"));
        launch(mods, 1);
        // the add-on's super class is in it
        Files.write(folder.resolve("lib.jar"), small("lib", null, "2"));
        launch(mods, 2);
        Files.delete(folder.resolve("new.jar"));
        assertEquals(3, launch(mods, 0).loaded.size());
        assertEquals(java.util.Set.of("lib", "addon", "alone"), java.util.Set.of(LoaderFlags.FABRIC1201_MODS.get().split(",")), "from the cache too: the runtime starts for them");
        assertEquals("", LoaderFlags.FORGE1201_MODS.get(""), "they are no Forge mods");
        assertEquals(3, System.getProperty(FabricLane.CONNECTOR_LOCATIONS).split(",").length);
        try (var left = Files.list(mods.resolve("cache/fabric"))) {
            assertEquals(5, left.count(), "three jars, Fabric API's modules, the native mods' facts");
        }
    }

    @Test
    void aJarForBothVersionsWithNamesOf1201IsPointedOut(@TempDir Path mods) throws Exception {
        installConnector(mods);
        Files.write(mods.resolve("open.jar"), jar(">=1.20"));
        FabricLane unused = new FabricLane(table());
        unused.collect(mods, true);
        assertEquals(List.of(), unused.loaded, "a player who has no old Fabric mod hears nothing about Connector's jars");
        Files.write(Files.createDirectories(mods.resolve(FabricLane.FOLDER)).resolve("mine.jar"), small("mine", null, "1"));
        FabricLane lane = new FabricLane(table());
        lane.collect(mods, true);
        assertTrue(Files.exists(mods.resolve("open.jar")), "Connector's own business");
        assertEquals(1, lane.loaded.size(), lane.loaded.toString());
        assertTrue(lane.loaded.get(0).startsWith("open.jar: left to Sinytra Connector") && lane.loaded.get(0).contains(FabricLane.FOLDER), lane.loaded.get(0));
    }

    @Test
    void whatThePlayerHasToInstallIsSaid(@TempDir Path mods) throws Exception {
        installConnector(mods);
        Files.write(mods.resolve("kotlin.jar"), FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"fabric-language-kotlin\",\"version\":\"1.14.4\"}"),
                "META-INF/MANIFEST.MF", bytes("Manifest-Version: 1.0\r\nFabric-Mapping-Namespace: official\r\n\r\n"))));
        Files.write(Files.createDirectories(mods.resolve(FabricLane.FOLDER)).resolve("user.jar"), FabricTranslator.zip(Map.of(
                "fabric.mod.json", bytes("{\"id\":\"user\",\"version\":\"1\"}"), "my/Mod.class", bytes("io/github/fabricators_of_create/porting_lib/A"))));
        FabricLane lane = new FabricLane(table());
        lane.collect(mods, true);
        lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
        assertEquals(2, lane.notLoaded.size(), lane.notLoaded.toString());
        assertEquals(2, lane.notices.size(), lane.notices.toString());
        assertTrue(lane.notices.get(0).contains("1.13.x"), lane.notices.get(0));
        assertTrue(lane.notices.get(1).startsWith("user.jar is not loaded: it needs Porting Lib"), lane.notices.get(1));
        assertEquals(List.of(), lane.loaded);
    }

    private static void installConnector(Path mods) throws Exception {
        Files.write(mods.resolve("connector.jar"), FabricTranslator.zip(Map.of("META-INF/services/net.neoforged.neoforgespi.locating.IDependencyLocator",
                bytes("org.sinytra.connector.locator.ConnectorLocator"), "mappings/mappings.tiny", bytes("tiny\t2\t0\nc\ta\tnet/minecraft/class_2248\n"))));
        Files.write(mods.resolve("api.jar"), FabricTranslator.zip(Map.of("META-INF/neoforge.mods.toml",
                bytes("[[mods]]\nmodId = \"fabric_api\"\ndisplayName = \"Forgified Fabric API\"\n"))));
        Properties on = new Properties();
        on.setProperty(FabricLane.CONFIG_KEY, "true");
        FabricLane.configure(on);
    }

    @Test
    void onlyModsOfThe1201NamesAreTaken() {
        assertTrue(FabricVersions.admits("~1.20", "1.20.1"));
        assertFalse(FabricVersions.admits("~1.20", "1.21.1"));
        assertTrue(FabricVersions.admits(">=1.20.1 <1.20.2", "1.20.1"));
        assertTrue(FabricVersions.admits("1.20.x", "1.20.1"));
        assertFalse(FabricVersions.admits("1.20.x", "1.21.1"));
        assertTrue(FabricVersions.admits(">=1.20-", "1.20"));
        assertFalse(FabricVersions.admits(">=1.20 <1.21-", "1.21.1"));
        assertTrue(FabricVersions.admits(new JsonPrimitive(">=1.20"), "1.21.1"));
        FabricMetadata open = FabricMetadata.parse(bytes("{\"id\":\"a\",\"depends\":{\"minecraft\":\">=1.20\"}}"));
        assertFalse(open.for1201(false)); // admits 1.21.1: Connector's own business
        assertTrue(open.for1201(true));   // unless the player put it into mods/fabric-1.20.1/
        assertFalse(FabricMetadata.parse(bytes("{\"id\":\"a\",\"depends\":{\"minecraft\":\"1.21.1\"}}")).for1201(true));
        assertTrue(FabricMetadata.parse(bytes("{\"id\":\"a\",\"depends\":{\"minecraft\":[\"1.20\",\"1.20.1\"]}}")).for1201(false));
    }

    private static void installConnector1192(Path mods) throws Exception {
        installConnector(mods);
        Properties on = new Properties();
        for (FabricSource s : FabricSource.values()) on.setProperty(s.configKey, "true");
        FabricLane.configure(on);
    }

    @Test
    void aModFor1192GoesThroughItsOwnFolderAndSwitch(@TempDir Path mods) throws Exception {
        installConnector(mods);
        Path placed = mods.resolve("my.jar");
        Files.write(placed, jar("~1.19"));
        Properties without = new Properties();
        without.setProperty(FabricSource.MC_1_19_2.configKey, "false");
        FabricLane.configure(without);
        assertTrue(FabricLane.hint(placed).contains("versions.fabric1192=true"), FabricLane.hint(placed));
        FabricLane off = new FabricLane(table());
        off.collect(mods, true);
        assertTrue(Files.exists(placed), "1.19.2 is switched off");

        installConnector1192(mods);
        assertEquals("", FabricLane.hint(placed));
        FabricLane lane = new FabricLane(table());
        lane.collect(mods, true);
        lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
        assertTrue(Files.exists(mods.resolve("fabric-1.19.2/my.jar")));
        assertEquals(List.of(), lane.notLoaded);
        assertEquals(1, lane.loaded.size(), lane.loaded.toString());
        assertTrue(lane.olderSources.contains("my-mod=1.19.2"), lane.olderSources.toString());
    }

    @Test
    void ofOneModForTwoMinecraftVersionsTheNewerMinecraftIsTaken(@TempDir Path mods) throws Exception {
        installConnector1192(mods);
        // the older Minecraft's build has the higher version number: it still takes more steps
        Files.write(Files.createDirectories(mods.resolve("fabric-1.19.2")).resolve("old.jar"), FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"lib\",\"version\":\"9\"}"))));
        Files.write(Files.createDirectories(mods.resolve(FabricLane.FOLDER)).resolve("new.jar"), small("lib", null, "1"));
        FabricLane lane = new FabricLane(table());
        lane.collect(mods, true);
        lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
        assertEquals(1, lane.loaded.size(), lane.loaded.toString());
        assertTrue(lane.loaded.get(0).startsWith("new.jar"), lane.loaded.get(0));
        assertEquals(1, lane.notLoaded.size(), lane.notLoaded.toString());
        assertTrue(lane.notLoaded.get(0).startsWith("old.jar"), lane.notLoaded.get(0));
        assertEquals(List.of(), lane.olderSources);
    }

    @Test
    void eachVersionTakesItsOwnMods() {
        FabricMetadata old = FabricMetadata.parse(bytes("{\"id\":\"a\",\"depends\":{\"minecraft\":\"1.19.x\"}}"));
        assertTrue(old.isFor(FabricSource.MC_1_19_2, false));
        assertFalse(old.isFor(FabricSource.MC_1_20_1, false));
        FabricMetadata later = FabricMetadata.parse(bytes("{\"id\":\"a\",\"depends\":{\"minecraft\":\">=1.19.3 <1.20\"}}"));
        assertFalse(later.isFor(FabricSource.MC_1_19_2, true), "1.19.3 and 1.19.4 are other games");
        FabricMetadata oldest = FabricMetadata.parse(bytes("{\"id\":\"a\",\"depends\":{\"minecraft\":\"1.18.x\"}}"));
        assertTrue(oldest.isFor(FabricSource.MC_1_18_2, false));
        assertFalse(oldest.isFor(FabricSource.MC_1_19_2, true));
        FabricMetadata nether = FabricMetadata.parse(bytes("{\"id\":\"a\",\"depends\":{\"minecraft\":\"1.16.x\"}}"));
        assertTrue(nether.isFor(FabricSource.MC_1_16_5, false));
        assertFalse(nether.isFor(FabricSource.MC_1_18_2, true));
    }

    @Test
    void aSettingTheOldDefaultWroteIsSwitchedOnOnceAndAPlayersOwnStays(@TempDir Path dir) throws Exception {
        String written = "# other\r\nversions.minecraft1132 = true\r\n# Fabric mods of Minecraft 1.20.1 (mods/fabric-1.20.1/): translated.\r\n"
                + "# Connector. Experimental, few mods tried in a game (read by the loader at startup).\r\nversions.fabric1201 = false\r\n"
                + "# Fabric mods of Minecraft 1.19.2, the same way.\r\nversions.fabric1192 = false\r\n";
        Path file = dir.resolve("legacyconnector.properties");
        Files.writeString(file, written);
        FabricSource.upgradeConfig(file);
        String upgraded = Files.readString(file);
        assertTrue(upgraded.contains("versions.fabric1201 = true\r\n"), upgraded);
        assertTrue(upgraded.contains("versions.fabric1192 = true\r\n"), upgraded);
        assertEquals(written, upgraded.replaceAll("# On by default[^\r\n]*\r\n", "").replace("fabric1201 = true", "fabric1201 = false").replace("fabric1192 = true", "fabric1192 = false"),
                "nothing else changes");
        // the player switches it off afterwards
        String own = upgraded.replace("fabric1201 = true", "fabric1201 = false");
        assertEquals(own, FabricSource.upgraded(own));
        // a line without the layer's comment is the player's
        assertEquals("versions.fabric1201 = false\n", FabricSource.upgraded("versions.fabric1201 = false\n"));
        FabricSource.upgradeConfig(dir.resolve("none.properties"));
        assertFalse(Files.exists(dir.resolve("none.properties")));
    }

    @Test
    void everyVersionIsOnByDefaultAndOtherJarsAreLeftAlone(@TempDir Path mods) throws Exception {
        FabricLane.configure(new Properties());
        for (FabricSource s : FabricSource.values()) assertTrue(s.enabled(), s.mc);
        Properties off = new Properties();
        for (FabricSource s : FabricSource.values()) off.setProperty(s.configKey, "false");
        FabricLane.configure(off);
        assertFalse(FabricLane.enabled());

        // no Fabric jar for the lane, no Connector: nothing is moved and nothing said, whatever else lies in mods/
        FabricLane.configure(new Properties());
        Files.write(mods.resolve("now.jar"), jar("1.21.1"));
        Files.write(mods.resolve("open.jar"), jar(">=1.16.2"));
        Files.write(mods.resolve("forge.jar"), FabricTranslator.zip(Map.of("META-INF/mods.toml", bytes("modLoader=\"javafml\""),
                "fabric.mod.json", bytes("{\"id\":\"both\",\"depends\":{\"minecraft\":\"1.16.5\"}}"))));
        FabricLane quiet = new FabricLane();
        quiet.collect(mods, true);
        quiet.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
        assertEquals(List.of(), quiet.notLoaded);
        assertEquals(List.of(), quiet.notices);
        for (String name : List.of("now.jar", "open.jar", "forge.jar")) assertTrue(Files.exists(mods.resolve(name)), name);

        // jars of the older versions without Connector: moved, one line for the player, one report line per jar
        Files.write(mods.resolve("a.jar"), jar("1.16.5"));
        Files.write(mods.resolve("b.jar"), FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"other\",\"depends\":{\"minecraft\":\"1.16.x\"}}"))));
        Files.write(mods.resolve("c.jar"), FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"third\",\"depends\":{\"minecraft\":\"1.19.2\"}}"))));
        Files.write(mods.resolve("d.jar"), FabricTranslator.zip(Map.of("fabric.mod.json", bytes("{\"id\":\"fourth\",\"depends\":{\"minecraft\":\"1.18.2\"}}"))));
        FabricLane lane = new FabricLane();
        lane.collect(mods, true);
        lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
        assertTrue(Files.exists(mods.resolve("fabric-1.16.5/a.jar")));
        assertTrue(Files.exists(mods.resolve("fabric-1.19.2/c.jar")));
        assertTrue(Files.exists(mods.resolve("fabric-1.18.2/d.jar")));
        assertEquals(1, lane.notices.size(), lane.notices.toString());
        assertTrue(lane.notices.get(0).contains("install Sinytra Connector and Forgified Fabric API"), lane.notices.get(0));
        assertEquals(4, lane.notLoaded.size(), lane.notLoaded.toString());
    }

    /** One of the two installed: the line asks for the other only, and nothing is handed to Connector. */
    @Test
    void oneOfConnectorAndFabricApiMissingIsNamed(@TempDir Path root) throws Exception {
        for (String present : List.of("connector.jar", "api.jar")) {
            Path mods = Files.createDirectories(root.resolve(present + "-only"));
            installConnector(mods);
            Files.delete(mods.resolve(present.equals("api.jar") ? "connector.jar" : "api.jar"));
            Files.write(mods.resolve("mymod.jar"), jar("1.20.1"));
            System.clearProperty(FabricLane.CONNECTOR_LOCATIONS);
            FabricLane lane = new FabricLane();
            lane.collect(mods, true);
            lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
            String missing = present.equals("api.jar") ? "Sinytra Connector" : "Forgified Fabric API";
            assertEquals(1, lane.notices.size(), lane.notices.toString());
            assertTrue(lane.notices.get(0).contains("install " + missing + " for"), lane.notices.get(0));
            assertEquals(1, lane.notLoaded.size(), lane.notLoaded.toString());
            assertNull(System.getProperty(FabricLane.CONNECTOR_LOCATIONS));
        }
    }

    /** legacy.autoSortMods=false: Connector would stop at the jar; the error names it and the folder. Without Connector nothing stops, so a warning. */
    @Test
    void aJarThatStaysInModsIsAnErrorThatNamesTheFolder(@TempDir Path root) throws Exception {
        for (boolean withConnector : new boolean[] {true, false}) {
            Path mods = Files.createDirectories(root.resolve("connector-" + withConnector));
            installConnector(mods);
            if (!withConnector) Files.delete(mods.resolve("connector.jar"));
            Files.write(mods.resolve("old.jar"), jar("1.20.1"));
            FabricLane lane = new FabricLane(table());
            lane.collect(mods, false);
            assertTrue(Files.exists(mods.resolve("old.jar")));
            List<String> said = withConnector ? lane.errors : lane.notices;
            assertEquals(1, said.size(), said.toString());
            assertTrue(said.get(0).startsWith("mods/old.jar is a Fabric mod for Minecraft 1.20.1"), said.get(0));
            assertTrue(said.get(0).contains("move it into mods/fabric-1.20.1/"), said.get(0));
            assertEquals(List.of(), withConnector ? lane.notices : lane.errors);
        }
    }

    @Test
    void handsTheTranslationToConnectorInTheSameLaunch(@TempDir Path mods) throws Exception {
        Files.write(mods.resolve("my, mod.jar"), jar("1.20.1"));
        installConnector(mods);
        System.setProperty(FabricLane.CONNECTOR_LOCATIONS, "elsewhere");
        String first = null;
        for (int launch = 0; launch < 2; launch++) { // the second one takes the cache
            System.setProperty(FabricLane.CONNECTOR_LOCATIONS, "elsewhere");
            FabricLane lane = new FabricLane(table());
            lane.collect(mods, true);
            lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
            assertEquals(List.of(), lane.notLoaded);
            assertEquals(1, lane.loaded.size());
            String[] locations = System.getProperty(FabricLane.CONNECTOR_LOCATIONS).split(",");
            assertEquals(2, locations.length);
            assertEquals("elsewhere", locations[0]);
            assertTrue(Files.exists(Path.of(locations[1]).resolve("my, mod.jar")));
            if (first == null) first = locations[1];
            assertEquals(first, locations[1]);
        }
    }

    @Test
    void withoutConnectorTheReportSaysWhatToInstall(@TempDir Path mods) throws Exception {
        Files.write(mods.resolve("mymod.jar"), jar("1.20.1"));
        Properties no = new Properties();
        no.setProperty(FabricLane.CONFIG_KEY, "false");
        FabricLane.configure(no);
        FabricLane off = new FabricLane();
        off.collect(mods, true);
        assertTrue(Files.exists(mods.resolve("mymod.jar")), "switched off: nothing is touched");
        assertTrue(FabricLane.hint(mods.resolve("mymod.jar")).contains(FabricLane.CONFIG_KEY));

        Properties on = new Properties();
        on.setProperty(FabricLane.CONFIG_KEY, "true");
        FabricLane.configure(on);
        FabricLane lane = new FabricLane();
        lane.collect(mods, true);
        assertTrue(Files.exists(mods.resolve(FabricLane.FOLDER).resolve("mymod.jar")));
        lane.run(mods.resolve("cache"), ShimIndex.empty(), List.of(), "test");
        assertEquals(1, lane.notLoaded.size());
        assertTrue(lane.notLoaded.get(0).contains("install Sinytra Connector and Forgified Fabric API"), lane.notLoaded.get(0));
        assertNull(System.getProperty(FabricLane.CONNECTOR_LOCATIONS));

        // the same mod installed for 1.21.1, and the old Fabric API: said, not handed over a second time
        Files.write(mods.resolve("native.jar"), FabricTranslator.zip(Map.of("META-INF/neoforge.mods.toml",
                bytes("modLoader=\"javafml\"\n[[mods]]\nversion=\"2\"\nmodId=\"my_mod\"\n[[dependencies.my_mod]]\nmodId=\"other\"\n"))));
        Files.write(mods.resolve(FabricLane.FOLDER).resolve("api.jar"), FabricTranslator.zip(Map.of("fabric.mod.json",
                bytes("{\"id\":\"fabric-api\",\"version\":\"0.92\",\"depends\":{\"minecraft\":\"~1.20.1\"}}"))));
        FabricLane again = new FabricLane();
        again.collect(mods, true);
        assertEquals(2, again.notLoaded.size(), again.notLoaded.toString());
        assertTrue(again.notLoaded.get(0).contains("Forgified Fabric API"), again.notLoaded.get(0));
        assertTrue(again.notLoaded.get(1).contains("native.jar"), again.notLoaded.get(1));
    }
}
