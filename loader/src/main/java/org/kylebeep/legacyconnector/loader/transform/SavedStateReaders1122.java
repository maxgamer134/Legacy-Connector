package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Mods of 1.12.2 that read a saved block state with code of their own: from the block's default state they go through its properties, look each one up in the tag by
 * its name, parse the text and set it. A state an earlier build of the layer saved has the one property {@code meta} there, which no block of the game has now, so
 * the mod never asked for it and a hay bale on its side stood up. In such a method, and only there, the list of properties comes from the runtime's
 * {@code EarlierMeta1122.keys}, which adds that property for the game's blocks; a tag without it is read as before.
 *
 * <p>A method counts when it reads a tag and lists a state's properties itself, and it or a method of its class it calls parses a value and sets it.
 */
public final class SavedStateReaders1122 {
    static final String HELPER = "org/kylebeep/legacyconnector/v1_12_2/bridge/EarlierMeta1122";
    private static final String MC = LegacyVersion.V1_12_2.linkPrefix() + "net/minecraft/";
    private static final String STATE = MC + "block/state/IBlockState", PROPERTIES = MC + "block/properties/", TAG = MC + "nbt/NBTTag";

    private SavedStateReaders1122() {}

    public static int apply(ClassNode node, LegacyVersion version) {
        if (version != LegacyVersion.V1_12_2) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (!any(m, SavedStateReaders1122::lists) || !any(m, SavedStateReaders1122::readsTag)) continue;
            var reached = new HashSet<MethodNode>();
            reach(node, m, reached);
            if (reached.stream().noneMatch(r -> any(r, SavedStateReaders1122::parses)) || reached.stream().noneMatch(r -> any(r, SavedStateReaders1122::sets))) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!lists(insn)) continue;
                m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "keys", "(L" + STATE + ";)Ljava/util/Collection;", false));
                n++;
            }
        }
        return n;
    }

    private interface Test {
        boolean is(AbstractInsnNode insn);
    }

    private static boolean any(MethodNode m, Test test) {
        for (AbstractInsnNode insn : m.instructions) if (test.is(insn)) return true;
        return false;
    }

    private static boolean lists(AbstractInsnNode insn) {
        return insn instanceof MethodInsnNode c && c.owner.equals(STATE) && c.name.equals("getPropertyKeys") && c.desc.equals("()Ljava/util/Collection;");
    }

    private static boolean readsTag(AbstractInsnNode insn) {
        return insn instanceof MethodInsnNode c && c.owner.startsWith(TAG) && (c.name.startsWith("get") || c.name.startsWith("hasKey"));
    }

    private static boolean parses(AbstractInsnNode insn) {
        return insn instanceof MethodInsnNode c && c.owner.startsWith(PROPERTIES) && c.name.equals("parseValue");
    }

    private static boolean sets(AbstractInsnNode insn) {
        return insn instanceof MethodInsnNode c && c.owner.equals(STATE) && c.name.equals("withProperty");
    }

    private static void reach(ClassNode node, MethodNode m, Set<MethodNode> out) {
        if (!out.add(m)) return;
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof MethodInsnNode c) own(node, c.owner, c.name, c.desc, out);
            else if (insn instanceof InvokeDynamicInsnNode d) {
                for (Object arg : d.bsmArgs) if (arg instanceof Handle h) own(node, h.getOwner(), h.getName(), h.getDesc(), out);
            }
        }
    }

    private static void own(ClassNode node, String owner, String name, String desc, Set<MethodNode> out) {
        if (!owner.equals(node.name)) return;
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) reach(node, m, out);
    }
}
