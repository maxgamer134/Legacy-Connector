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
 * beside the old tag (the place a lodestone compass points to, an armor trim, a goat horn's tune) is not in the tag such a mod gets, so two different
 * compasses were one and the same to it, and the second one was counted onto the first. {@code ItemStack.areItemStackTagsEqual} compares those parts
 * itself; here the tags a method compares hold them too, for the comparison only.
 *
 * <p>Rule, per method: it takes the tag of a stack at least twice, compares tags ({@code equals}, or a method that takes two tags and answers yes or no), and
 * only reads them: it changes, returns, stores or hands on no tag. 1.7.10's stacks need none of this, their tag says it all.</p>
 *
 * <p>A second kind sorts by the tag object itself ({@code System.identityHashCode}), as the item lists of Applied Energistics do. Two stacks without a
 * tag are one entry there, so a stack that only has such parts answers one object that stands for them ({@code orderedTag}).</p>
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
            boolean sorts = sorts(m);
            if (!sorts && !compares(m)) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof MethodInsnNode c) || c.getOpcode() != Opcodes.INVOKEVIRTUAL || !c.owner.equals(STACK)) continue;
                boolean tag = tagOf(c);
                if (!tag && !(c.name.equals("hasTagCompound") && c.desc.equals("()Z"))) continue;
                c.setOpcode(Opcodes.INVOKESTATIC);
                c.owner = BRIDGE;
                c.name = tag ? sorts ? "orderedTag" : "comparedTag" : sorts ? "hasOrderedTag" : "hasComparedTag";
                c.desc = "(L" + STACK + ";)" + Type.getReturnType(c.desc).getDescriptor();
            }
            n++;
        }
        return n;
    }

    /** Whether the method answers the order of two stacks by which object their tags are, and does nothing else with a tag. */
    private static boolean sorts(MethodNode m) {
        if (Type.getReturnType(m.desc) != Type.INT_TYPE) return false;
        int tags = 0;
        boolean identity = false;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC) && nbt(Type.getType(f.desc))) return false;
            if (!(in instanceof MethodInsnNode c)) continue;
            if (tagOf(c)) tags++;
            if (c.owner.startsWith(NBT) || c.owner.equals(STACK) && STACK_WRITES.contains(c.name)) return false;
            for (Type t : Type.getArgumentTypes(c.desc)) if (nbt(t)) return false;
            identity |= c.owner.equals("java/lang/System") && c.name.equals("identityHashCode");
        }
        return identity && tags >= 2;
    }

    private static boolean compares(MethodNode m) {
        if (nbt(Type.getReturnType(m.desc))) return false;
        int tags = 0;
        boolean compared = false;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC) && nbt(Type.getType(f.desc))) return false;
            if (!(in instanceof MethodInsnNode c)) continue;
            if (tagOf(c)) tags++;
            if (c.owner.equals(STACK) && STACK_WRITES.contains(c.name)) return false;
            Type returned = Type.getReturnType(c.desc);
            if (c.owner.startsWith(NBT) && returned == Type.VOID_TYPE) return false;
            Type[] taken = Type.getArgumentTypes(c.desc);
            int given = 0;
            for (Type t : taken) if (nbt(t)) given++;
            if (given > 0 && returned != Type.BOOLEAN_TYPE) return false;
            compared |= returned == Type.BOOLEAN_TYPE && (given >= 2 || equals(c));
        }
        return compared && tags >= 2;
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
