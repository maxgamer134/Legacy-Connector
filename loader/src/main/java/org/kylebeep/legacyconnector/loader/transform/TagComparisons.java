package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Mods of 1.12.2 and before that ask with code of their own whether two stacks are the same: item, damage, and then the tags of both. What today's game keeps
 * and the old one had no place for (the place a lodestone compass points to, an armor trim) is in the tag under a key of the layer's own. Where a recipe is
 * looked for, a compass with such a place is good for a recipe that asks for a compass: {@code ItemStack.areItemStackTagsEqual} sees to it itself, and here
 * the tags a method compares are without the key then. A stack a mod gave a tag without the key shows its parts in the comparison too, so that two different
 * ones are never counted together.
 *
 * <p>Rule, per method: it takes the tag of a stack at least twice, compares tags ({@code equals}, or a method that takes two tags and answers yes or no), and
 * only reads them: it changes, returns, stores or hands on no tag. 1.7.10's stacks need none of this, their tag says it all.</p>
 *
 * <p>A second kind makes a key of a tag, its hash or its text.</p>
 */
public final class TagComparisons {
    static final String PREFIX = "legacyconnector/v1_12_2/net/minecraft/", STACK = PREFIX + "item/ItemStack", NBT = PREFIX + "nbt/";
    static final String BRIDGE = "org/kylebeep/legacyconnector/v1_12_2/bridge/SentStacks1122";
    private static final Set<String> STACK_WRITES = Set.of("setTagCompound", "setTagInfo", "writeToNBT", "readFromNBT", "getOrCreateSubCompound");

    private TagComparisons() {}

    /** @return the number of methods whose comparison was completed */
    public static int apply(ClassNode node, LegacyVersion version) {
        return version.family() == LegacyVersion.V1_12_2 ? apply(node) : 0;
    }

    public static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            if (!compares(m) && !names(m)) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof MethodInsnNode c) || c.getOpcode() != Opcodes.INVOKEVIRTUAL || !c.owner.equals(STACK)) continue;
                boolean tag = tagOf(c);
                if (!tag && !(c.name.equals("hasTagCompound") && c.desc.equals("()Z"))) continue;
                c.setOpcode(Opcodes.INVOKESTATIC);
                c.owner = BRIDGE;
                c.name = tag ? "comparedTag" : "hasComparedTag";
                c.desc = "(L" + STACK + ";)" + Type.getReturnType(c.desc).getDescriptor();
            }
            n++;
        }
        return n;
    }

    private static boolean compares(MethodNode m) {
        int[] tags = new int[1];
        boolean[] compared = new boolean[1];
        return onlyReads(m, tags, compared) && compared[0] && tags[0] >= 2;
    }

    /** Whether the method asks a stack's tag for its hash or its text and only reads tags otherwise. */
    private static boolean names(MethodNode m) {
        if (!onlyReads(m, new int[1], new boolean[1])) return false;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (!(in instanceof MethodInsnNode c) || !tagOf(c)) continue;
            AbstractInsnNode next = in.getNext();
            while (next != null && next.getOpcode() < 0) next = next.getNext();
            if (!(next instanceof MethodInsnNode u)) continue;
            if ((u.owner.startsWith(NBT) || u.owner.equals("java/lang/Object")) && (u.name.equals("hashCode") || u.name.equals("toString"))) return true;
            if (u.desc.startsWith("(Ljava/lang/Object;)") && (u.owner.equals("java/lang/StringBuilder") && u.name.equals("append")
                    || u.owner.equals("java/lang/String") && u.name.equals("valueOf") || u.owner.equals("java/util/Objects") && (u.name.equals("hashCode") || u.name.equals("toString")))) return true;
        }
        return false;
    }

    private static boolean onlyReads(MethodNode m, int[] tags, boolean[] compared) {
        if (nbt(Type.getReturnType(m.desc))) return false;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC) && nbt(Type.getType(f.desc))) return false;
            if (!(in instanceof MethodInsnNode c)) continue;
            if (tagOf(c)) tags[0]++;
            if (c.owner.equals(STACK) && STACK_WRITES.contains(c.name)) return false;
            Type returned = Type.getReturnType(c.desc);
            if (c.owner.startsWith(NBT) && returned == Type.VOID_TYPE) return false;
            Type[] taken = Type.getArgumentTypes(c.desc);
            int given = 0;
            for (Type t : taken) if (nbt(t)) given++;
            if (given > 0 && returned != Type.BOOLEAN_TYPE) return false;
            compared[0] |= returned == Type.BOOLEAN_TYPE && (given >= 2 || equals(c));
        }
        return true;
    }

    private static boolean equals(MethodInsnNode c) {
        if (c.desc.equals("(Ljava/lang/Object;)Z")) return c.name.equals("equals") && (c.owner.startsWith(NBT) || c.owner.equals("java/lang/Object"));
        return c.desc.equals("(Ljava/lang/Object;Ljava/lang/Object;)Z") && (c.name.equals("equals") || c.name.equals("equal"));
    }

    private static boolean tagOf(MethodInsnNode c) {
        return c.owner.equals(STACK) && c.name.equals("getTagCompound") && c.desc.equals("()L" + NBT + "NBTTagCompound;");
    }

    private static boolean nbt(Type type) {
        return type.getSort() == Type.OBJECT && type.getInternalName().startsWith(NBT);
    }
}
