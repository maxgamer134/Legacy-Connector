package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@link LegacyMixinConfigs}: which of a 1.12.2 mod's mixin configs survive translation (only mixins on classes of the translated
 * jar or on shim classes that have the members the mixin needs), the rewritten config, and the {@code @Shadow} field retargeting.
 */
class LegacyMixinConfigsTest implements Opcodes {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String SHIM_ENTITY = "legacyconnector/v1_12_2/net/minecraft/entity/Entity";
    private static final Gson GSON = new Gson();

    private static ClassNode mixin(String name, String superName, String... targets) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC | ACC_ABSTRACT;
        n.name = name;
        n.superName = superName;
        AnnotationVisitor av = n.visitAnnotation(MIXIN, false);
        AnnotationVisitor arr = av.visitArray("value");
        for (String t : targets) arr.visit(null, Type.getObjectType(t));
        arr.visitEnd();
        av.visitEnd();
        return n;
    }

    private static MethodNode inject(ClassNode n, String name, String... methods) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, "()V", null, null);
        AnnotationVisitor av = m.visitAnnotation(INJECT, true);
        AnnotationVisitor arr = av.visitArray("method");
        for (String s : methods) arr.visit(null, s);
        arr.visitEnd();
        av.visitEnd();
        m.visitInsn(RETURN);
        n.methods.add(m);
        return m;
    }

    private static byte[] bytes(ClassNode n) {
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return w.toByteArray();
    }

    private static ClassNode plain(String name) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        return n;
    }

    private static Hierarchy hierarchy(ClassNode... locals) {
        Map<String, ClassInfo> shim = new HashMap<>();
        shim.put("java/lang/Object", new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC));
        ClassInfo entity = new ClassInfo(SHIM_ENTITY, "java/lang/Object", List.of(), ACC_PUBLIC);
        entity.methods.put("onUpdate()V", ACC_PUBLIC);
        entity.methods.put("mcc$get$isDead(L" + SHIM_ENTITY + ";)Z", ACC_PUBLIC | ACC_STATIC);
        entity.fields.put("posX:D", ACC_PUBLIC);
        shim.put(entity.name, entity);
        Hierarchy h = new Hierarchy(new ShimIndex(shim), null, Map.of(), org.kylebeep.legacyconnector.loader.LegacyVersion.V1_12_2);
        for (ClassNode l : locals) h.addLocal(ClassInfo.of(l));
        return h;
    }

    private static String config(String pkg, List<String> mixins, List<String> client, List<String> server) {
        JsonObject o = new JsonObject();
        o.addProperty("package", pkg);
        o.addProperty("required", true);
        o.addProperty("refmap", "mixins.mod.refmap.json");
        o.addProperty("plugin", "mod.MixinPlugin");
        if (mixins != null) o.add("mixins", GSON.toJsonTree(mixins));
        if (client != null) o.add("client", GSON.toJsonTree(client));
        if (server != null) o.add("server", GSON.toJsonTree(server));
        return o.toString();
    }

    private static Map<String, byte[]> files(String name, String json) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put(name, json.getBytes(StandardCharsets.UTF_8));
        return m;
    }

    @Test
    void launchWrapperInitConfigRunsInTheHostModPhase() {
        ClassNode target = plain("mod/Machine");
        ClassNode mx = mixin("mod/mixin/MachineMixin", "java/lang/Object", target.name);
        for (String phase : List.of("@env(INIT)", "@env(PREINIT)", "@env(DEFAULT)", "CUSTOM")) {
            JsonObject cfg = GSON.fromJson(config("mod.mixin", List.of("MachineMixin"), null, null), JsonObject.class);
            cfg.addProperty("target", phase);
            LegacyJar jar = new LegacyJar(Path.of("phases.jar"));
            Map<String, byte[]> resources = files("early.json", cfg.toString());
            LegacyMixinConfigs.apply(jar, resources, Map.of(mx.name, mx, target.name, target), hierarchy(target));
            JsonObject output = GSON.fromJson(new String(resources.get(jar.mixinConfigResources.getFirst()), StandardCharsets.UTF_8), JsonObject.class);
            if (phase.equals("@env(INIT)") || phase.equals("@env(PREINIT)")) assertFalse(output.has("target"));
            else assertEquals(phase, output.get("target").getAsString());
        }
    }

    @Test
    void mixinOnAClassOfTheJarKeepsItsConfigRewritten() {
        ClassNode target = plain("mod/Machine");
        ClassNode mx = mixin("mod/mixin/MachineMixin", "java/lang/Object", "mod/Machine");
        LegacyJar jar = new LegacyJar(Path.of("My Mod-1.0.jar"));
        Map<String, byte[]> other = files("mixins.mod.json", config("mod.mixin", List.of("MachineMixin"), null, null));
        List<String> notes = LegacyMixinConfigs.apply(jar, other, Map.of(mx.name, mx, target.name, target), hierarchy(target));

        String renamed = LegacyMixinConfigs.PREFIX + "My_Mod-1_0.mixins.mod.json";
        assertEquals(List.of(renamed), jar.mixinConfigResources);
        assertFalse(other.containsKey("mixins.mod.json"), "the original is moved");
        JsonObject out = GSON.fromJson(new String(other.get(renamed), StandardCharsets.UTF_8), JsonObject.class);
        assertFalse(out.get("required").getAsBoolean());
        assertFalse(out.has("refmap"));
        assertFalse(out.has("plugin"));
        assertEquals(0, out.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals(1, out.getAsJsonArray("mixins").size());
        assertEquals(1, notes.size());
        assertTrue(notes.get(0).contains("1 of 1"), notes.get(0));
    }

    @Test
    void relocatesLegacyObjectTypesInMixinSelectors() {
        ClassNode mx = mixin("mod/mixin/StateMixin", "java/lang/Object", "net/minecraftforge/fml/common/LoadController");
        var handler = mx.visitMethod(ACC_PRIVATE, "hook", "()V", null, null);
        var inject = handler.visitAnnotation(INJECT, true);
        var methods = inject.visitArray("method");
        methods.visit(null, "dispatch([Lnet/minecraftforge/fml/common/LoaderState$ModState;)V");
        var points = inject.visitArray("at");
        var at = points.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("target", "Lnet/minecraftforge/fml/common/Loader;getConfigDir()Ljava/io/File;");
        LegacyVersion version = LegacyVersion.V1_12_2;
        LegacyMixinConfigs.relocateSelectors(mx, new LegacyRemapper(version, McpMappings.forVersion(version), null, null));

        var annotation = mx.methods.get(0).visibleAnnotations.get(0);
        assertEquals(List.of("dispatch([Llegacyconnector/v1_12_2/net/minecraftforge/fml/common/LoaderState$ModState;)V"), annotation.values.get(1));
        var point = (AnnotationNode) ((List<?>) annotation.values.get(3)).get(0);
        assertEquals("Llegacyconnector/v1_12_2/net/minecraftforge/fml/common/Loader;getConfigDir()Ljava/io/File;", point.values.get(1));
    }

    @Test
    void configsWithTheSameBasenameKeepBothRegistrations() {
        ClassNode target = plain("mod/Machine");
        ClassNode mx = mixin("mod/mixin/MachineMixin", "java/lang/Object", target.name);
        LegacyJar jar = new LegacyJar(Path.of("example.jar"));
        Map<String, byte[]> resources = files("common/machine.json", config("mod.mixin", List.of("MachineMixin"), null, null));
        resources.putAll(files("client/machine.json", config("mod.mixin", null, List.of("MachineMixin"), null)));

        LegacyMixinConfigs.apply(jar, resources, Map.of(mx.name, mx, target.name, target), hierarchy(target));

        assertEquals(2, jar.mixinConfigResources.size());
        assertEquals(2, resources.size());
        JsonObject common = GSON.fromJson(new String(resources.get(jar.mixinConfigResources.get(0)), StandardCharsets.UTF_8), JsonObject.class);
        JsonObject client = GSON.fromJson(new String(resources.get(jar.mixinConfigResources.get(1)), StandardCharsets.UTF_8), JsonObject.class);
        assertTrue(common.has("mixins"));
        assertTrue(client.has("client"));
    }

    @Test
    void aConfigWhoseListComesFromCodeGetsItsAccessorInterfacesOnly() {
        // GTNH-style early config: a package, no "mixins" and no plugin; the mod's loader names the mixins at launch
        ClassNode accessor = mixin("mod/mixins/early/EntityAccessor", "java/lang/Object", SHIM_ENTITY);
        accessor.access = ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE;
        MethodNode get = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "getPosX", "()D", null, null);
        AnnotationVisitor av = get.visitAnnotation("Lorg/spongepowered/asm/mixin/gen/Accessor;", true);
        av.visit("value", "posX");
        av.visitEnd();
        accessor.methods.add(get);
        ClassNode target = plain("mod/Machine");
        ClassNode behaviour = mixin("mod/mixins/early/MachineMixin", "java/lang/Object", target.name);
        inject(behaviour, "onTick", "tick");
        JsonObject cfg = new JsonObject();
        cfg.addProperty("package", "mod.mixins.early");
        cfg.addProperty("required", true);
        LegacyJar jar = new LegacyJar(Path.of("lib.jar"));
        Map<String, byte[]> other = files("mixins.lib.early.json", cfg.toString());
        Map<String, ClassNode> nodes = Map.of(accessor.name, accessor, behaviour.name, behaviour, target.name, target);
        List<String> notes = LegacyMixinConfigs.apply(jar, other, nodes, hierarchy(target));
        assertEquals(1, jar.mixinConfigResources.size(), String.valueOf(notes));
        JsonObject out = GSON.fromJson(new String(other.get(jar.mixinConfigResources.getFirst()), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals(1, out.getAsJsonArray("mixins").size());
        assertEquals("EntityAccessor", out.getAsJsonArray("mixins").get(0).getAsString());
    }

    @Test
    void aMixinThatNamesAnAbsentPlatformInATryBlockIsNotApplied() {
        // SuperMartijn642's Core Lib: its plugin adds the mixin beside SpongeForge only, and the calls stand in a try block, which the stubber leaves alone
        ClassNode plugin = plain("mod/MixinPlugin");
        MethodNode names = new MethodNode(ACC_PUBLIC, "getMixins", "()Ljava/util/List;", null, null);
        names.visitMethodInsn(INVOKESTATIC, "mod/MixinPlugin", "names", "()Ljava/util/List;", false);
        names.visitInsn(ARETURN);
        plugin.methods.add(names);
        ClassNode always = mixin("mod/mixin/EntityMixin", "java/lang/Object", SHIM_ENTITY);
        inject(always, "always", "onUpdate");
        ClassNode added = mixin("mod/mixin/other/EntityMixinOther", "java/lang/Object", SHIM_ENTITY);
        inject(added, "added", "onUpdate");
        ClassNode platform = mixin("mod/mixin/platform/EntityMixinPlatform", "java/lang/Object", SHIM_ENTITY);
        MethodNode guarded = inject(platform, "guarded", "onUpdate");
        guarded.instructions.clear();
        org.objectweb.asm.Label from = new org.objectweb.asm.Label(), to = new org.objectweb.asm.Label(), caught = new org.objectweb.asm.Label();
        guarded.visitTryCatchBlock(from, to, caught, "java/lang/Throwable");
        guarded.visitLabel(from);
        guarded.visitMethodInsn(INVOKESTATIC, "platform/not/here/Tracker", "tick", "()V", false);
        guarded.visitLabel(to);
        guarded.visitInsn(RETURN);
        guarded.visitLabel(caught);
        guarded.visitInsn(POP);
        guarded.visitInsn(RETURN);
        LegacyJar jar = new LegacyJar(Path.of("lib.jar"));
        Map<String, byte[]> other = files("lib.mixins.json", config("mod.mixin", List.of("EntityMixin"), null, null));
        Map<String, ClassNode> nodes = Map.of(plugin.name, plugin, always.name, always, added.name, added, platform.name, platform);
        List<String> notes = LegacyMixinConfigs.apply(jar, other, nodes, hierarchy(plugin, always, added, platform));
        JsonObject out = GSON.fromJson(new String(other.get(jar.mixinConfigResources.getFirst()), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals("[\"EntityMixin\",\"other.EntityMixinOther\"]", out.getAsJsonArray("mixins").toString(), String.valueOf(notes));
    }

    @Test
    void mixinOnAVanillaClassTheShimDoesNotHaveIsDroppedAndTheConfigStays() {
        ClassNode mx = mixin("mod/mixin/WorldMixin", "java/lang/Object", "net/minecraft/world/World");
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        Map<String, byte[]> other = files("mixins.m.json", config("mod.mixin", List.of("WorldMixin"), null, null));
        List<String> notes = LegacyMixinConfigs.apply(jar, other, Map.of(mx.name, mx), hierarchy());
        assertTrue(jar.mixinConfigResources.isEmpty());
        assertTrue(other.containsKey("mixins.m.json"));
        assertEquals(1, notes.size());
        assertTrue(notes.get(0).contains("none of its 1 mixin(s)"), notes.get(0));
    }

    @Test
    void aMixinWhoseMixinSuperclassDoesNotApplyIsDroppedToo() {
        ClassNode target = plain("mod/Machine");
        ClassNode base = mixin("mod/mixin/Base", "java/lang/Object", "net/minecraft/world/World");
        ClassNode child = mixin("mod/mixin/Child", "mod/mixin/Base", "mod/Machine");
        ClassNode other1 = mixin("mod/mixin/Ok", "java/lang/Object", "mod/Machine");
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        Map<String, byte[]> other = files("m.json", config("mod.mixin", List.of("Base", "Child", "Ok"), null, null));
        Map<String, ClassNode> nodes = Map.of(base.name, base, child.name, child, other1.name, other1, target.name, target);
        List<String> notes = LegacyMixinConfigs.apply(jar, other, nodes, hierarchy(target));
        JsonObject out = GSON.fromJson(new String(other.get(jar.mixinConfigResources.get(0)), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals(List.of("Ok"), List.of(out.getAsJsonArray("mixins").get(0).getAsString()));
        assertEquals(1, out.getAsJsonArray("mixins").size());
        assertTrue(notes.get(0).contains("1 of 3"), notes.get(0));
        assertTrue(notes.get(0).contains("Base") && notes.get(0).contains("Child"), notes.get(0));
    }

    @Test
    void clientAndServerSectionsAreFilteredLikeTheMainOne() {
        ClassNode target = plain("mod/Machine");
        ClassNode a = mixin("mod/mixin/A", "java/lang/Object", "mod/Machine");
        ClassNode b = mixin("mod/mixin/B", "java/lang/Object", "net/minecraft/client/Gui");
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        Map<String, byte[]> other = files("m.json", config("mod.mixin", List.of(), List.of("A", "B"), List.of("B")));
        LegacyMixinConfigs.apply(jar, other, Map.of(a.name, a, b.name, b, target.name, target), hierarchy(target));
        JsonObject out = GSON.fromJson(new String(other.get(jar.mixinConfigResources.get(0)), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals(1, out.getAsJsonArray("client").size());
        assertEquals(0, out.getAsJsonArray("server").size());
    }

    @Test
    void jsonThatIsNotAMixinConfigIsIgnored() {
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        Map<String, byte[]> other = new LinkedHashMap<>();
        other.put("assets/mod/x.json", "{\"package\":\"a\",\"mixins\":[\"B\"]}".getBytes(StandardCharsets.UTF_8));
        other.put("META-INF/y.json", "{\"package\":\"a\",\"mixins\":[\"B\"]}".getBytes(StandardCharsets.UTF_8));
        other.put("data.json", "{\"name\":\"x\"}".getBytes(StandardCharsets.UTF_8));
        other.put("pkg.json", "{\"package\":5}".getBytes(StandardCharsets.UTF_8));
        other.put("empty.json", "{\"package\":\"a.b\"}".getBytes(StandardCharsets.UTF_8));
        other.put("bad.json", "{\"package\": nope \"package\"".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> before = new LinkedHashMap<>(other);
        List<String> notes = LegacyMixinConfigs.apply(jar, other, Map.of(), hierarchy());
        assertEquals(before.keySet(), other.keySet());
        assertTrue(jar.mixinConfigResources.isEmpty());
        assertTrue(notes.stream().noneMatch(s -> s.contains("empty.json")), "a package with no mixin lists is not reported");
    }

    @Test
    void mixinOnAShimClassNeedsItsInjectorsToResolveAgainstDeclaredMethods() {
        ClassNode ok = mixin("mod/mixin/Ok", "java/lang/Object", SHIM_ENTITY);
        inject(ok, "h", "onUpdate");
        ClassNode bad = mixin("mod/mixin/Bad", "java/lang/Object", SHIM_ENTITY);
        inject(bad, "h", "inheritedOrMissing");
        Hierarchy h = hierarchy();
        assertTrue(LegacyMixinConfigs.injectorsResolve(ok, SHIM_ENTITY, h));
        assertFalse(LegacyMixinConfigs.injectorsResolve(bad, SHIM_ENTITY, h));
        // selector forms: owner-qualified with descriptor, and a bare name with descriptor
        ClassNode sel = mixin("mod/mixin/Sel", "java/lang/Object", SHIM_ENTITY);
        inject(sel, "a", "Lnet/minecraft/entity/Entity;onUpdate()V", "onUpdate()V");
        assertTrue(LegacyMixinConfigs.injectorsResolve(sel, SHIM_ENTITY, h));

        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        Map<String, byte[]> other = files("m.json", config("mod.mixin", List.of("Ok", "Bad"), null, null));
        LegacyMixinConfigs.apply(jar, other, Map.of(ok.name, ok, bad.name, bad), h);
        JsonObject out = GSON.fromJson(new String(other.get(jar.mixinConfigResources.get(0)), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals(1, out.getAsJsonArray("mixins").size());
        assertEquals("Ok", out.getAsJsonArray("mixins").get(0).getAsString());
    }

    private static void code(MethodNode m, java.util.function.Consumer<MethodNode> body) {
        m.instructions.clear();
        body.accept(m);
        m.visitInsn(RETURN);
    }

    private static ClassNode twoHooks(java.util.function.Consumer<MethodNode> here, java.util.function.Consumer<MethodNode> missing) {
        ClassNode n = mixin("mod/mixin/Two", "java/lang/Object", SHIM_ENTITY);
        n.fields.add(new FieldNode(ACC_PRIVATE, "count", "I", null, null));
        n.fields.add(new FieldNode(ACC_PRIVATE, "list", "Ljava/util/List;", null, null));
        code(inject(n, "here", "onUpdate"), here);
        code(inject(n, "missing", "renderWorldPass"), missing);
        return n;
    }

    private static void field(MethodNode m, int op, String name, String desc) {
        m.visitVarInsn(ALOAD, 0);
        if (op == PUTFIELD) m.visitInsn(desc.equals("I") ? ICONST_1 : ACONST_NULL);
        m.visitFieldInsn(op, "mod/mixin/Two", name, desc);
        if (op == GETFIELD) m.visitInsn(POP);
    }

    private static void call(MethodNode m, String name) {
        m.visitMethodInsn(INVOKESTATIC, "x/GlStateManager", name, "()V", false);
    }

    /** SecurityCraft 1.12.2: one of its renderer mixin's six hooks named a method the layer's class lacked, and none was applied. */
    @Test
    void theHookWithoutItsMethodIsLeftOutAndTheOthersApply() {
        ClassNode two = twoHooks(m -> {}, m -> {});
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        Map<String, byte[]> other = files("m.json", config("mod.mixin", List.of("Two"), null, null));
        List<String> notes = LegacyMixinConfigs.apply(jar, other, Map.of(two.name, two), hierarchy());
        assertEquals(List.of("here"), two.methods.stream().map(m -> m.name).toList());
        JsonObject out = GSON.fromJson(new String(other.get(jar.mixinConfigResources.get(0)), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals(1, out.getAsJsonArray("mixins").size());
        assertTrue(notes.stream().anyMatch(s -> s.contains("Two is applied without missing (renderWorldPass)")), notes.toString());
    }

    /** {@code defaultRequire: 1}: every hook of the mod is a required one. Such hooks often hand their work to each other through the game's own objects. */
    @Test
    void aConfigThatRequiresEveryHookKeepsTheMixinOut() {
        ClassNode two = twoHooks(m -> {}, m -> {});
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        JsonObject cfg = GSON.fromJson(config("mod.mixin", List.of("Two"), null, null), JsonObject.class);
        JsonObject injectors = new JsonObject();
        injectors.addProperty("defaultRequire", 1);
        cfg.add("injectors", injectors);
        List<String> notes = LegacyMixinConfigs.apply(jar, files("m.json", GSON.toJson(cfg)), Map.of(two.name, two), hierarchy());
        assertEquals(List.of("here", "missing"), two.methods.stream().map(m -> m.name).toList());
        assertTrue(notes.stream().noneMatch(s -> s.contains("applied without")), notes.toString());
        // the hook's own word goes before the config's
        ClassNode optional = twoHooks(m -> {}, m -> {});
        var inject = optional.methods.get(1).visibleAnnotations.get(0);
        inject.values.add("require");
        inject.values.add(0);
        assertEquals(1, MixinHooksLeftOut.take(optional, hierarchy(), Map.of(), 1).size());
    }

    @Test
    void hooksThatBelongTogetherStayOutTogether() {
        Hierarchy h = hierarchy();
        // the missing hook sets what the other reads
        ClassNode state = twoHooks(m -> field(m, GETFIELD, "count", "I"), m -> field(m, PUTFIELD, "count", "I"));
        assertEquals(List.of(), MixinHooksLeftOut.take(state, h, Map.of()));
        assertEquals(2, state.methods.size());
        // both use one list
        assertEquals(List.of(), MixinHooksLeftOut.take(twoHooks(m -> field(m, GETFIELD, "list", "Ljava/util/List;"), m -> field(m, GETFIELD, "list", "Ljava/util/List;")), h, Map.of()));
        // one opens, the other closes
        assertEquals(List.of(), MixinHooksLeftOut.take(twoHooks(m -> call(m, "popMatrix"), m -> call(m, "pushMatrix")), h, Map.of()));
        // the other calls it
        assertEquals(List.of(), MixinHooksLeftOut.take(twoHooks(m -> {
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKESPECIAL, "mod/mixin/Two", "missing", "()V", false);
        }, m -> {}), h, Map.of()));
        // a balanced one, and one that only reads what the other sets, can go
        assertEquals(1, MixinHooksLeftOut.take(twoHooks(m -> {}, m -> {
            call(m, "pushMatrix");
            call(m, "popMatrix");
        }), h, Map.of()).size());
        assertEquals(1, MixinHooksLeftOut.take(twoHooks(m -> field(m, PUTFIELD, "count", "I"), m -> field(m, GETFIELD, "count", "I")), h, Map.of()).size());
        // the missing hook sets a field of another class of the mod through a helper, the other reads it there
        ClassNode helper = plain("mod/State");
        helper.fields.add(new FieldNode(ACC_STATIC, "on", "I", null, null));
        MethodNode set = new MethodNode(ACC_PUBLIC | ACC_STATIC, "begin", "()V", null, null);
        set.visitInsn(ICONST_1);
        set.visitFieldInsn(PUTSTATIC, "mod/State", "on", "I");
        set.visitInsn(RETURN);
        helper.methods.add(set);
        java.util.function.Consumer<MethodNode> begins = m -> m.visitMethodInsn(INVOKESTATIC, "mod/State", "begin", "()V", false);
        assertEquals(List.of(), MixinHooksLeftOut.take(twoHooks(m -> {
            m.visitFieldInsn(GETSTATIC, "mod/State", "on", "I");
            m.visitInsn(POP);
        }, begins), h, Map.of(helper.name, helper)));
        assertEquals(1, MixinHooksLeftOut.take(twoHooks(m -> {}, begins), h, Map.of(helper.name, helper)).size());
    }

    @Test
    void aRequiredHookOrAnOverwriteWithoutItsMethodKeepsTheMixinOut() {
        Hierarchy h = hierarchy();
        ClassNode required = twoHooks(m -> {}, m -> {});
        var inject = required.methods.get(1).visibleAnnotations.get(0);
        inject.values.add("require");
        inject.values.add(1);
        assertEquals(List.of(), MixinHooksLeftOut.take(required, h, Map.of()));
        ClassNode overwrite = twoHooks(m -> {}, m -> {});
        overwrite.methods.remove(1);
        MethodNode o = new MethodNode(ACC_PUBLIC, "noSuchMethod", "()V", null, null);
        o.visitAnnotation("Lorg/spongepowered/asm/mixin/Overwrite;", true).visitEnd();
        o.visitInsn(RETURN);
        overwrite.methods.add(o);
        assertEquals(List.of(), MixinHooksLeftOut.take(overwrite, h, Map.of()));
        // nothing but the missing hook: nothing to apply
        ClassNode only = mixin("mod/mixin/Only", "java/lang/Object", SHIM_ENTITY);
        inject(only, "missing", "renderWorldPass");
        assertEquals(List.of(), MixinHooksLeftOut.take(only, h, Map.of()));
    }

    /** Serene Seasons 1.7.10: its winter is an @Overwrite of World's rule for snow. */
    @Test
    void a1710MixinThatOnlyReplacesARuleOfTheWorldIsApplied() {
        String world = "legacyconnector/v1_7_10/net/minecraft/world/World";
        ClassInfo info = new ClassInfo(world, "java/lang/Object", List.of(), ACC_PUBLIC);
        for (String m : List.of("canSnowAtBody(IIIZ)Z", "isRaining()Z", "setBlock(IIIZ)Z")) info.methods.put(m, ACC_PUBLIC);
        Hierarchy h = new Hierarchy(new ShimIndex(new HashMap<>(Map.of(world, info, "java/lang/Object", new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC)))), null, Map.of(),
                org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10);
        ClassNode rule = mixin("mod/mixin/Rule", "java/lang/Object", world), body = mixin("mod/mixin/Body", "java/lang/Object", world), more = mixin("mod/mixin/More", "java/lang/Object", world);
        method(rule, "canSnowAtBody", "(IIIZ)Z", "Overwrite");
        method(rule, "isRaining", "()Z", "Shadow");
        method(body, "setBlock", "(IIIZ)Z", "Overwrite"); // the layer's own body stays
        method(more, "canSnowAtBody", "(IIIZ)Z", "Overwrite");
        inject(more, "h", "isRaining");
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        jar.version = org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10;
        Map<String, byte[]> other = files("m.json", config("mod.mixin", List.of("Rule", "Body", "More"), null, null));
        LegacyMixinConfigs.apply(jar, other, Map.of(rule.name, rule, body.name, body, more.name, more), h);
        JsonObject out = GSON.fromJson(new String(other.get(jar.mixinConfigResources.get(0)), StandardCharsets.UTF_8), JsonObject.class);
        assertEquals("[\"Rule\"]", out.getAsJsonArray("mixins").toString());
    }

    private static void method(ClassNode n, String name, String desc, String annotation) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.visitAnnotation("Lorg/spongepowered/asm/mixin/" + annotation + ";", true).visitEnd();
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 5);
        n.methods.add(m);
    }

    @Test
    void onlyLocalCapturingInjectionsOnShimTargetsMaySkipAnIncompatibleLayout() {
        var h = hierarchy();
        for (String target : List.of(SHIM_ENTITY, "mod/OriginalTarget")) {
            var mx = mixin("mod/mixin/Capturing", "java/lang/Object", target);
            for (String mode : List.of("NO_CAPTURE", "PRINT", "CAPTURE_FAILSOFT", "CAPTURE_FAILHARD", "CAPTURE_FAILEXCEPTION")) {
                var a = inject(mx, mode, "onUpdate").visibleAnnotations.get(0);
                a.visitEnum("locals", "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", mode);
                a.visit("require", 1);
            }
            assertEquals(target.equals(SHIM_ENTITY) ? 3 : 0, LegacyMixinConfigs.softenShimLocalCapture(mx, h));
            for (var method : mx.methods) {
                var values = method.visibleAnnotations.get(0).values;
                boolean optional = target.equals(SHIM_ENTITY) && method.name.startsWith("CAPTURE_");
                assertEquals(optional ? "CAPTURE_FAILSOFT" : method.name, ((String[]) values.get(3))[1]);
                assertEquals(optional ? 0 : 1, values.get(5));
            }
        }
    }

    /** The shim reads a virtual field through its accessor, so a point on the field's access (#717) would match nothing. */
    @Test
    void pointsOnVirtualFieldsBecomeTheirAccessors() {
        String modify = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", redirect = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
        String read = "L" + SHIM_ENTITY + ";isDead:Z", accessor = "mcc$get$isDead(L" + SHIM_ENTITY + ";)Z";
        assertEquals(List.of("INVOKE", accessor), point(modify, read, null));
        assertEquals(List.of("INVOKE", accessor), point(modify, read, GETFIELD), "the opcode is dropped: a call has none");
        assertEquals(List.of("INVOKE", accessor), point(redirect, read, null));
        // no accessor for writing, a real field, and a class that is no shim
        assertEquals(List.of("FIELD", read, PUTFIELD), point(modify, read, PUTFIELD));
        assertEquals(List.of("FIELD", "L" + SHIM_ENTITY + ";posX:D"), point(modify, "L" + SHIM_ENTITY + ";posX:D", null));
        assertEquals(List.of("FIELD", "Lmod/Thing;isDead:Z"), point(modify, "Lmod/Thing;isDead:Z", null));
    }

    /** The values of the injection point after the bridge, in order. */
    private static List<Object> point(String injector, String target, Integer opcode) {
        ClassNode mx = mixin("mod/mixin/Points", "java/lang/Object", SHIM_ENTITY);
        MethodNode m = new MethodNode(ACC_PRIVATE, "h", "()V", null, null);
        AnnotationVisitor av = m.visitAnnotation(injector, true);
        AnnotationVisitor at = av.visitArray("at").visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", "FIELD");
        at.visit("target", target);
        if (opcode != null) at.visit("opcode", opcode);
        mx.methods.add(m);
        LegacyMixinConfigs.bridgeVirtualFieldPoints(mx, hierarchy());
        AnnotationNode node = (AnnotationNode) ((List<?>) m.visibleAnnotations.get(0).values.get(1)).get(0);
        List<Object> out = new java.util.ArrayList<>();
        for (int i = 1; i < node.values.size(); i += 2) out.add(node.values.get(i));
        return out;
    }

    @Test
    void injectorWithoutAMethodNameDoesNotResolve() {
        ClassNode mx = mixin("mod/mixin/Empty", "java/lang/Object", SHIM_ENTITY);
        inject(mx, "h");
        assertFalse(LegacyMixinConfigs.injectorsResolve(mx, SHIM_ENTITY, hierarchy()));
    }

    @Test
    void shadowFieldsMustExistOnTheShimClassOrHaveAnAccessor() {
        ClassNode mx = mixin("mod/mixin/S", "java/lang/Object", SHIM_ENTITY);
        FieldNode f = new FieldNode(ACC_PROTECTED, "isDead", "Z", null, null);
        f.visitAnnotation(SHADOW, true).visitEnd();
        mx.fields.add(f);
        FieldNode g = new FieldNode(ACC_PROTECTED, "posX", "D", null, null);
        g.visitAnnotation(SHADOW, true).visitEnd();
        mx.fields.add(g);
        Hierarchy h = hierarchy();
        assertTrue(LegacyMixinConfigs.shadowsExist(mx, SHIM_ENTITY, h), "isDead through the accessor, posX as a field");
        FieldNode missing = new FieldNode(ACC_PROTECTED, "nope", "I", null, null);
        missing.visitAnnotation(SHADOW, true).visitEnd();
        mx.fields.add(missing);
        assertFalse(LegacyMixinConfigs.shadowsExist(mx, SHIM_ENTITY, h));
    }

    @Test
    void shadowFieldAccessesMoveToTheVanillaClassAndTheDeclarationsGo() {
        ClassNode mx = mixin("mod/mixin/EntityMixin", "java/lang/Object", "net/minecraft/entity/Entity");
        FieldNode f = new FieldNode(ACC_PROTECTED, "isDead", "Z", null, null);
        f.visitAnnotation(SHADOW, true).visitEnd();
        mx.fields.add(f);
        MethodNode m = new MethodNode(ACC_PRIVATE, "check", "()Z", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, "mod/mixin/EntityMixin", "isDead", "Z");
        m.visitInsn(IRETURN);
        mx.methods.add(m);

        // a mixin on the jar's own class: its shadows stay (Mixin applies them normally)
        ClassNode own = plain("mod/Machine");
        ClassNode ownMixin = mixin("mod/mixin/OwnMixin", "java/lang/Object", "mod/Machine");
        FieldNode of = new FieldNode(ACC_PROTECTED, "energy", "I", null, null);
        of.visitAnnotation(SHADOW, true).visitEnd();
        ownMixin.fields.add(of);

        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(mx.name, bytes(mx));
        classes.put(own.name, bytes(own));
        classes.put(ownMixin.name, bytes(ownMixin));
        List<String> notes = LegacyMixinConfigs.retargetShadowFields(classes);
        assertEquals(1, notes.size());
        assertTrue(notes.get(0).contains("1 access(es)"), notes.get(0));

        ClassNode after = new ClassNode();
        new ClassReader(classes.get(mx.name)).accept(after, 0);
        assertTrue(after.fields.isEmpty(), "@Shadow declaration dropped");
        FieldInsnNode access = null;
        for (var insn : after.methods.get(0).instructions) if (insn instanceof FieldInsnNode fi) access = fi;
        assertNotNull(access);
        assertEquals("net/minecraft/entity/Entity", access.owner);
        assertEquals("isDead", access.name);

        ClassNode ownAfter = new ClassNode();
        new ClassReader(classes.get(ownMixin.name)).accept(ownAfter, 0);
        assertEquals(1, ownAfter.fields.size());
        assertNotNull(ownAfter.fields.get(0));
    }

    @Test
    void shadowFieldsOfAMixinSuperclassAreRetargetedInTheSubclass() {
        ClassNode base = mixin("mod/mixin/Base", "java/lang/Object", "net/minecraft/entity/Entity");
        FieldNode f = new FieldNode(ACC_PROTECTED, "motionX", "D", null, null);
        f.visitAnnotation(SHADOW, true).visitEnd();
        base.fields.add(f);
        ClassNode child = mixin("mod/mixin/Child", "mod/mixin/Base", "net/minecraft/entity/Entity");
        MethodNode m = new MethodNode(ACC_PRIVATE, "read", "()D", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, "mod/mixin/Child", "motionX", "D");
        m.visitInsn(DRETURN);
        child.methods.add(m);
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(base.name, bytes(base));
        classes.put(child.name, bytes(child));
        // javac names the subclass as the owner of an inherited shadow access
        List<String> notes = LegacyMixinConfigs.retargetShadowFields(classes);
        assertEquals(1, notes.size());
        ClassNode after = new ClassNode();
        new ClassReader(classes.get(child.name)).accept(after, 0);
        FieldInsnNode access = null;
        for (var insn : after.methods.get(0).instructions) if (insn instanceof FieldInsnNode fi) access = fi;
        assertNotNull(access);
        assertEquals("net/minecraft/entity/Entity", access.owner);
    }

    @Test
    void noMixinsMeansNoNotes() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("mod/Plain", bytes(plain("mod/Plain")));
        assertTrue(LegacyMixinConfigs.retargetShadowFields(classes).isEmpty());
    }
}
