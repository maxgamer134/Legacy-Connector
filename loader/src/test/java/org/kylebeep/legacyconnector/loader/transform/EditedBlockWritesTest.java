package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** ShockAhPI's edit of World ({@code ry} in 1.0): both setBlock methods ask who takes the write, which number instead, and tell it afterwards. */
class EditedBlockWritesTest {
    private static final Set<String> GAME = Set.of("ry", "zx");

    private static Map<String, byte[]> jar(String... told) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_4, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "ry", null, "java/lang/Object", null);
        for (String desc : new String[] {"(IIII)Z", "(IIIII)Z"}) {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "d", desc, null, null);
            m.visitCode();
            write(m);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "SAPI$BlockSet", "getIntercept", "(Lry;IIII)LIBlockSet;", false);
            m.visitVarInsn(Opcodes.ASTORE, 6);
            for (String t : told) {
                m.visitVarInsn(Opcodes.ALOAD, 6);
                write(m);
                m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "IBlockSet", t.substring(0, t.indexOf('(')), t.substring(t.indexOf('(')), true);
                if (t.endsWith("I")) m.visitVarInsn(Opcodes.ISTORE, 4);
            }
            m.visitInsn(Opcodes.ICONST_1);
            m.visitInsn(Opcodes.IRETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        w.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("ry", w.toByteArray());
        ClassWriter mod = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        mod.visit(Opcodes.V1_4, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "mod_SAPI", null, "BaseMod", null);
        MethodVisitor m = mod.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "BaseMod", "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        mod.visitEnd();
        classes.put("mod_SAPI", mod.toByteArray());
        return classes;
    }

    private static void write(MethodVisitor m) {
        m.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 1; i <= 4; i++) m.visitVarInsn(Opcodes.ILOAD, i);
    }

    private static List<String> calls(byte[] cls, String method) {
        ClassNode node = new ClassNode();
        new ClassReader(cls).accept(node, 0);
        List<String> out = new ArrayList<>();
        for (var m : node.methods) if (m.name.equals(method)) for (var i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
        return out;
    }

    @Test
    void theThreeCallsBecomeAHook() {
        var classes = jar("iBlockGet(Lry;IIII)I", "iAfterIntercept(Lry;IIII)V");
        assertEquals(List.of("Took over the block hook this jar wrote into Minecraft's own World: SAPI$BlockSet.getIntercept"), EditedBlockWrites.apply(classes, GAME::contains));
        byte[] holder = classes.get("EditedBlockWrites_mod_SAPI");
        assertEquals(List.of("SAPI$BlockSet.getIntercept(Lry;IIII)LIBlockSet;"), calls(holder, "find"));
        assertEquals(List.of("IBlockSet.iBlockGet(Lry;IIII)I"), calls(holder, "replace"));
        assertEquals(List.of("IBlockSet.iAfterIntercept(Lry;IIII)V"), calls(holder, "after"));
        assertEquals("org/kylebeep/legacyconnector/v1_6_4/bridge/BlockWriteHooks.register(Lorg/kylebeep/legacyconnector/v1_6_4/bridge/BlockWriteHooks$Hook;)V", calls(holder, "enter").get(1));
        assertEquals(List.of("BaseMod.<init>()V", "EditedBlockWrites_mod_SAPI.enter()V"), calls(classes.get("mod_SAPI"), "<init>"));
        // the class is one the virtual machine takes
        new org.objectweb.asm.ClassReader(holder).accept(new org.objectweb.asm.util.CheckClassAdapter(new ClassNode(), false), 0);
    }

    @Test
    void aHookThatIsNeverToldIsTakenToo() {
        var classes = jar("iBlockGet(Lry;IIII)I");
        EditedBlockWrites.apply(classes, GAME::contains);
        assertEquals(List.of(), calls(classes.get("EditedBlockWrites_mod_SAPI"), "after"));
    }

    @Test
    void anotherShapeIsReported() {
        var classes = jar("iBlockGet(Lry;IIII)I", "iAfterIntercept(Lry;IIII)V", "again(Lry;IIII)V");
        assertEquals(List.of("Block hooks in a modified Minecraft class of this jar that could not be taken over: SAPI$BlockSet.getIntercept"), EditedBlockWrites.apply(classes, GAME::contains));
        assertNull(classes.get("EditedBlockWrites_mod_SAPI"));
        assertEquals(List.of("BaseMod.<init>()V"), calls(classes.get("mod_SAPI"), "<init>"));
    }
}
