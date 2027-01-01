package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The questions of {@link DamageKinds1192Pass} and the one about a horse's inventory, in a mod's jar through the whole translation. */
class DamageKindsChain1192Test implements Opcodes {
    private static byte[] mod(String source, String entity, String indirect, String container, String getEntity) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V1_8, ACC_PUBLIC | ACC_SUPER, "x/Mod", null, "java/lang/Object", null);
        for (String type : entity == null ? List.<String>of() : List.of(entity, indirect)) {
            for (int op : new int[] {INSTANCEOF, CHECKCAST}) {
                var m = w.visitMethod(ACC_PUBLIC | ACC_STATIC, "m" + op + (type.equals(entity) ? "e" : "i"), "(L" + source + ";)V", null, null);
                m.visitVarInsn(ALOAD, 0);
                m.visitTypeInsn(op, type);
                m.visitInsn(POP);
                m.visitInsn(RETURN);
                m.visitMaxs(1, 1);
            }
        }
        var a = w.visitMethod(ACC_PUBLIC | ACC_STATIC, "attacker", "(L" + source + ";)V", null, null);
        a.visitVarInsn(ALOAD, 0);
        a.visitMethodInsn(INVOKEVIRTUAL, source, getEntity, "()Lnet/minecraft/" + (source.contains("/util/") ? "" : "world/") + "entity/Entity;", false);
        a.visitInsn(POP);
        a.visitInsn(RETURN);
        a.visitMaxs(1, 1);
        for (String type : List.of(source, container)) {
            var m = w.visitMethod(ACC_PUBLIC | ACC_STATIC, type.equals(source) ? "plain" : "horse", "(Ljava/lang/Object;)Z", null, null);
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
            m.visitLdcInsn(Type.getObjectType(type));
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "equals", "(Ljava/lang/Object;)Z", false);
            m.visitInsn(IRETURN);
            m.visitMaxs(2, 1);
        }
        return w.toByteArray();
    }

    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_16_5", "V1_18_2", "V1_19_2", "V1_20_1"})
    void theQuestionsReachTheHelpers(LegacyVersion version, @TempDir Path dir) throws Exception {
        boolean mcp = version == LegacyVersion.V1_16_5, one = version == LegacyVersion.V1_20_1;
        String in = mcp ? "net/minecraft/util/" : "net/minecraft/world/damagesource/";
        Path input = dir.resolve("in.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry("x/Mod.class"));
            out.write(mod(in + "DamageSource", one ? null : in + "EntityDamageSource", one ? null : in + "IndirectEntityDamageSource",
                    mcp ? "net/minecraft/inventory/Inventory" : "net/minecraft/world/SimpleContainer", mcp ? "func_76346_g" : "m_7639_"));
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        legacy.sourceVersion = version;
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        t.useSourceOf(legacy);
        Path output = dir.resolve("out.jar");
        var result = t.transform(legacy, output, Map.of());
        ClassNode n = new ClassNode();
        try (var jar = new JarFile(output.toFile()); var is = jar.getInputStream(jar.getJarEntry("x/Mod.class"))) {
            new ClassReader(is.readAllBytes()).accept(n, 0);
        }
        var asked = new TreeSet<String>();
        for (var m : n.methods) {
            for (var i : m.instructions) {
                if (i instanceof MethodInsnNode c && c.getOpcode() == INVOKESTATIC) asked.add(m.name + " " + c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
            }
        }
        // 1.20.1 has one class of sources, as today
        var wanted = new TreeSet<>(List.of("horse HorseInventory1201.classOf"));
        if (!one) {
            wanted.addAll(List.of("plain DamageKinds1192.classOf", "attacker DamageKinds1192.getEntity", "m" + INSTANCEOF + "e DamageKinds1192.isEntity", "m" + INSTANCEOF + "i DamageKinds1192.isIndirect",
                    "m" + CHECKCAST + "e DamageKinds1192.asEntity", "m" + CHECKCAST + "i DamageKinds1192.asIndirect"));
        }
        assertEquals(wanted, asked, version + " " + result.notes);
    }
}
