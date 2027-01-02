package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Machines and tools of 1.12.2 mods ask a block for its drops and put them into an inventory themselves. A block that builds its own list ({@code getDrops}
 * overridden, as IndustrialCraft's ores do) knows nothing of the deepslate form of its ore that stands there, so the machine got the stone ore (#328). Such a
 * question goes through the layer, which asks the block and gives its ore the form that stands there. {@code super.getDrops} in a block's own method stays as it
 * is. The 1.7.10 form of the question is {@link StackCopies#drops}.
 */
public final class AskedDrops {
    private static final String MC = "legacyconnector/v1_12_2/net/minecraft/", BLOCK = MC + "block/Block";
    private static final String PLACE = "L" + MC + "world/IBlockAccess;L" + MC + "util/math/BlockPos;L" + MC + "block/state/IBlockState;I)";
    /** The list a block answers, and the form that adds to a given list. */
    private static final Set<String> QUESTIONS = Set.of("(" + PLACE + "Ljava/util/List;", "(L" + MC + "util/NonNullList;" + PLACE + "V");

    private AskedDrops() {}

    /** @return the number of questions sent through the layer */
    public static int apply(ClassNode node, Hierarchy h) {
        int n = 0;
        for (MethodNode method : node.methods) {
            if (method.instructions == null) continue;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKEVIRTUAL || !call.name.equals("getDrops")) continue;
                if (!QUESTIONS.contains(call.desc) || !call.owner.equals(BLOCK) && !h.isSubclassOf(call.owner, BLOCK)) continue;
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = "org/kylebeep/legacyconnector/v1_12_2/bridge/TwinOres1122";
                call.name = "drops";
                call.desc = "(L" + BLOCK + ";" + call.desc.substring(1);
                n++;
            }
        }
        return n;
    }
}
