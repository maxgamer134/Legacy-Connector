package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code toString} rows: up to 1.20.1 an item's {@code toString} was its registry path. A call on a receiver typed Object (a script engine's host
 * object) and {@code String.valueOf(Object)} go to the helper that answers that for items; calls on other classes are left alone, and a super call
 * in an item class goes to the helper that makes no virtual call (it would reach the override again).
 */
class ToStringRows1201Test implements Opcodes {
    private static final String ROUND = "org/kylebeep/legacyconnector/v1_20_1/migrate/RoundCompat";
    private static final String NAMES = "org/kylebeep/legacyconnector/v1_20_1/migrate/ObjectNames1201";

    private static MethodInsnNode migrate(String superName, String owner, String name, String desc, int opcode) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Caller";
        n.superName = superName;
        MethodNode m = new MethodNode(ACC_PUBLIC, "run", "(Ljava/lang/Object;)Ljava/lang/String;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, opcode == INVOKESPECIAL ? 0 : 1));
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.get());
        return (MethodInsnNode) m.instructions.getLast().getPrevious();
    }

    private static String target(MethodInsnNode call) {
        return call.owner + "." + call.name + call.desc;
    }

    @Test
    void objectToStringGoesToTheItemAwareHelper() {
        assertEquals(NAMES + ".objectName(Ljava/lang/Object;)Ljava/lang/String;",
                target(migrate("java/lang/Object", "java/lang/Object", "toString", "()Ljava/lang/String;", INVOKEVIRTUAL)));
    }

    @Test
    void stringValueOfGoesToTheItemAwareHelper() {
        assertEquals(NAMES + ".stringOf(Ljava/lang/Object;)Ljava/lang/String;",
                target(migrate("java/lang/Object", "java/lang/String", "valueOf", "(Ljava/lang/Object;)Ljava/lang/String;", INVOKESTATIC)));
    }

    @Test
    void toStringOfOtherClassesIsLeftAlone() {
        assertEquals("java/lang/StringBuilder.toString()Ljava/lang/String;",
                target(migrate("java/lang/Object", "java/lang/StringBuilder", "toString", "()Ljava/lang/String;", INVOKEVIRTUAL)));
        assertEquals("net/minecraft/world/level/block/Block.toString()Ljava/lang/String;",
                target(migrate("java/lang/Object", "net/minecraft/world/level/block/Block", "toString", "()Ljava/lang/String;", INVOKEVIRTUAL)));
    }

    @Test
    void superToStringOfAPlainClassIsLeftAlone() {
        assertEquals("java/lang/Object.toString()Ljava/lang/String;",
                target(migrate("java/lang/Object", "java/lang/Object", "toString", "()Ljava/lang/String;", INVOKESPECIAL)));
    }

    /** java.util builds a container's text from its elements' own {@code toString}, where no call is redirected. */
    @Test
    void theTextOfAContainerGoesToTheItemAwareHelper() {
        for (String owner : new String[] {"java/util/ArrayList", "java/util/LinkedHashMap", "java/util/Optional", "net/minecraft/core/NonNullList",
                "it/unimi/dsi/fastutil/objects/ObjectArrayList"}) {
            assertEquals(NAMES + ".objectName(Ljava/lang/Object;)Ljava/lang/String;",
                    target(migrate("java/lang/Object", owner, "toString", "()Ljava/lang/String;", INVOKEVIRTUAL)), owner);
        }
        assertEquals(true, Mc1201Migration.concatOfItems(concat("(Ljava/util/List;Ljava/lang/String;)Ljava/lang/String;")));
    }

    private static org.objectweb.asm.tree.InvokeDynamicInsnNode concat(String desc) {
        return new org.objectweb.asm.tree.InvokeDynamicInsnNode("makeConcatWithConstants", desc, new org.objectweb.asm.Handle(H_INVOKESTATIC,
                "java/lang/invoke/StringConcatFactory", "makeConcatWithConstants",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;",
                false), "\u0001\u0001");
    }

    @Test
    void stringConcatenationThatMayHoldAnItemGetsTheLayersBootstrap() {
        var ofItem = concat("(Lnet/minecraft/world/item/Item;I)Ljava/lang/String;");
        assertEquals(true, Mc1201Migration.concatOfItems(ofItem));
        assertEquals(NAMES, ofItem.bsm.getOwner());
        var ofObject = concat("(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/String;");
        assertEquals(true, Mc1201Migration.concatOfItems(ofObject));
        // strings, primitives and boxes cannot hold an item: Java's own bootstrap stays
        var plain = concat("(Ljava/lang/String;ILjava/lang/Integer;)Ljava/lang/String;");
        assertEquals(false, Mc1201Migration.concatOfItems(plain));
        assertEquals("java/lang/invoke/StringConcatFactory", plain.bsm.getOwner());
    }

    @Test
    void itemCallsGoToTheItemHelpers() {
        assertEquals(ROUND + ".itemName(Lnet/minecraft/world/item/Item;)Ljava/lang/String;",
                target(migrate("java/lang/Object", "net/minecraft/world/item/BlockItem", "toString", "()Ljava/lang/String;", INVOKEVIRTUAL)));
        // super.toString() in an item class that overrides toString: no virtual call back into the override
        assertEquals(ROUND + ".itemPath(Lnet/minecraft/world/item/Item;)Ljava/lang/String;",
                target(migrate("net/minecraft/world/item/Item", "net/minecraft/world/item/Item", "toString", "()Ljava/lang/String;", INVOKESPECIAL)));
    }

    /** 1.20.1's stack text was count and the item's path: a mod deduping results by it keeps one per item path. */
    @Test
    void stackToStringGoesToTheStackHelper() {
        assertEquals(ROUND + ".stackName(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;",
                target(migrate("java/lang/Object", "net/minecraft/world/item/ItemStack", "toString", "()Ljava/lang/String;", INVOKEVIRTUAL)));
    }
}
