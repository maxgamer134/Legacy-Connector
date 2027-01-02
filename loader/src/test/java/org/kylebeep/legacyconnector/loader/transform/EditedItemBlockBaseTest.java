package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;

/** A jar mod whose copy of ItemBlock ({@code vd}) puts block items 4096 below their blocks: its own block items ask for the game's 256. */
class EditedItemBlockBaseTest {
    private static byte[] type(String name, String of, int base, int op, boolean construct) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_4, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, of, null);
        w.visitField(0, "a", "I", null, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        if (construct) {
            m.visitVarInsn(Opcodes.ILOAD, 1);
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, of, "<init>", "(I)V", false);
        } else {
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, of, "<init>", "()V", false);
        }
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitIntInsn(Opcodes.SIPUSH, base);
        m.visitInsn(op);
        m.visitFieldInsn(Opcodes.PUTFIELD, name, "a", "I");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static Map<String, byte[]> jar(int base) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("vd", type("vd", "yr", base, Opcodes.IADD, false));
        classes.put("ItemOwnBlock", type("ItemOwnBlock", "vd", base, Opcodes.IADD, true));
        classes.put("ItemOther", type("ItemOther", "yr", base, Opcodes.IADD, true));
        return classes;
    }

    private static List<Integer> numbers(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        List<Integer> out = new ArrayList<>();
        for (var m : node.methods) for (var i : m.instructions) if (i instanceof IntInsnNode n) out.add(n.operand);
        return out;
    }

    private static List<String> apply(Map<String, byte[]> classes) {
        return EditedItemBlockBase.apply(classes, c -> c.equals("vd"), "vd"::equals, c -> null);
    }

    @Test
    void theBlockItemsSumIsTheGames() {
        var classes = jar(4096);
        assertEquals(1, apply(classes).size());
        assertEquals(List.of(256), numbers(classes.get("ItemOwnBlock")));
        assertEquals(List.of(4096), numbers(classes.get("ItemOther")));
    }

    @Test
    void anUnmovedJarIsLeftAlone() {
        var classes = jar(256);
        assertEquals(List.of(), apply(classes));
    }
}
