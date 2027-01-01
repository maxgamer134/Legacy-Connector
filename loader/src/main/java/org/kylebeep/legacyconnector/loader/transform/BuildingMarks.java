package org.kylebeep.legacyconnector.loader.transform;

import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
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
 * Tells the runtime where the building of one structure begins and ends. A mod's own dimension builds ores, trees and several buildings in one call of its
 * chunk provider's {@code populate}; which blocks are one building's is known only from the calls of the classes that build them. Every method of a mod's
 * world generator or structure component that is given the world and a random is one that may be such a call ({@code generate}, {@code addComponentParts}
 * and what a mod adds of its own, as The Lord of the Rings Mod's {@code generateWithSetRotation}, which its villages call directly): it says so when it
 * starts and when it ends, by return or by exception. What the call does is not changed, and the runtime ({@code LegacyDimensionStructures}) looks at it
 * only while a mod dimension's chunk is populated.
 *
 * <p>Only classes built on the API's {@code WorldGenerator} itself or on {@code StructureComponent} are marked: the API's tree, plant and ore generators are
 * bases of what is no structure, and run hundreds of times a chunk.</p>
 */
public final class BuildingMarks {
    static final String RUNTIME = "org/kylebeep/legacyconnector/core/worldgen/LegacyDimensionStructures";
    /** A method of more instructions is left as it is: it is near the size a class file allows. */
    private static final int MOST = 16_000;

    private BuildingMarks() {}

    /** Number of methods marked. */
    public static int apply(ClassNode node, Hierarchy hierarchy, LegacyVersion version) {
        if (version.family() != LegacyVersion.V1_7_10 && version.family() != LegacyVersion.V1_12_2) return 0;
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 || !builds(node, hierarchy, version.linkPrefix())) return 0;
        String world = "L" + version.linkPrefix() + "net/minecraft/world/World;";
        int marked = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0 || m.name.startsWith("<")) continue;
            String arguments = m.desc.substring(0, m.desc.indexOf(')'));
            if (!arguments.contains(world) || !arguments.contains("Ljava/util/Random;")) continue;
            if (m.instructions == null || m.instructions.size() == 0 || m.instructions.size() > MOST || losesThis(node.name, m)) continue;
            mark(node.name, m);
            marked++;
        }
        return marked;
    }

    /** Whether the first class of the game up from {@code node} is one structures are built on. */
    private static boolean builds(ClassNode node, Hierarchy hierarchy, String prefix) {
        String up = node.superName;
        for (int guard = 0; up != null && guard < 64; guard++) {
            if (up.startsWith("legacyconnector/")) {
                return up.equals(prefix + "net/minecraft/world/gen/feature/WorldGenerator")
                        || hierarchy.isSubclassOf(up, prefix + "net/minecraft/world/gen/structure/StructureComponent");
            }
            ClassInfo info = hierarchy.find(up);
            up = info == null ? null : info.superName;
        }
        return false;
    }

    /** Whether the method puts something else in the place of {@code this} or forgets it somewhere (no compiler does, a program that shrinks jars can). */
    static boolean losesThis(String owner, MethodNode m) {
        int locals = 1 + org.objectweb.asm.Type.getArgumentTypes(m.desc).length;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof FrameNode f) {
                if (f.type == Opcodes.F_FULL || f.type == Opcodes.F_NEW) {
                    locals = f.local.size();
                    if (locals == 0 || !owner.equals(f.local.get(0))) return true;
                } else if (f.type == Opcodes.F_APPEND) {
                    locals += f.local.size();
                } else if (f.type == Opcodes.F_CHOP && (locals -= f.local.size()) < 1) {
                    return true;
                }
            }
            if (in instanceof VarInsnNode v && v.var == 0 && v.getOpcode() >= Opcodes.ISTORE && v.getOpcode() <= Opcodes.ASTORE) return true;
        }
        return false;
    }

    private static void mark(String owner, MethodNode m) {
        for (AbstractInsnNode in : m.instructions.toArray()) {
            if (in.getOpcode() >= Opcodes.IRETURN && in.getOpcode() <= Opcodes.RETURN) m.instructions.insertBefore(in, call("exit"));
        }
        LabelNode start = new LabelNode(), end = new LabelNode();
        InsnList head = call("enter");
        head.add(start);
        m.instructions.insert(head); // before the first label: a loop back to the start of the method does not begin a building anew
        m.instructions.add(end);
        // of the locals only this one is known wherever the exception came from
        m.instructions.add(new FrameNode(Opcodes.F_FULL, 1, new Object[] {owner}, 1, new Object[] {"java/lang/Throwable"}));
        m.instructions.add(call("exit"));
        m.instructions.add(new InsnNode(Opcodes.ATHROW));
        if (m.tryCatchBlocks == null) m.tryCatchBlocks = new java.util.ArrayList<>();
        m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, end, null)); // last: the mod's own handlers come first
    }

    private static InsnList call(String name) {
        InsnList out = new InsnList();
        out.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, name, "(Ljava/lang/Object;)V", false));
        return out;
    }
}
