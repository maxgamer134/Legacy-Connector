package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The instructions are those of IC2 1.4.7's own StackUtil.putInInventory: local 1 is the source, 3 the slot, 4 the moved amount. */
class StackCopiesTest {
    private static final String STACK = StackCopies.STACK;

    private static MethodNode method() {
        return new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "put", "()V", null, null);
    }

    private static int run(MethodNode m) {
        ClassNode node = new ClassNode();
        node.name = "mod/StackUtil";
        node.methods.add(m);
        return StackCopies.apply(node);
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.name);
        return out;
    }

    private static void copy(MethodNode m, int item, int damage) {
        m.visitTypeInsn(Opcodes.NEW, STACK);
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ALOAD, item);
        m.visitFieldInsn(Opcodes.GETFIELD, STACK, "itemID", "I");
        m.visitVarInsn(Opcodes.ILOAD, 4);
        m.visitVarInsn(Opcodes.ALOAD, damage);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, STACK, "getItemDamage", "()I", false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, STACK, "<init>", "(III)V", false);
    }

    private static void compare(MethodNode m, int slot, int source) {
        m.visitVarInsn(Opcodes.ALOAD, slot);
        m.visitVarInsn(Opcodes.ALOAD, source);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, STACK, "isItemEqual", "(L" + STACK + ";)Z", false);
    }

    private static void resize(MethodNode m, int stack, int op) {
        m.visitVarInsn(Opcodes.ALOAD, stack);
        m.visitInsn(Opcodes.DUP);
        m.visitFieldInsn(Opcodes.GETFIELD, STACK, "stackSize", "I");
        m.visitVarInsn(Opcodes.ILOAD, 4);
        m.visitInsn(op);
        m.visitFieldInsn(Opcodes.PUTFIELD, STACK, "stackSize", "I");
    }

    @Test
    void aMachineAskingABlockForItsDropsIsSentThroughTheCheckForTheVariant() {
        String world = "Llegacyconnector/v1_7_10/net/minecraft/world/World;";
        String drops = "(" + world + "IIIII)Ljava/util/ArrayList;";
        MethodNode m = method();
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, StackCopies.BLOCK, "getDrops", drops, false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "mod/OreBlock", "getDrops", drops, false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "mod/Table", "getDrops", drops, false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, StackCopies.BLOCK, "getDrops", drops, false);
        ClassNode node = new ClassNode();
        node.name = "mod/Miner";
        node.methods.add(m);
        assertEquals(2, StackCopies.drops(node, "mod/OreBlock"::equals));
        assertEquals(List.of("mcc$dropsAt", "mcc$dropsAt", "getDrops", "getDrops"), calls(m));
    }

    @Test
    void aStackBuiltFromAnothersItemAndDamageKeepsItsForm() {
        MethodNode m = method();
        copy(m, 1, 1);
        assertEquals(1, run(m));
        assertEquals(List.of("getItemDamage", "<init>", "mcc$sameForm"), calls(m));
        assertEquals(1, ((VarInsnNode) m.instructions.getLast().getPrevious()).var);
    }

    @Test
    void aStackBuiltFromTwoOthersIsLeftAlone() {
        MethodNode m = method();
        copy(m, 1, 3);
        assertEquals(0, run(m));
    }

    @Test
    void aComparisonBeforeAddingToTheSlotIsAMerge() {
        MethodNode m = method();
        compare(m, 3, 1);
        resize(m, 3, Opcodes.IADD);
        resize(m, 1, Opcodes.ISUB);
        assertEquals(1, run(m));
        assertEquals(List.of("mcc$mergesWith"), calls(m));
    }

    @Test
    void aComparisonBeforeTakingFromTheSlotIsNot() {
        MethodNode m = method();
        compare(m, 3, 1);
        resize(m, 3, Opcodes.ISUB);
        assertEquals(0, run(m));
        assertEquals(List.of("isItemEqual"), calls(m));
    }
}
