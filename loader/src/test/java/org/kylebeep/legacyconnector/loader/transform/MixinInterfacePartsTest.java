package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** {@link MixinInterfaceParts}: a mixin on a legacy API class that is not applied as a whole still adds its interfaces (Serene Seasons' {@code IBiomeMixin}). */
class MixinInterfacePartsTest implements Opcodes {
    private static final String M = "Lorg/spongepowered/asm/mixin/";
    private static final String BIOME = "legacyconnector/v1_7_10/net/minecraft/world/biome/BiomeGenBase";
    private static final String BASE = "legacyconnector/v1_7_10/net/minecraft/world/biome/BiomeBase";
    private static final String MIXIN = "mod/mixins/BiomeMixin", DUCK = "mod/asm/IBiome";

    private static AnnotationNode annotation(String desc, Object... values) {
        AnnotationNode a = new AnnotationNode(desc);
        if (values.length > 0) a.values = new ArrayList<>(List.of(values));
        return a;
    }

    private static ClassNode mixin(String... interfaces) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC | ACC_ABSTRACT;
        n.name = MIXIN;
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>(List.of(interfaces));
        n.invisibleAnnotations = new ArrayList<>(List.of(annotation(M + "Mixin;", "value", new ArrayList<>(List.of(Type.getObjectType(BIOME))))));
        MethodNode init = method(n, ACC_PUBLIC, "<init>", "()V", null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(RETURN);
        return n;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc, String annotation) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        if (annotation != null) m.visibleAnnotations = new ArrayList<>(List.of(annotation(annotation)));
        n.methods.add(m);
        return m;
    }

    /** A method with the body {@code return this.<callee>();}. */
    private static MethodNode calling(ClassNode n, String name, String annotation, String callee) {
        MethodNode m = method(n, ACC_PUBLIC, name, "()Z", annotation);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, MIXIN, callee, "()Z", false);
        m.visitInsn(IRETURN);
        return m;
    }

    private static ClassNode duck(String... methods) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE;
        n.name = DUCK;
        n.superName = "java/lang/Object";
        for (String m : methods) n.methods.add(new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, m, "()Z", null, null));
        return n;
    }

    private static Hierarchy hierarchy(LegacyVersion version, ClassNode... locals) {
        Map<String, ClassInfo> shim = new HashMap<>();
        shim.put("java/lang/Object", new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC));
        ClassInfo base = new ClassInfo(BASE, "java/lang/Object", List.of(), ACC_PUBLIC);
        base.methods.put("inherited()Z", ACC_PUBLIC);
        shim.put(BASE, base);
        ClassInfo biome = new ClassInfo(BIOME, BASE, List.of(), ACC_PUBLIC);
        biome.methods.put("isHighHumidity()Z", ACC_PUBLIC);
        biome.methods.put("getEnableSnow()Z", ACC_PUBLIC);
        biome.fields.put("enableRain:Z", ACC_PROTECTED);
        shim.put(BIOME, biome);
        Hierarchy h = new Hierarchy(new ShimIndex(shim), null, Map.of(), version);
        for (ClassNode l : locals) h.addLocal(ClassInfo.of(l));
        return h;
    }

    @Test
    void aMethodTheModLeftWithoutCodeDoesNotCostTheInterface() {
        ClassNode duck = duck("mod$timer", "mod$neverWritten"), mixin = mixin(DUCK);
        MethodNode timer = method(mixin, ACC_PUBLIC, "mod$timer", "()Z", null);
        timer.visitInsn(ICONST_1);
        timer.visitInsn(IRETURN);
        assertTrue(MixinInterfaceParts.reduce(mixin, hierarchy(LegacyVersion.V1_7_10, duck, mixin)));
        assertEquals(List.of(DUCK), mixin.interfaces);
        assertEquals(new TreeSet<>(List.of("<init>", "mod$timer")), methods(mixin));
        // a name the game may have: the API class lacks it, so the interface would be a lie
        ClassNode other = duck("mod$timer", "gameMethod"), second = mixin(DUCK);
        assertFalse(MixinInterfaceParts.reduce(second, hierarchy(LegacyVersion.V1_7_10, other, second)));
    }

    @Test
    void anOverrideThatRunsTheInheritedCodeStays() {
        ClassNode duck = duck("mod$timer"), mixin = mixin(DUCK);
        mixin.superName = BASE;
        MethodNode timer = method(mixin, ACC_PUBLIC, "mod$timer", "()Z", null);
        timer.visitInsn(ICONST_1);
        timer.visitInsn(IRETURN);
        MethodNode inherited = method(mixin, ACC_PUBLIC, "inherited", "()Z", null);
        inherited.visitVarInsn(ALOAD, 0);
        inherited.visitMethodInsn(INVOKESPECIAL, BASE, "inherited", "()Z", false);
        inherited.visitInsn(IRETURN);
        assertTrue(MixinInterfaceParts.reduce(mixin, hierarchy(LegacyVersion.V1_7_10, duck, mixin)));
        assertTrue(methods(mixin).contains("inherited"));
        // one that does not run it changes the game: left out, as the other changes are
        ClassNode second = mixin(DUCK);
        second.superName = BASE;
        MethodNode own = method(second, ACC_PUBLIC, "mod$timer", "()Z", null);
        own.visitInsn(ICONST_1);
        own.visitInsn(IRETURN);
        MethodNode replaced = method(second, ACC_PUBLIC, "inherited", "()Z", null);
        replaced.visitInsn(ICONST_0);
        replaced.visitInsn(IRETURN);
        assertTrue(MixinInterfaceParts.reduce(second, hierarchy(LegacyVersion.V1_7_10, duck, second)));
        assertFalse(methods(second).contains("inherited"));
    }

    private static TreeSet<String> methods(ClassNode n) {
        TreeSet<String> out = new TreeSet<>();
        for (MethodNode m : n.methods) out.add(m.name);
        return out;
    }

    private static List<String> apply(LegacyVersion version, Map<String, byte[]> files, ClassNode... classes) {
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        jar.version = version;
        files.put("mixins.m.json", "{\"package\":\"mod.mixins\",\"mixins\":[\"BiomeMixin\"]}".getBytes(StandardCharsets.UTF_8));
        Map<String, ClassNode> nodes = new HashMap<>();
        for (ClassNode c : classes) nodes.put(c.name, c);
        List<String> notes = LegacyMixinConfigs.apply(jar, files, nodes, hierarchy(version, classes));
        assertEquals(notes.toString().contains("only the interfaces"), !jar.mixinConfigResources.isEmpty(), notes.toString());
        return jar.mixinConfigResources;
    }

    /** The shape of the reported mixin: overwrites with the old behaviour behind the mod's own interface. */
    private static ClassNode seasons() {
        ClassNode n = mixin(DUCK);
        n.fields.add(new FieldNode(ACC_PUBLIC, "enableRain", "Z", null, null));
        n.fields.get(0).visibleAnnotations = new ArrayList<>(List.of(annotation(M + "Shadow;")));
        method(n, ACC_PUBLIC | ACC_ABSTRACT, "isHighHumidity", "()Z", M + "Shadow;");
        calling(n, "getEnableSnowOld", null, "isHighHumidity");
        MethodNode rain = method(n, ACC_PUBLIC, "canRainOld", "()Z", null);
        rain.visitVarInsn(ALOAD, 0);
        rain.visitFieldInsn(GETFIELD, MIXIN, "enableRain", "Z");
        rain.visitInsn(IRETURN);
        calling(n, "getEnableSnow", M + "Overwrite;", "getEnableSnowOld");
        return n;
    }

    @Test
    void theInterfaceOfA1710MixinOnAnApiClassIsAppliedWithoutItsOverwrites() {
        ClassNode n = seasons();
        Map<String, byte[]> files = new HashMap<>();
        List<String> configs = apply(LegacyVersion.V1_7_10, files, n, duck("getEnableSnowOld", "canRainOld"));
        assertEquals(1, configs.size());
        assertTrue(new String(files.get(configs.get(0)), StandardCharsets.UTF_8).contains("BiomeMixin"));
        assertEquals(List.of(DUCK), n.interfaces);
        assertEquals(new TreeSet<>(List.of("<init>", "canRainOld", "getEnableSnowOld")), methods(n));
        assertTrue(n.fields.isEmpty());
        for (MethodNode m : n.methods) {
            for (var insn : m.instructions) {
                // no shadow is left for Mixin to look up: the target's members are named on the target
                if (insn instanceof MethodInsnNode call && call.name.equals("isHighHumidity")) assertEquals(BIOME, call.owner);
                if (insn instanceof FieldInsnNode f) assertEquals(BIOME, f.owner);
            }
        }
    }

    @Test
    void anInjectorWithoutItsPlaceDoesNotCostTheInterface() {
        ClassNode n = mixin(DUCK);
        calling(n, "marked", null, "helper");
        method(n, ACC_PRIVATE, "helper", "()Z", null).visitInsn(ICONST_1);
        MethodNode inject = method(n, ACC_PRIVATE, "onTick", "()V", null);
        inject.visibleAnnotations = new ArrayList<>(List.of(annotation(M + "injection/Inject;", "method", new ArrayList<>(List.of("goneInTheShim")))));
        assertEquals(1, apply(LegacyVersion.V1_12_2, new HashMap<>(), n, duck("marked")).size());
        assertEquals(new TreeSet<>(List.of("<init>", "helper", "marked")), methods(n));
    }

    @Test
    void aMixinThatFitsKeepsItsChangesIn1122() {
        ClassNode n = seasons();
        n.fields.clear();
        n.methods.removeIf(m -> m.name.equals("canRainOld"));
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        Map<String, byte[]> files = new HashMap<>(Map.of("m.json", "{\"package\":\"mod.mixins\",\"mixins\":[\"BiomeMixin\"]}".getBytes(StandardCharsets.UTF_8)));
        ClassNode duck = duck("getEnableSnowOld");
        LegacyMixinConfigs.apply(jar, files, Map.of(n.name, n, duck.name, duck), hierarchy(LegacyVersion.V1_12_2, n, duck));
        assertEquals(1, jar.mixinConfigResources.size());
        assertTrue(methods(n).contains("getEnableSnow"));
    }

    @Test
    void aMethodTheApiClassHasIsNeverReplaced() {
        ClassNode n = mixin(DUCK);
        calling(n, "getEnableSnow", null, "isHighHumidity");
        Hierarchy h = hierarchy(LegacyVersion.V1_7_10, n, duck("getEnableSnow", "inherited"));
        assertTrue(MixinInterfaceParts.reduce(n, h));
        assertEquals(new TreeSet<>(List.of("<init>")), methods(n));
        assertEquals(List.of(DUCK), n.interfaces);
    }

    /** GTNHLib's pack mixins: the method behind the interface calls one the interface has code for, through the mixin's own type. */
    @Test
    void aMethodWithCodeOfTheInterfaceIsThereWithIt() {
        ClassNode n = mixin(DUCK);
        calling(n, "marked", null, "withCode");
        ClassNode duck = duck("marked"), above = duck();
        above.name = "mod/asm/IAbove";
        duck.interfaces = new ArrayList<>(List.of(above.name));
        method(above, ACC_PUBLIC, "withCode", "()Z", null).visitInsn(ICONST_1);
        assertTrue(MixinInterfaceParts.reduce(n, hierarchy(LegacyVersion.V1_7_10, n, duck, above)));
        assertEquals(new TreeSet<>(List.of("<init>", "marked")), methods(n));
        // nobody has code for it: the call would find nothing
        ClassNode without = mixin(DUCK);
        calling(without, "marked", null, "withCode");
        above.methods.get(0).access |= ACC_ABSTRACT;
        assertFalse(MixinInterfaceParts.reduce(without, hierarchy(LegacyVersion.V1_7_10, without, duck, above)));
    }

    @Test
    void anInterfaceThatCannotBeImplementedIsLeftOutAndTheClassStaysAsItWas() {
        ClassNode n = mixin(DUCK);
        calling(n, "marked", null, "goneInTheShim");
        method(n, ACC_PUBLIC | ACC_ABSTRACT, "goneInTheShim", "()Z", M + "Shadow;");
        assertFalse(MixinInterfaceParts.reduce(n, hierarchy(LegacyVersion.V1_7_10, n, duck("marked"))));
        assertEquals(new TreeSet<>(List.of("<init>", "goneInTheShim", "marked")), methods(n));
        // a method nobody implements
        assertFalse(MixinInterfaceParts.reduce(n, hierarchy(LegacyVersion.V1_7_10, n, duck("nowhere"))));
        // a mixin without an interface of its own has nothing to add
        ClassNode plain = mixin();
        calling(plain, "getEnableSnow", M + "Overwrite;", "isHighHumidity");
        assertTrue(apply(LegacyVersion.V1_7_10, new HashMap<>(), plain).isEmpty());
    }

    /** Through the whole translation: the class file in the translated jar is the reduced one, not the one written before the configs are read. */
    @Test
    void theTranslatedJarHoldsTheReducedClass(@TempDir(cleanup = CleanupMode.NEVER) Path dir) throws Exception {
        String legacy = "net/minecraft/world/biome/BiomeGenBase";
        ClassNode n = seasons();
        n.invisibleAnnotations = new ArrayList<>(List.of(annotation(M + "Mixin;", "value", new ArrayList<>(List.of(Type.getObjectType(legacy))))));
        Path in = dir.resolve("seasons.jar"), out = dir.resolve("out.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(in))) {
            for (ClassNode c : List.of(n, duck("getEnableSnowOld", "canRainOld"))) {
                ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                c.accept(w);
                jar.putNextEntry(new JarEntry(c.name + ".class"));
                jar.write(w.toByteArray());
            }
            jar.putNextEntry(new JarEntry("mixins.m.json"));
            jar.write("{\"package\":\"mod.mixins\",\"mixins\":[\"BiomeMixin\"]}".getBytes(StandardCharsets.UTF_8));
        }
        LegacyJar jar = new LegacyJar(in);
        jar.version = LegacyVersion.V1_7_10;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = "seasons";
        mod.name = "Seasons";
        mod.version = "1";
        mod.mainClass = "mod/Main";
        jar.mods.add(mod);
        new LegacyJarTransformer(hierarchy(LegacyVersion.V1_7_10).shim(), getClass().getClassLoader()).transform(jar, out, Map.of());
        try (JarFile translated = new JarFile(out.toFile())) {
            assertEquals(1, jar.mixinConfigResources.size());
            ClassNode node = new ClassNode();
            new ClassReader(translated.getInputStream(translated.getJarEntry(MIXIN + ".class"))).accept(node, 0);
            assertEquals(new TreeSet<>(List.of("<init>", "canRainOld", "getEnableSnowOld")), methods(node));
            assertEquals(List.of(DUCK), node.interfaces);
        }
    }
}
