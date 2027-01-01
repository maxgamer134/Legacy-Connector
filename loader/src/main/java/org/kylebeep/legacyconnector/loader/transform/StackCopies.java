package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Old mods move items by hand: {@code new ItemStack(from.itemID, n, from.getItemDamage())} for the part that goes into an empty slot, and
 * {@code if (slot.isItemEqual(from)) slot.stackSize += n} for one that holds the same. To them a deepslate ore is the ore they know, so the copy was
 * the stone ore, and the two forms were counted together (IC2's miner filling a chest, #328). Such a copy keeps the form of the stack it is made from, and
 * such a merge asks whether both have the same.
 *
 * <p>Only stacks in local variables are followed, and a merge only where the method adds to the size of a stack it compared: a recipe's input is compared too, but
 * taken from, and must go on accepting both forms.
 *
 * <p>A machine gets its stacks from {@code block.getDrops(world, x, y, z, ...)}, and a block that builds them itself names the stone ore's item for the
 * deepslate variant too: every such call but a {@code super} one goes through {@code Block.mcc$dropsAt}, which looks at the block that stands there.
 *
 * <p>Runs before {@link ShimLinker}: the fields are still fields.
 */
public final class StackCopies {
    static final String STACK = "legacyconnector/v1_7_10/net/minecraft/item/ItemStack";

    static final String BLOCK = "legacyconnector/v1_7_10/net/minecraft/block/Block";
    private static final String DROPS = "(Llegacyconnector/v1_7_10/net/minecraft/world/World;IIIII)Ljava/util/ArrayList;";

    private StackCopies() {}

    /**
     * @param isBlock whether a class of that name is a block
     * @return the number of calls asking a block for its drops
     */
    public static int drops(ClassNode node, Predicate<String> isBlock) {
        int n = 0;
        for (MethodNode method : node.methods) {
            if (method.instructions == null) continue;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKEVIRTUAL || !call.name.equals("getDrops") || !call.desc.equals(DROPS)
                        || !(call.owner.equals(BLOCK) || isBlock.test(call.owner))) continue;
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = BLOCK;
                call.name = "mcc$dropsAt";
                call.desc = "(L" + BLOCK + ";" + DROPS.substring(1);
                n++;
            }
        }
        return n;
    }

    /** @return the number of copies and merges found */
    public static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode method : node.methods) {
            if (method.instructions == null || method.instructions.size() == 0) continue;
            Set<Integer> grown = null;
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode call) || !call.owner.equals(STACK)) continue;
                if (call.name.equals("<init>") && (call.desc.equals("(III)V") || call.desc.equals("(Llegacyconnector/v1_7_10/net/minecraft/item/Item;II)V"))) {
                    int from = copied(call);
                    if (from < 0) continue;
                    InsnList keep = new InsnList();
                    keep.add(new VarInsnNode(Opcodes.ALOAD, from));
                    keep.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STACK, "mcc$sameForm", "(L" + STACK + ";L" + STACK + ";)L" + STACK + ";", false));
                    method.instructions.insert(call, keep);
                    n++;
                } else if (call.name.equals("isItemEqual") && call.desc.equals("(L" + STACK + ";)Z") && call.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                    AbstractInsnNode argument = before(call), receiver = argument == null ? null : before(argument);
                    if (local(argument) < 0 || local(receiver) < 0) continue;
                    if (grown == null) grown = grown(method);
                    if (!grown.contains(local(argument)) && !grown.contains(local(receiver))) continue;
                    call.name = "mcc$mergesWith";
                    n++;
                }
            }
        }
        return n;
    }

    /** The local variable whose item and damage the new stack takes, or -1. */
    private static int copied(MethodInsnNode constructor) {
        AbstractInsnNode damage = before(constructor);
        if (!(damage instanceof MethodInsnNode d) || !d.owner.equals(STACK) || !d.name.equals("getItemDamage")) return -1;
        int from = local(before(damage));
        if (from < 0) return -1;
        int nested = 0;
        for (AbstractInsnNode at = before(damage); at != null; at = before(at)) {
            if (at instanceof MethodInsnNode m && m.owner.equals(STACK) && m.name.equals("<init>")) nested++;
            if (!(at instanceof TypeInsnNode t) || t.getOpcode() != Opcodes.NEW || !t.desc.equals(STACK)) continue;
            if (nested-- > 0) continue;
            AbstractInsnNode dup = after(at), stack = dup == null ? null : after(dup), item = stack == null ? null : after(stack);
            if (dup == null || dup.getOpcode() != Opcodes.DUP || local(stack) != from) return -1;
            boolean id = item instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.owner.equals(STACK) && f.name.equals("itemID");
            boolean object = item instanceof MethodInsnNode m && m.owner.equals(STACK) && m.name.equals("getItem");
            return id || object ? from : -1;
        }
        return -1;
    }

    /** The local variables whose {@code stackSize} the method adds to. */
    private static Set<Integer> grown(MethodNode method) {
        Set<Integer> out = new HashSet<>();
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!size(insn, Opcodes.PUTFIELD) || before(insn) == null || before(insn).getOpcode() != Opcodes.IADD) continue;
            for (AbstractInsnNode at = before(insn); at != null; at = before(at)) {
                if (at != insn && size(at, Opcodes.PUTFIELD)) break;
                if (!size(at, Opcodes.GETFIELD)) continue;
                AbstractInsnNode read = before(at), target = read == null ? null : before(read);
                // stack.stackSize += n, or stack.stackSize = stack.stackSize + n
                if (read != null && read.getOpcode() == Opcodes.DUP && local(target) >= 0) {
                    out.add(local(target));
                    break;
                }
                if (local(read) >= 0 && local(read) == local(target)) {
                    out.add(local(read));
                    break;
                }
            }
        }
        return out;
    }

    private static boolean size(AbstractInsnNode insn, int opcode) {
        return insn instanceof FieldInsnNode f && f.getOpcode() == opcode && f.owner.equals(STACK) && f.name.equals("stackSize");
    }

    private static int local(AbstractInsnNode insn) {
        return insn instanceof VarInsnNode v && v.getOpcode() == Opcodes.ALOAD ? v.var : -1;
    }

    private static AbstractInsnNode before(AbstractInsnNode insn) {
        do insn = insn.getPrevious(); while (insn != null && insn.getOpcode() < 0);
        return insn;
    }

    private static AbstractInsnNode after(AbstractInsnNode insn) {
        do insn = insn.getNext(); while (insn != null && insn.getOpcode() < 0);
        return insn;
    }
}
