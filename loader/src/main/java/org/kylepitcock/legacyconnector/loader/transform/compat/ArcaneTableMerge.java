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
 * MOD-SPECIFIC (Thaumcraft 6 for 1.12.2 next to Thaumcraft 4 for 1.7.10; keyed by class names, easy to remove). The two versions' arcane
 * tables work differently (TC4: a wand in the table pays aspect vis; TC6: the table drains vis from the aura and takes crystals), so the
 * newer table is the one kept and the older mechanic is added to it: TC6's Arcane Workbench also makes TC4's arcane recipes, paid TC4's
 * way (runtime: {@code compat/thaumcraft/Tc4ArcaneInTc6}).
 *
 * <p>In TC6's {@code ContainerArcaneWorkbench} and {@code SlotCraftingArcaneWorkbench} the call
 * {@code ThaumcraftCraftingManager.findMatchingArcaneRecipe(grid, player)} goes through the hook (which returns TC6's own recipe first),
 * and the container's research test {@code IPlayerKnowledge.isResearchKnown(key)} does too (a TC4 recipe's research is TC4's, already
 * checked by TC4).
 */
public final class ArcaneTableMerge {
    /** The translation report line. */
    public static final String NOTE = "The Arcane Workbench also makes Thaumcraft 4's arcane recipes, paid with a Thaumcraft 4 wand";
    private static final String HOOK = "org/kylepitcock/legacyconnector/compat/thaumcraft/Tc4ArcaneInTc6";
    private static final String CONTAINER = "thaumcraft/common/container/ContainerArcaneWorkbench";
    private static final String SLOT = "thaumcraft/common/container/slot/SlotCraftingArcaneWorkbench";
    private static final String MANAGER = "thaumcraft/common/lib/crafting/ThaumcraftCraftingManager";
    private static final String KNOWLEDGE = "thaumcraft/api/capabilities/IPlayerKnowledge";

    private ArcaneTableMerge() {}

    public static int apply(ClassNode node, LegacyVersion version) {
        if (version != LegacyVersion.V1_12_2) return 0;
        boolean container = node.name.endsWith(CONTAINER);
        boolean slot = node.name.endsWith(SLOT);
        if (!container && !slot) return 0;
        int changed = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.endsWith(MANAGER) && call.name.equals("findMatchingArcaneRecipe")
                        && Type.getArgumentTypes(call.desc).length == 2) {
                    InsnList replace = new InsnList();
                    replace.add(new LdcInsnNode(Type.getObjectType(call.owner)));
                    // the slot takes the craft (pays the wand); the container only shows the result
                    replace.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, slot ? "craft" : "find",
                            "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Class;)Ljava/lang/Object;", false));
                    replace.add(new TypeInsnNode(Opcodes.CHECKCAST, Type.getReturnType(call.desc).getInternalName()));
                    m.instructions.insertBefore(call, replace);
                    m.instructions.remove(call);
                    m.maxStack += 1;
                    changed++;
                } else if (container && call.getOpcode() == Opcodes.INVOKEINTERFACE && call.owner.endsWith(KNOWLEDGE)
                        && call.name.equals("isResearchKnown") && call.desc.equals("(Ljava/lang/String;)Z")) {
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "knows", "(Ljava/lang/Object;Ljava/lang/String;)Z", false));
                    changed++;
                }
            }
        }
        return changed;
    }
}
