package org.kylepitcock.legacyconnector.loader.transform;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mod class that extended Forge 1.20.1's {@code StrictNBTIngredient} or {@code PartialNBTIngredient}: both map onto 1.21.1's {@code Ingredient} (their
 * {@code of} calls go to native ingredients), which has neither {@code Ingredient(ItemStack)} nor {@code Ingredient(Set, CompoundTag)}, so constructing the
 * subclass failed (a circuit ingredient used by recipe generation on every world creation; a library's NBT ingredient read by the first data load).
 * Such a class, recognised after the renames by its super constructor call, extends {@code LegacyStrictNBTIngredient} or {@code LegacyPartialNBTIngredient}
 * instead, whose constructor and behaviour are 1.20.1's; its super calls go there too.
 */
final class StrictIngredientSubclass1201 {
    private StrictIngredientSubclass1201() {}

    static final String INGREDIENT = "net/minecraft/world/item/crafting/Ingredient";
    static final String LEGACY = "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/LegacyStrictNBTIngredient";
    static final String LEGACY_PARTIAL = "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/LegacyPartialNBTIngredient";
    static final String STACK_CTOR = "(Lnet/minecraft/world/item/ItemStack;)V";
    static final String PARTIAL_CTOR = "(Ljava/util/Set;Lnet/minecraft/nbt/CompoundTag;)V";

    /** The call-table form of {@code super(stack)} (mc-calls {@code Ingredient.<init>(ItemStack)}): the stack turned into a data component ingredient's part. */
    static final String STRICT_CUSTOM_OWNER = "org/kylepitcock/legacyconnector/v1_20_1/migrate/RoundCompat";
    static final String STRICT_CUSTOM_DESC = "(Lnet/minecraft/world/item/ItemStack;)Lnet/neoforged/neoforge/common/crafting/ICustomIngredient;";
    static final String CUSTOM_CTOR = "(Lnet/neoforged/neoforge/common/crafting/ICustomIngredient;)V";

    /** Returns the number of classes moved. */
    static int apply(List<ClassNode> nodes) {
        int moved = 0;
        for (ClassNode n : nodes) {
            if (!INGREDIENT.equals(n.superName)) continue;
            // the call table may already have rewritten super(stack) into super(strictCustom(stack)): the class still extended the strict NBT ingredient,
            // and as a data component ingredient its own reads of the stack field (answered through getItems) called its getItems again until the stack
            // overflowed (GTCEu's circuit ingredient, once its recipes were written in their own form). It moves like the plain form.
            boolean rewritten = restoreStackSuperCall(n);
            String parent = rewritten || callsConstructor(n, STACK_CTOR) ? LEGACY : callsConstructor(n, PARTIAL_CTOR) ? LEGACY_PARTIAL : null;
            if (parent == null) continue;
            n.superName = parent;
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.owner.equals(INGREDIENT)) mi.owner = parent;
                }
            }
            moved++;
        }
        return moved;
    }

    /**
     * Turns {@code super(RoundCompat.strictCustom(stack))} in the class's constructors back into {@code super(stack)} ({@code Ingredient(ItemStack)}, which
     * {@link #apply} then points at the legacy parent). True when one was found.
     */
    static boolean restoreStackSuperCall(ClassNode n) {
        boolean found = false;
        for (MethodNode m : n.methods) {
            if (!m.name.equals("<init>") || m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.equals(STRICT_CUSTOM_OWNER)
                        || !call.name.equals("strictCustom") || !call.desc.equals(STRICT_CUSTOM_DESC)) continue;
                AbstractInsnNode next = call.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                if (!(next instanceof MethodInsnNode sup) || sup.getOpcode() != Opcodes.INVOKESPECIAL || !sup.owner.equals(INGREDIENT)
                        || !sup.name.equals("<init>") || !sup.desc.equals(CUSTOM_CTOR)) continue;
                sup.desc = STACK_CTOR;
                AbstractInsnNode resume = call.getPrevious();
                m.instructions.remove(call);
                found = true;
                in = resume == null ? m.instructions.getFirst() : resume;
            }
        }
        return found;
    }

    private static boolean callsConstructor(ClassNode n, String desc) {
        for (MethodNode m : n.methods) {
            if (!m.name.equals("<init>") || m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.owner.equals(INGREDIENT) && mi.name.equals("<init>")
                        && mi.desc.equals(desc)) return true;
            }
        }
        return false;
    }
}
