package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A container, a slot or an item handler without a limit of its own took 64 of a kind in every version before item components; 1.21.1 says 99. */
class StackLimitRows1201Test implements Opcodes {
    private static final String[] SOURCES = {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"};
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/StackLimits1201";
    private static final String CONTAINER = "net/minecraft/world/Container", SIMPLE = "net/minecraft/world/SimpleContainer", SLOT = "net/minecraft/world/inventory/Slot";
    private static final String HANDLER = "net/neoforged/neoforge/items/IItemHandler", STACKS = "net/neoforged/neoforge/items/ItemStackHandler";
    private static final String SIZE = "getMaxStackSize", LIMIT = "getSlotLimit", OF_STACK = "(Lnet/minecraft/world/item/ItemStack;)I";

    private static ClassNode cls(String name, String sup, String... itfs) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = name;
        c.superName = sup;
        c.interfaces = new ArrayList<>(List.of(itfs));
        return c;
    }

    private static MethodNode find(ClassNode c, String name, String desc) {
        for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
        return out;
    }

    /** A method of a mod that calls {@code owner.name(desc)}, its own super method when {@code special}. */
    private static MethodNode calling(int op, String owner, String name, String desc) {
        boolean special = op == INVOKESPECIAL;
        String own = special ? desc : "(L" + owner + ";" + desc.substring(1);
        MethodNode m = new MethodNode(ACC_PUBLIC | (special ? 0 : ACC_STATIC), special ? name : "asks", own, null, null);
        int at = 0;
        if (special) m.visitVarInsn(ALOAD, at++);
        for (Type t : Type.getArgumentTypes(own)) m.visitVarInsn(t.getOpcode(ILOAD), at++);
        m.visitMethodInsn(op, owner, name, desc, op == INVOKEINTERFACE);
        m.visitInsn(IRETURN);
        m.maxStack = m.maxLocals = 3;
        return m;
    }

    private static void migrate(String source, ClassNode... classes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode c : classes) h.add(c);
        for (ClassNode c : classes) Mc1201Migration.apply(c, h, Mc1201Tables.forSource(source));
    }

    private static void asks(String source, int op, String owner, String name, String desc, String helper) {
        ClassNode c = cls("test/Asking", "java/lang/Object");
        MethodNode m = calling(op, owner, name, desc);
        c.methods.add(m);
        migrate(source, c);
        assertEquals(List.of(HELPER + "." + helper), calls(m), source + " " + owner);
    }

    @Test
    void aModsQuestionToTheGamesOwnGoesThroughTheHelper() {
        for (String source : SOURCES) {
            asks(source, INVOKEINTERFACE, CONTAINER, SIZE, "()I", "ofContainer(L" + CONTAINER + ";)I");
            asks(source, INVOKEVIRTUAL, SIMPLE, SIZE, "()I", "ofContainer(L" + CONTAINER + ";)I");
            asks(source, INVOKEVIRTUAL, SLOT, SIZE, "()I", "ofSlot(L" + SLOT + ";)I");
            asks(source, INVOKEVIRTUAL, SLOT, SIZE, OF_STACK, "ofSlot(L" + SLOT + ";Lnet/minecraft/world/item/ItemStack;)I");
            asks(source, INVOKEINTERFACE, HANDLER, LIMIT, "(I)I", "ofHandler(L" + HANDLER + ";I)I");
            asks(source, INVOKEVIRTUAL, STACKS, LIMIT, "(I)I", "ofHandler(L" + HANDLER + ";I)I");
        }
    }

    /** The call stays: through the helper it would ask the mod's own method again. */
    @Test
    void whatASuperCallAnswersIsTurnedBack() {
        for (String source : SOURCES) {
            for (String[] s : new String[][] {{SIMPLE, SIZE, "()I"}, {SLOT, SIZE, "()I"}, {SLOT, SIZE, OF_STACK}, {STACKS, LIMIT, "(I)I"}}) {
                ClassNode c = cls("test/Own", s[0]);
                MethodNode m = calling(INVOKESPECIAL, s[0], s[1], s[2]);
                c.methods.add(m);
                migrate(source, c);
                assertEquals(List.of(s[0] + "." + s[1] + s[2], HELPER + ".above(I)I"), calls(m), source + " " + s[0]);
            }
        }
    }

    /** The game asks these itself. */
    @Test
    void aModsContainerAndItemHandlerSaySixtyFour() {
        for (String source : SOURCES) {
            ClassNode box = cls("test/Box", "java/lang/Object", CONTAINER), grid = cls("test/Grid", SIMPLE);
            ClassNode chest = cls("test/Chest", "net/minecraft/world/level/block/entity/ChestBlockEntity"), stacks = cls("test/Stacks", STACKS);
            migrate(source, box, grid, chest, stacks);
            for (ClassNode c : List.of(box, grid, chest)) {
                MethodNode m = find(c, SIZE, "()I");
                assertNotNull(m, source + " " + c.name);
                assertEquals(List.of(HELPER + ".containerDefault(Ljava/lang/Object;)I"), calls(m));
            }
            MethodNode m = find(stacks, LIMIT, "(I)I");
            assertNotNull(m, source);
            assertEquals(List.of(HELPER + ".handlerDefault(Ljava/lang/Object;I)I"), calls(m));
        }
    }

    @Test
    void aLimitOfTheModsOwnIsKept() {
        ClassNode base = cls("test/Bowl", SIMPLE), child = cls("test/DeepBowl", "test/Bowl");
        MethodNode own = new MethodNode(ACC_PUBLIC, SIZE, "()I", null, null);
        own.visitIntInsn(BIPUSH, 99);
        own.visitInsn(IRETURN);
        base.methods.add(own);
        migrate("1.20.1", base, child);
        assertEquals(1, base.methods.size());
        assertEquals(List.of(), calls(own));
        assertNull(find(child, SIZE, "()I"));
    }
}
