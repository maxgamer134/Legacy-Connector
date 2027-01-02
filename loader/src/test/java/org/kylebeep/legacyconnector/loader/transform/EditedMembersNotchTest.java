package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A 1.4.7 to 1.6.4 jar mod's copies of obfuscated game classes: what it added to them is used, what Forge added is not taken for its own. */
class EditedMembersNotchTest {
    /** A class returning 3 from each of {@code methods}, compiled from {@code source}. */
    private static byte[] copy(String name, String source, String... methods) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        w.visitSource(source, null);
        for (String method : methods) {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, method, "()I", null, null);
            m.visitCode();
            m.visitInsn(Opcodes.ICONST_3);
            m.visitInsn(Opcodes.IRETURN);
            m.visitMaxs(0, 0);
        }
        w.visitEnd();
        return w.toByteArray();
    }

    private static byte[] caller(String owner, String method) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "mymod/User", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "use", "(L" + owner + ";)I", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, method, "()I", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        return w.toByteArray();
    }

    private static MethodInsnNode call(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof MethodInsnNode c) return c;
            }
        }
        throw new AssertionError("no call");
    }

    @Test
    void addedMethodOfAnEditedClassRunsThroughASubclass() {
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_4_7}) {
            Map<String, byte[]> classes = new LinkedHashMap<>();
            classes.put("md", copy("md", "EntityLiving.java", "getSanity", "isBlockReplaceable"));
            // qx is the player, a subclass of md in the game; the mod did not edit it
            classes.put("mymod/User", caller("qx", "getSanity"));
            var notes = LegacyJarTransformer.editedMembers(classes, version, null);
            assertTrue(!notes.isEmpty());
            MethodInsnNode c = call(classes.get("mymod/User"));
            assertEquals(Opcodes.INVOKESTATIC, c.getOpcode());
            assertEquals("EditedMembers_md", c.owner);
        }
    }

    @Test
    void anAddedFieldIsKeptUnderTheGamesNameOfItsClass() {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "md", null, "java/lang/Object", null);
        w.visitSource("EntityLiving.java", null);
        w.visitField(Opcodes.ACC_PUBLIC, "sanity", "I", null, null);
        w.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("md", w.toByteArray());
        ClassWriter mod = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        mod.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "mymod/User", null, "java/lang/Object", null);
        MethodVisitor m = mod.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "use", "(Lqx;)I", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, "qx", "sanity", "I");
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        mod.visitEnd();
        classes.put("mymod/User", mod.toByteArray());
        LegacyJarTransformer.editedMembers(classes, LegacyVersion.V1_4_7, null);
        ClassNode node = new ClassNode();
        new ClassReader(classes.get("mymod/User")).accept(node, 0);
        java.util.List<Object> constants = new java.util.ArrayList<>();
        for (AbstractInsnNode i : node.methods.get(0).instructions) if (i instanceof org.objectweb.asm.tree.LdcInsnNode l) constants.add(l.cst);
        assertEquals(java.util.List.of("EntityLiving.sanity"), constants);
    }

    @Test
    void aForgeMethodTheForwardTablesNameIsTheGames() {
        assertTrue(Notch125To147.provided(null, "net/minecraft/src/Block", "isBlockReplaceable"));
    }

    @Test
    void aModsOwnClassWithTheLettersOfAGameClassIsLeftAlone() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("md", copy("md", "MyThing.java", "getSanity"));
        classes.put("mymod/User", caller("md", "getSanity"));
        assertTrue(LegacyJarTransformer.editedMembers(classes, LegacyVersion.V1_4_7, null).isEmpty());
        assertEquals("md", call(classes.get("mymod/User")).owner);
    }
}
