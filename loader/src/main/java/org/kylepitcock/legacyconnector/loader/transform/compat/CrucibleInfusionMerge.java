package org.kylepitcock.legacyconnector.loader.transform.compat;

import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * MOD-SPECIFIC (Thaumcraft 6 for 1.12.2 next to Thaumcraft 4 for 1.7.10; keyed by class names, easy to remove). Both versions' crucibles
 * work the same way (dissolved items give aspects, a catalyst thrown in takes the aspects a recipe asks for), so the newer crucible is the
 * one kept and it also makes the older version's recipes: in TC6's {@code TileCrucible} the call
 * {@code ThaumcraftCraftingManager.findMatchingCrucibleRecipe(player, aspects, item)} goes through the hook
 * ({@code compat/thaumcraft/Tc4CrucibleInTc6}), which returns TC6's own recipe first and else TC4's, with TC4's research check.
 *
 * <p>Infusion changed (TC6 added stabilizers and its own instability rules), so TC6's matrix is kept and runs TC4's infusion recipes its
 * own way: in {@code TileInfusionMatrix} the call {@code findMatchingInfusionRecipe(components, central, player)} also goes through the
 * hook, which returns TC6's recipe first and else TC4's as a TC6 infusion (TC4's essentia and instability, TC6's process).
 */
public final class CrucibleInfusionMerge {
    public static final String NOTE = "The crucible and the infusion matrix also make Thaumcraft 4's crucible and infusion recipes";
    private static final String HOOK = "org/kylepitcock/legacyconnector/compat/thaumcraft/Tc4CrucibleInTc6";
    private static final String CRUCIBLE = "thaumcraft/common/tiles/crafting/TileCrucible";
    private static final String MATRIX = "thaumcraft/common/tiles/crafting/TileInfusionMatrix";
    private static final String MANAGER = "thaumcraft/common/lib/crafting/ThaumcraftCraftingManager";

    private CrucibleInfusionMerge() {}

    public static int apply(ClassNode node, LegacyVersion version) {
        if (version != LegacyVersion.V1_12_2) return 0;
        boolean crucible = node.name.endsWith(CRUCIBLE);
        if (!crucible && !node.name.endsWith(MATRIX)) return 0;
        String target = crucible ? "findMatchingCrucibleRecipe" : "findMatchingInfusionRecipe";
        int changed = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.endsWith(MANAGER)
                        || !call.name.equals(target) || Type.getArgumentTypes(call.desc).length != 3) continue;
                InsnList replace = new InsnList();
                replace.add(new LdcInsnNode(Type.getObjectType(call.owner)));
                replace.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, crucible ? "find" : "infusion",
                        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Class;)Ljava/lang/Object;", false));
                replace.add(new TypeInsnNode(Opcodes.CHECKCAST, Type.getReturnType(call.desc).getInternalName()));
                m.instructions.insertBefore(call, replace);
                m.instructions.remove(call);
                m.maxStack += 1;
                changed++;
            }
        }
        return changed;
    }
}
