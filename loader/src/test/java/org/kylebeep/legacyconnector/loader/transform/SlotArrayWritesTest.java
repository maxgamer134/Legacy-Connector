package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code inventory.armorInventory[i] = stack} reaches the inventory; reads and other arrays stay as they are. */
class SlotArrayWritesTest implements Opcodes {
    private static final String INV = SlotArrayWrites.INVENTORY_1710;
    private static final String STACK = "Llegacyconnector/v1_7_10/net/minecraft/item/ItemStack;";

    /** m(InventoryPlayer inv, int i, ItemStack stack, ItemStack[] other) */
    private static MethodNode method(String returns, Object... code) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m", "(L" + INV + ";I" + STACK + "[" + STACK + ")" + returns, null, null);
        m.maxStack = 6;
        m.maxLocals = 6;
        for (Object o : code) m.instructions.add(o instanceof AbstractInsnNode n ? n : new InsnNode((Integer) o));
        return m;
    }

    private static AbstractInsnNode load(int var) {
        return new VarInsnNode(var == 1 ? ILOAD : ALOAD, var);
    }

    private static AbstractInsnNode read(String field) {
        return new MethodInsnNode(INVOKESTATIC, INV, "mcc$get$" + field, "(L" + INV + ";)[" + STACK, false);
    }

    private static int apply(MethodNode m) {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/Preview";
        c.superName = "java/lang/Object";
        c.methods.add(m);
        return SlotArrayWrites.apply(c);
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode c) out.add(c.name + (c.name.equals(SlotArrayWrites.STORE) ? c.desc : ""));
            else if (i.getOpcode() == AASTORE) out.add("aastore");
        }
        return out;
    }

    private static final String STORE = "mcc$storeSlot([" + STACK + "I" + STACK + ")V";

    @Test
    void directAssignment() {
        MethodNode m = method("V", load(0), read("armorInventory"), load(1), load(2), AASTORE, RETURN);
        assertEquals(1, apply(m));
        assertEquals(List.of("mcc$live$armorInventory", STORE), calls(m));
    }

    /** {@code if ((inv.armorInventory[i] = stack) != null)}: the value is kept under the array. */
    @Test
    void assignmentUsedAsValue() {
        MethodNode m = method(STACK, load(0), read("armorInventory"), load(1), load(2), DUP_X2, AASTORE, ARETURN);
        assertEquals(1, apply(m));
        assertEquals(List.of("mcc$live$armorInventory", STORE), calls(m));
    }

    @Test
    void assignmentThroughALocal() {
        MethodNode m = method("V", load(0), read("mainInventory"), new VarInsnNode(ASTORE, 4), load(4), load(1), ACONST_NULL, AASTORE, RETURN);
        assertEquals(1, apply(m));
        assertEquals(List.of("mcc$live$mainInventory", STORE), calls(m));
    }

    @Test
    void readsAndOtherArraysStay() {
        MethodNode m = method("V", load(0), read("mainInventory"), load(1), AALOAD, POP, load(3), load(1), load(2), AASTORE, RETURN);
        assertEquals(0, apply(m));
        assertEquals(List.of("mcc$get$mainInventory", "aastore"), calls(m));
    }

    private static AbstractInsnNode call(String owner, String name, String desc) {
        return new MethodInsnNode(INVOKESTATIC, owner, name, desc, false);
    }

    private static final String COPY = "(Ljava/lang/Object;ILjava/lang/Object;II)V";

    @Test
    void arraycopyIntoASlotArray() {
        MethodNode m = method("V", load(3), ICONST_0, load(0), read("armorInventory"), ICONST_0, ICONST_4,
                call("java/lang/System", "arraycopy", COPY), RETURN);
        assertEquals(1, apply(m));
        assertEquals(List.of("mcc$live$armorInventory", "mcc$arraycopy"), calls(m));
        assertEquals(INV, ((MethodInsnNode) m.instructions.get(6)).owner);
    }

    @Test
    void arraycopyOutOfASlotArrayStays() {
        MethodNode m = method("V", load(0), read("armorInventory"), ICONST_0, load(3), ICONST_0, ICONST_4,
                call("java/lang/System", "arraycopy", COPY), RETURN);
        assertEquals(0, apply(m));
        assertEquals(List.of("mcc$get$armorInventory", "arraycopy"), calls(m));
    }

    @Test
    void fillingASlotArray() {
        MethodNode m = method("V", load(0), read("mainInventory"), ACONST_NULL,
                call("java/util/Arrays", "fill", "([Ljava/lang/Object;Ljava/lang/Object;)V"), load(0), read("armorInventory"), ICONST_0, ICONST_2,
                ACONST_NULL, call("java/util/Arrays", "fill", "([Ljava/lang/Object;IILjava/lang/Object;)V"), RETURN);
        assertEquals(2, apply(m));
        assertEquals(List.of("mcc$live$mainInventory", "mcc$fill", "mcc$live$armorInventory", "mcc$fill"), calls(m));
    }

    @Test
    void theArraysOfThe1102Layer() {
        String inv = "legacyconnector/v1_12_2/net/minecraft/entity/player/InventoryPlayer", stack = "Llegacyconnector/v1_12_2/net/minecraft/item/ItemStack;";
        MethodNode m = method("V", ACONST_NULL, new MethodInsnNode(INVOKESTATIC, SlotArrayWrites.REDIRECTS_1102, "offHandInventory", "(L" + inv + ";)[" + stack, false),
                ICONST_0, ACONST_NULL, AASTORE, RETURN);
        assertEquals(1, apply(m));
        assertEquals(List.of("mcc$live$offHandInventory", "mcc$storeSlot([" + stack + "I" + stack + ")V"), calls(m));
    }

    @Test
    void theSlotsOfAnItemHandlerOfThe1102Layer() {
        String handler = "legacyconnector/v1_12_2/net/minecraftforge/items/ItemStackHandler", stack = "Llegacyconnector/v1_12_2/net/minecraft/item/ItemStack;";
        MethodNode m = method("V", ACONST_NULL, new MethodInsnNode(INVOKESTATIC, SlotArrayWrites.REDIRECTS_1102, "handlerStacks", "(L" + handler + ";)[" + stack, false),
                ICONST_0, ACONST_NULL, AASTORE, RETURN);
        assertEquals(1, apply(m));
        assertEquals(List.of("mcc$live$handlerStacks", "mcc$storeSlot([" + stack + "I" + stack + ")V"), calls(m));
    }

    @Test
    void theSlotsOfAFurnaceOfThe1102Layer() {
        String furnace = "legacyconnector/v1_12_2/net/minecraft/tileentity/TileEntityFurnace", stack = "Llegacyconnector/v1_12_2/net/minecraft/item/ItemStack;";
        MethodNode m = method("V", ACONST_NULL, new MethodInsnNode(INVOKESTATIC, SlotArrayWrites.REDIRECTS_1102, "furnaceStacks", "(L" + furnace + ";)[" + stack, false),
                ICONST_0, ACONST_NULL, AASTORE, RETURN);
        assertEquals(1, apply(m));
        assertEquals(List.of("mcc$live$furnaceStacks", "mcc$storeSlot([" + stack + "I" + stack + ")V"), calls(m));
    }
}
