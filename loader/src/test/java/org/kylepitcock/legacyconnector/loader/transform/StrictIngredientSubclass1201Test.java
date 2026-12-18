package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Former subclasses of Forge's StrictNBTIngredient and PartialNBTIngredient (now naming Ingredient) move onto their legacy parents; other Ingredient users stay. */
class StrictIngredientSubclass1201Test {
    private static ClassNode subclass(String name, String ctorDesc) {
        ClassNode n = new ClassNode();
        n.version = V17; n.access = ACC_PUBLIC; n.name = name; n.superName = StrictIngredientSubclass1201.INGREDIENT;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(I)V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new TypeInsnNode(NEW, "net/minecraft/world/item/ItemStack"));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, StrictIngredientSubclass1201.INGREDIENT, "<init>", ctorDesc, false));
        init.instructions.add(new InsnNode(RETURN));
        n.methods.add(init);
        MethodNode test = new MethodNode(ACC_PUBLIC, "test", "(Lnet/minecraft/world/item/ItemStack;)Z", null, null);
        test.instructions.add(new VarInsnNode(ALOAD, 0));
        test.instructions.add(new VarInsnNode(ALOAD, 1));
        test.instructions.add(new MethodInsnNode(INVOKESPECIAL, StrictIngredientSubclass1201.INGREDIENT, "test", "(Lnet/minecraft/world/item/ItemStack;)Z", false));
        test.instructions.add(new InsnNode(IRETURN));
        n.methods.add(test);
        return n;
    }

    @Test
    void aStrictSubclassGetsTheLegacyParentAndItsSuperCallsGoThere() {
        ClassNode circuit = subclass("m/CircuitIngredient", StrictIngredientSubclass1201.STACK_CTOR);
        ClassNode other = subclass("m/OtherIngredient", "(Ljava/util/stream/Stream;)V");

        assertEquals(1, StrictIngredientSubclass1201.apply(List.of(circuit, other)));

        assertEquals(StrictIngredientSubclass1201.LEGACY, circuit.superName);
        for (MethodNode m : circuit.methods) for (var in : m.instructions) {
            if (in instanceof MethodInsnNode mi && mi.getOpcode() == INVOKESPECIAL) assertEquals(StrictIngredientSubclass1201.LEGACY, mi.owner, m.name);
        }
        assertEquals(StrictIngredientSubclass1201.INGREDIENT, other.superName, "an ingredient subclass of another shape is left alone");
    }

    @Test
    void aStrictSubclassWhoseSuperCallTheCallTableRewroteStillMovesWithItsStack() {
        ClassNode circuit = new ClassNode();
        circuit.version = V17; circuit.access = ACC_PUBLIC; circuit.name = "m/CircuitIngredient"; circuit.superName = StrictIngredientSubclass1201.INGREDIENT;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(Lnet/minecraft/world/item/ItemStack;)V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKESTATIC, StrictIngredientSubclass1201.STRICT_CUSTOM_OWNER, "strictCustom",
                StrictIngredientSubclass1201.STRICT_CUSTOM_DESC, false));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, StrictIngredientSubclass1201.INGREDIENT, "<init>", StrictIngredientSubclass1201.CUSTOM_CTOR, false));
        init.instructions.add(new InsnNode(RETURN));
        circuit.methods.add(init);

        assertEquals(1, StrictIngredientSubclass1201.apply(List.of(circuit)));

        assertEquals(StrictIngredientSubclass1201.LEGACY, circuit.superName);
        List<String> calls = new java.util.ArrayList<>();
        for (var in : init.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.getOpcode() + " " + mi.owner + "." + mi.name + mi.desc);
        assertEquals(List.of(INVOKESPECIAL + " " + StrictIngredientSubclass1201.LEGACY + ".<init>" + StrictIngredientSubclass1201.STACK_CTOR), calls,
                "the stack goes to the legacy parent's own constructor");
    }

    @Test
    void aPartialNbtSubclassGetsItsOwnLegacyParent() {
        ClassNode nbt = subclass("m/NbtIngredient", StrictIngredientSubclass1201.PARTIAL_CTOR);

        assertEquals(1, StrictIngredientSubclass1201.apply(List.of(nbt)));

        assertEquals(StrictIngredientSubclass1201.LEGACY_PARTIAL, nbt.superName);
        for (MethodNode m : nbt.methods) for (var in : m.instructions) {
            if (in instanceof MethodInsnNode mi && mi.getOpcode() == INVOKESPECIAL) assertEquals(StrictIngredientSubclass1201.LEGACY_PARTIAL, mi.owner, m.name);
        }
    }
}
