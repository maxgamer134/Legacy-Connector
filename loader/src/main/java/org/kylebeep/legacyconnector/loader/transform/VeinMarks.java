package org.kylebeep.legacyconnector.loader.transform;

import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Tells the runtime at which position a mod's own world generator is called ({@code generate(World, Random, x, y, z)} of a class built on the API's
 * {@code WorldGenerator}, {@code BlockPos} in 1.12.2). An ore vein is kept by one of several runs of its generator at different heights ({@code OreSpread});
 * which vein an ore belongs to was told by the first ore written, and that one depends on what each run finds in its place: a vein was kept by two runs
 * or by none. What the call does is not changed.
 */
public final class VeinMarks {
    static final String RUNTIME = "org/kylebeep/legacyconnector/core/worldgen/VeinCalls";
    static final String RUNTIME_1122 = "org/kylebeep/legacyconnector/v1_12_2/bridge/VeinCalls1122";
    /** A method of more instructions is left as it is: it is near the size a class file allows. */
    private static final int MOST = 16_000;

    private VeinMarks() {}

    /** Number of methods marked. */
    public static int apply(ClassNode node, Hierarchy hierarchy, LegacyVersion version) {
        LegacyVersion family = version.family();
        if (family != LegacyVersion.V1_7_10 && family != LegacyVersion.V1_12_2 || (node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        String prefix = version.linkPrefix(), pos = "L" + prefix + "net/minecraft/util/math/BlockPos;";
        if (node.superName == null || !hierarchy.isSubclassOf(node.superName, prefix + "net/minecraft/world/gen/feature/WorldGenerator")) return 0;
        boolean old = family == LegacyVersion.V1_7_10;
        String desc = "(L" + prefix + "net/minecraft/world/World;Ljava/util/Random;" + (old ? "III" : pos) + ")Z";
        int marked = 0;
        for (MethodNode m : node.methods) {
            if (!m.desc.equals(desc) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) continue;
            if (m.instructions == null || m.instructions.size() == 0 || m.instructions.size() > MOST) continue;
            InsnList enter = new InsnList();
            for (int i = 3; i < (old ? 6 : 4); i++) enter.add(new VarInsnNode(old ? Opcodes.ILOAD : Opcodes.ALOAD, i));
            enter.add(new MethodInsnNode(Opcodes.INVOKESTATIC, old ? RUNTIME : RUNTIME_1122, "enter", old ? "(III)V" : "(" + pos + ")V", false));
            mark(BuildingMarks.losesThis(node.name, m) ? null : node.name, m, enter);
            marked++;
        }
        return marked;
    }

    /** @param owner the class when {@code this} is known all through the method, else null */
    private static void mark(String owner, MethodNode m, InsnList enter) {
        for (AbstractInsnNode in : m.instructions.toArray()) if (in.getOpcode() == Opcodes.IRETURN) m.instructions.insertBefore(in, exit());
        LabelNode start = new LabelNode(), end = new LabelNode();
        enter.add(start);
        m.instructions.insert(enter); // before the first label: a loop back to the start of the method is no new call
        m.instructions.add(end);
        // this stays known: BuildingMarks puts a handler around the whole method, this one included, and that one needs it
        Object[] known = owner == null ? new Object[0] : new Object[] {owner};
        m.instructions.add(new FrameNode(Opcodes.F_FULL, known.length, known, 1, new Object[] {"java/lang/Throwable"}));
        m.instructions.add(exit());
        m.instructions.add(new InsnNode(Opcodes.ATHROW));
        if (m.tryCatchBlocks == null) m.tryCatchBlocks = new java.util.ArrayList<>();
        m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, end, null)); // last: the mod's own handlers come first
    }

    private static MethodInsnNode exit() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, "exit", "()V", false);
    }
}
