package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code getDropRule(context, source, looting, recentlyHit[, stack])} of a mod's curio: Curios 5 handed over the drops event's looting level, Curios 9 a
 * constant 0. The method works that number out first; another number, which only a mod's own call gives, stays.
 */
final class CurioDropRules1201 {
    private CurioDropRules1201() {}

    private static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/CuriosCompat";
    private static final String GIVEN = "Ltop/theillusivec4/curios/api/SlotContext;Lnet/minecraft/world/damagesource/DamageSource;I";
    private static final String RULE = ")Ltop/theillusivec4/curios/api/type/capability/ICurio$DropRule;";
    private static final Set<String> DESCRIPTORS = Set.of("(" + GIVEN + "Z" + RULE, "(" + GIVEN + "ZLnet/minecraft/world/item/ItemStack;" + RULE);

    static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("getDropRule") || !DESCRIPTORS.contains(m.desc) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            InsnList first = new InsnList();
            first.add(new VarInsnNode(Opcodes.ALOAD, 1));
            first.add(new VarInsnNode(Opcodes.ALOAD, 2));
            first.add(new VarInsnNode(Opcodes.ILOAD, 3));
            first.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "ruleLooting", "(" + GIVEN + ")I", false));
            first.add(new VarInsnNode(Opcodes.ISTORE, 3));
            m.instructions.insert(first);
            m.maxStack = Math.max(m.maxStack, 3);
            changed++;
        }
        return changed;
    }
}
