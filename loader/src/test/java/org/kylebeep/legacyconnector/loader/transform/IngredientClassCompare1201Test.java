package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Only {@code getClass() == Ingredient.class} (and {@code equals}) asks for the custom part's class; a {@code getClass()} used as a key and then cast to
 * (a class-keyed map of ingredient handlers) keeps the object's own class, so the cast that follows agrees with it.
 */
class IngredientClassCompare1201Test {
    private static final Type INGREDIENT = Type.getObjectType(IngredientClassCompare1201.INGREDIENT);

    private static MethodInsnNode getClassCall() {
        return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
    }

    private static MethodNode method(String name, String desc, int maxStack, int maxLocals, AbstractInsnNode... code) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, null);
        for (AbstractInsnNode i : code) m.instructions.add(i);
        m.maxStack = maxStack;
        m.maxLocals = maxLocals;
        return m;
    }

    private static int helperCalls(MethodNode m) {
        int n = 0;
        for (AbstractInsnNode i : m.instructions)
            if (i instanceof MethodInsnNode c && c.owner.equals(IngredientClassCompare1201.HELPER) && c.name.equals("classOf")) n++;
        return n;
    }

    private static int plainGetClass(MethodNode m) {
        int n = 0;
        for (AbstractInsnNode i : m.instructions) if (IngredientClassCompare1201.isGetClass(i)) n++;
        return n;
    }

    @Test
    void onlyTheVanillaTestAsksForTheCustomPart() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.name = "m/Recipes";
        node.superName = "java/lang/Object";
        LabelNode other = new LabelNode();
        // static boolean isVanilla(Object o) { return o.getClass() == Ingredient.class; }
        MethodNode identity = method("isVanilla", "(Ljava/lang/Object;)Z", 2, 1,
                new VarInsnNode(Opcodes.ALOAD, 0), getClassCall(), new LdcInsnNode(INGREDIENT), new JumpInsnNode(Opcodes.IF_ACMPNE, other),
                new InsnNode(Opcodes.ICONST_1), new InsnNode(Opcodes.IRETURN), other, new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.IRETURN));
        // static boolean isVanillaEquals(Object o) { return Ingredient.class.equals(o.getClass()); }
        MethodNode equals = method("isVanillaEquals", "(Ljava/lang/Object;)Z", 2, 1,
                new LdcInsnNode(INGREDIENT), new VarInsnNode(Opcodes.ALOAD, 0), getClassCall(),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "equals", "(Ljava/lang/Object;)Z", false), new InsnNode(Opcodes.IRETURN));
        // static Object handle(Map handlers, Object o) { return handlers.get(o.getClass()); }  (the handler then casts to that class)
        MethodNode lookup = method("handle", "(Ljava/util/Map;Ljava/lang/Object;)Ljava/lang/Object;", 2, 2,
                new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1), getClassCall(),
                new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/Map", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", true), new InsnNode(Opcodes.ARETURN));
        // static Object castToOwnClass(Object o) { return o.getClass().cast(o); }
        MethodNode cast = method("castToOwnClass", "(Ljava/lang/Object;)Ljava/lang/Object;", 2, 1,
                new VarInsnNode(Opcodes.ALOAD, 0), getClassCall(), new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "cast", "(Ljava/lang/Object;)Ljava/lang/Object;", false),
                new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/Object"), new InsnNode(Opcodes.ARETURN));
        // static boolean sameClass(Object a, Object b) { return a.getClass() == b.getClass(); }  (no Ingredient constant: untouched)
        LabelNode differ = new LabelNode();
        MethodNode same = method("sameClass", "(Ljava/lang/Object;Ljava/lang/Object;)Z", 2, 2,
                new VarInsnNode(Opcodes.ALOAD, 0), getClassCall(), new VarInsnNode(Opcodes.ALOAD, 1), getClassCall(), new JumpInsnNode(Opcodes.IF_ACMPNE, differ),
                new InsnNode(Opcodes.ICONST_1), new InsnNode(Opcodes.IRETURN), differ, new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.IRETURN));
        node.methods.add(identity);
        node.methods.add(equals);
        node.methods.add(lookup);
        node.methods.add(cast);
        node.methods.add(same);

        assertEquals(2, IngredientClassCompare1201.apply(node));
        assertEquals(1, helperCalls(identity));
        assertEquals(0, plainGetClass(identity));
        assertEquals(1, helperCalls(equals));
        assertEquals(0, helperCalls(lookup), "a class used as a map key keeps the object's own class");
        assertEquals(1, plainGetClass(lookup));
        assertEquals(0, helperCalls(cast), "getClass() then a cast to it: the own class, so the cast holds");
        assertEquals(0, helperCalls(same));
    }

    /** malilib's InventoryOverlay holds the inventory as the interface and asks that for the class. */
    @Test
    void anObjectHeldAsAnInterfaceIsAskedToo() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.name = "m/Overlay";
        node.superName = "java/lang/Object";
        LabelNode other = new LabelNode();
        // static boolean isHorse(Container c) { return c.getClass() == SimpleContainer.class; }
        MethodNode horse = method("isHorse", "(Lnet/minecraft/world/Container;)Z", 2, 1, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKEINTERFACE, "net/minecraft/world/Container", "getClass", "()Ljava/lang/Class;", true),
                new LdcInsnNode(Type.getObjectType("net/minecraft/world/SimpleContainer")), new JumpInsnNode(Opcodes.IF_ACMPNE, other),
                new InsnNode(Opcodes.ICONST_1), new InsnNode(Opcodes.IRETURN), other, new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.IRETURN));
        node.methods.add(horse);
        assertEquals(1, ExactClassTests.apply(node, java.util.Set.of("net/minecraft/world/SimpleContainer"), IngredientClassCompare1201.HELPER));
        assertEquals(1, helperCalls(horse));
        assertEquals(0, plainGetClass(horse));
    }
}
