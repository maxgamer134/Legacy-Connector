package org.kylepitcock.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Legacy worlds were 0..255 high, so {@code chunk.getBlockStorageArray()[y >> 4]} was always in range of the 16 sections. In the modern overworld (-64..319) a
 * block below y=0 makes the index negative (AbyssalCraft's explosion: ArrayIndexOutOfBoundsException) and the section array stays at 16 entries.
 *
 * <p>Rule. An {@code aaload} whose array is the direct result of {@code getBlockStorageArray()}, or a local that only ever holds such a result, becomes
 * {@code ChunkSections.section(array, index)}: the section for an index in 0..15, null (the "empty section" a legacy chunk answers anyway) outside it.</p>
 */
public final class ChunkSectionIndexRewriter {
    private static final String HELPER = "org/kylepitcock/legacyconnector/v1_7_10/bridge/ChunkSections";

    private ChunkSectionIndexRewriter() {}

    /** Number of array reads rewritten in the class. */
    public static int apply(ClassNode node, LegacyVersion version) {
        if (version.family() != LegacyVersion.V1_12_2 && version.family() != LegacyVersion.V1_7_10) return 0;
        int rewritten = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0 || !mentionsCall(m)) continue;
            Frame<SourceValue>[] frames;
            try {
                frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m);
            } catch (AnalyzerException | RuntimeException e) {
                continue;
            }
            AbstractInsnNode[] insns = m.instructions.toArray();
            // locals that hold nothing but section arrays: every store takes a call result
            Map<Integer, Boolean> storageLocals = new HashMap<>();
            for (int i = 0; i < insns.length; i++) {
                if (insns[i].getOpcode() != Opcodes.ASTORE || frames[i] == null || frames[i].getStackSize() < 1) continue;
                int var = ((VarInsnNode) insns[i]).var;
                SourceValue v = frames[i].getStack(frames[i].getStackSize() - 1);
                boolean all = !v.insns.isEmpty();
                for (AbstractInsnNode s : v.insns) all &= isCall(s);
                storageLocals.merge(var, all, (a, b) -> a && b);
            }
            List<AbstractInsnNode> reads = new ArrayList<>();
            List<String> elems = new ArrayList<>();
            for (int i = 0; i < insns.length; i++) {
                Frame<SourceValue> f = frames[i];
                if (insns[i].getOpcode() != Opcodes.AALOAD || f == null || f.getStackSize() < 2) continue;
                SourceValue arr = f.getStack(f.getStackSize() - 2);
                if (arr.insns.isEmpty()) continue;
                boolean ok = true;
                for (AbstractInsnNode s : arr.insns) {
                    if (isCall(s)) continue;
                    ok &= s.getOpcode() == Opcodes.ALOAD && Boolean.TRUE.equals(storageLocals.get(((VarInsnNode) s).var));
                }
                if (ok) {
                    reads.add(insns[i]);
                    // the element type comes from the frames of the unchanged method: each rewrite shifts the indexes of the later reads
                    elems.add(elementType(frames, insns, i));
                }
            }
            for (int r = 0; r < reads.size(); r++) {
                AbstractInsnNode read = reads.get(r);
                String elem = elems.get(r);
                InsnList l = new InsnList();
                l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "section", "([Ljava/lang/Object;I)Ljava/lang/Object;", false));
                if (elem != null) l.add(new TypeInsnNode(Opcodes.CHECKCAST, elem));
                m.instructions.insertBefore(read, l);
                m.instructions.remove(read);
                rewritten++;
            }
            if (!reads.isEmpty()) m.maxStack = Math.max(m.maxStack, 2);
        }
        return rewritten;
    }

    /** The element class of the array the call returns: the checkcast target after the read. */
    static String elementType(Frame<SourceValue>[] frames, AbstractInsnNode[] insns, int idx) {
        Frame<SourceValue> f = frames[idx];
        for (AbstractInsnNode s : f.getStack(f.getStackSize() - 2).insns) {
            if (isCall(s)) {
                String d = ((MethodInsnNode) s).desc;
                return d.substring(d.indexOf("[L") + 2, d.length() - 1);
            }
        }
        // through a local: find a store source
        for (AbstractInsnNode s : f.getStack(f.getStackSize() - 2).insns) {
            if (s.getOpcode() != Opcodes.ALOAD) continue;
            for (int i = 0; i < insns.length; i++) {
                if (insns[i].getOpcode() == Opcodes.ASTORE && ((VarInsnNode) insns[i]).var == ((VarInsnNode) s).var && frames[i] != null && frames[i].getStackSize() > 0)
                    for (AbstractInsnNode src : frames[i].getStack(frames[i].getStackSize() - 1).insns)
                        if (isCall(src)) {
                            String d = ((MethodInsnNode) src).desc;
                            return d.substring(d.indexOf("[L") + 2, d.length() - 1);
                        }
            }
        }
        return null;
    }

    private static boolean mentionsCall(MethodNode m) {
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) if (isCall(i)) return true;
        return false;
    }

    private static boolean isCall(AbstractInsnNode i) {
        return i instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKEVIRTUAL
                && (mi.name.equals("getBlockStorageArray") || mi.name.equals("func_76587_i"))
                && mi.desc.startsWith("()[L") && mi.desc.endsWith("ExtendedBlockStorage;");
    }
}
