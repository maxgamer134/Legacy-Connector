package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * 1.16.5 and older had one cauldron, empty or filled; 1.17 made the filled one a block and a class of its own. A mod's question whether a block is the cauldron
 * ({@code == Blocks.CAULDRON}, {@code state.is(Blocks.CAULDRON)}, {@code instanceof CauldronBlock}) is asked about both, and a cast to {@code CauldronBlock}
 * takes both. Everything else a mod does with {@code Blocks.CAULDRON} (its item, its default state, a recipe) is about the empty one. Host names.
 */
final class Cauldron1165Pass {
    static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/CauldronLevel1165";
    private static final String CAULDRON = "net/minecraft/world/level/block/CauldronBlock";
    private static final String STATE = "net/minecraft/world/level/block/state/BlockState";
    private static final String BLOCK_DESC = "Lnet/minecraft/world/level/block/Block;";

    private Cauldron1165Pass() {}

    static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode method : node.methods) {
            boolean elsewhere = false;
            for (AbstractInsnNode in = method.instructions.getFirst(); in != null; in = in.getNext()) {
                AbstractInsnNode now = null;
                if (in instanceof TypeInsnNode type && type.desc.equals(CAULDRON)) {
                    if (type.getOpcode() == Opcodes.INSTANCEOF) now = helper("isCauldronBlock", "(Ljava/lang/Object;)Z");
                    if (type.getOpcode() == Opcodes.CHECKCAST) now = helper("asCauldron", "(Ljava/lang/Object;)L" + CAULDRON + ";");
                } else if (in instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC && field.owner.equals("net/minecraft/world/level/block/Blocks")
                        && field.name.equals("CAULDRON")) {
                    if (field.getNext() instanceof JumpInsnNode jump && (jump.getOpcode() == Opcodes.IF_ACMPEQ || jump.getOpcode() == Opcodes.IF_ACMPNE)) {
                        jump.setOpcode(jump.getOpcode() == Opcodes.IF_ACMPEQ ? Opcodes.IFNE : Opcodes.IFEQ);
                        now = helper("isCauldron", "(Ljava/lang/Object;)Z");
                    } else if (field.getNext() instanceof MethodInsnNode call && call.owner.equals(STATE) && call.name.equals("is") && call.desc.equals("(" + BLOCK_DESC + ")Z")) {
                        method.instructions.remove(call);
                        now = helper("isCauldronState", "(L" + STATE + ";)Z");
                    }
                }
                if (now == null) {
                    elsewhere |= in instanceof FieldInsnNode field && field.name.equals("CAULDRON") && field.owner.equals("net/minecraft/world/level/block/Blocks");
                    continue;
                }
                method.instructions.set(in, now);
                in = now;
                changed++;
            }
            if (elsewhere) changed += comparisons(method);
        }
        return changed;
    }

    /** {@code Blocks.CAULDRON == block}, {@code block.equals(Blocks.CAULDRON)} and the other way round: what such a method compares, the layer compares, to which the two cauldrons are one. */
    private static int comparisons(MethodNode method) {
        int changed = 0;
        for (AbstractInsnNode in : method.instructions.toArray()) {
            if (in instanceof JumpInsnNode jump && (jump.getOpcode() == Opcodes.IF_ACMPEQ || jump.getOpcode() == Opcodes.IF_ACMPNE)) {
                method.instructions.insertBefore(jump, helper("sameBlock", "(Ljava/lang/Object;Ljava/lang/Object;)Z"));
                jump.setOpcode(jump.getOpcode() == Opcodes.IF_ACMPEQ ? Opcodes.IFNE : Opcodes.IFEQ);
            } else if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals("equals") && call.desc.equals("(Ljava/lang/Object;)Z")
                    && (call.owner.equals("java/lang/Object") || call.owner.startsWith("net/minecraft/world/level/block/"))) {
                method.instructions.set(call, helper("equalBlocks", "(Ljava/lang/Object;Ljava/lang/Object;)Z"));
            } else {
                continue;
            }
            changed++;
        }
        return changed;
    }

    private static MethodInsnNode helper(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, name, desc, false);
    }
}
