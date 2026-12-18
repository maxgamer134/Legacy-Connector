package org.kylepitcock.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Turns dead reference locals of recomputed stack map frames into TOP, as javac's own frames do.
 *
 * <p>ASM's {@code COMPUTE_FRAMES} keeps every local that was ever stored, whether or not it is read again, and merges its types at a branch
 * target through {@code getCommonSuperClass}. javac chops a local whose scope ended. A dead pattern variable of two branches
 * ({@code level instanceof ClientLevel cl} / {@code level instanceof ServerLevel sl}) then got the frame type Level, and checking that
 * ClientLevel is assignable to Level made the verifier load ClientLevel on the dedicated server ("Attempted to load class ... for invalid dist
 * DEDICATED_SERVER", Draconic Evolution's celestial manipulator). A local nobody reads after a frame may always be TOP there: TOP accepts every
 * incoming type, so the verifier needs no class for it, and the code after the frame stores before it reads.
 */
public final class DeadLocalFrames {
    private DeadLocalFrames() {}

    /** The class with dead reference locals of its frames made TOP; the same array when nothing changed or the class has no expanded frames to fix. */
    public static byte[] clean(byte[] bytes) {
        ClassNode node = new ClassNode();
        try {
            new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        } catch (RuntimeException e) {
            return bytes;
        }
        boolean changed = false;
        for (MethodNode m : node.methods) changed |= clean(m);
        if (!changed) return bytes;
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Makes the dead reference locals of the method's expanded frames TOP; whether a frame changed. */
    static boolean clean(MethodNode m) {
        if (m.instructions == null || m.instructions.size() == 0) return false;
        boolean anyFrame = false;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof FrameNode f) {
                if (f.type != Opcodes.F_NEW) return false; // compressed frames: slots cannot be placed without the previous frame
                anyFrame = true;
            }
            int op = in.getOpcode();
            if (op == Opcodes.JSR || op == Opcodes.RET) return false; // subroutines: successors unknown
        }
        if (!anyFrame) return false;
        BitSet[] live = liveIn(m);
        boolean changed = false;
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            if (!(insns[i] instanceof FrameNode f) || f.local == null) continue;
            List<Object> locals = new ArrayList<>(f.local);
            int slot = 0;
            boolean frameChanged = false;
            for (int k = 0; k < locals.size(); k++) {
                Object t = locals.get(k);
                if (t instanceof String && !live[i].get(slot)) {
                    locals.set(k, Opcodes.TOP);
                    frameChanged = true;
                }
                slot += t == Opcodes.LONG || t == Opcodes.DOUBLE ? 2 : 1;
            }
            if (!frameChanged) continue;
            while (!locals.isEmpty() && locals.get(locals.size() - 1) == Opcodes.TOP) locals.remove(locals.size() - 1);
            f.local = locals;
            changed = true;
        }
        return changed;
    }

    /** The locals live before each instruction (pseudo instructions included: they pass the next one's set through). */
    static BitSet[] liveIn(MethodNode m) {
        AbstractInsnNode[] insns = m.instructions.toArray();
        int n = insns.length;
        List<List<Integer>> preds = new ArrayList<>(n);
        for (int i = 0; i < n; i++) preds.add(new ArrayList<>());
        int[][] succ = new int[n][];
        for (int i = 0; i < n; i++) {
            succ[i] = successors(m, insns[i], i, n);
            for (int s : succ[i]) preds.get(s).add(i);
        }
        // a handler's live locals are live at every instruction of its range: an exception may leave from any of them
        List<int[]> handlerOf = new ArrayList<>();
        if (m.tryCatchBlocks != null) {
            for (TryCatchBlockNode tc : m.tryCatchBlocks) {
                int start = m.instructions.indexOf(tc.start), end = m.instructions.indexOf(tc.end), handler = m.instructions.indexOf(tc.handler);
                for (int i = start; i < end; i++) {
                    handlerOf.add(new int[] {i, handler});
                    preds.get(handler).add(i);
                }
            }
        }
        List<List<Integer>> handlers = new ArrayList<>(n);
        for (int i = 0; i < n; i++) handlers.add(new ArrayList<>());
        for (int[] h : handlerOf) handlers.get(h[0]).add(h[1]);

        BitSet[] in = new BitSet[n];
        for (int i = 0; i < n; i++) in[i] = new BitSet();
        ArrayDeque<Integer> work = new ArrayDeque<>();
        boolean[] queued = new boolean[n];
        for (int i = n - 1; i >= 0; i--) { work.add(i); queued[i] = true; }
        while (!work.isEmpty()) {
            int i = work.poll();
            queued[i] = false;
            BitSet out = new BitSet();
            for (int s : succ[i]) out.or(in[s]);
            AbstractInsnNode insn = insns[i];
            int op = insn.getOpcode();
            if (insn instanceof VarInsnNode v && op >= Opcodes.ISTORE && op <= Opcodes.ASTORE) {
                out.clear(v.var);
                if (op == Opcodes.LSTORE || op == Opcodes.DSTORE) out.clear(v.var + 1);
            } else if (insn instanceof VarInsnNode v && op >= Opcodes.ILOAD && op <= Opcodes.ALOAD) {
                out.set(v.var);
                if (op == Opcodes.LLOAD || op == Opcodes.DLOAD) out.set(v.var + 1);
            } else if (insn instanceof IincInsnNode inc) {
                out.set(inc.var);
            }
            for (int h : handlers.get(i)) out.or(in[h]);
            if (!out.equals(in[i])) {
                in[i] = out;
                for (int p : preds.get(i)) if (!queued[p]) { queued[p] = true; work.add(p); }
            }
        }
        return in;
    }

    private static int[] successors(MethodNode m, AbstractInsnNode insn, int i, int n) {
        int op = insn.getOpcode();
        if (insn instanceof JumpInsnNode j) {
            int target = m.instructions.indexOf(j.label);
            return op == Opcodes.GOTO || i + 1 >= n ? new int[] {target} : new int[] {target, i + 1};
        }
        if (insn instanceof TableSwitchInsnNode t) return targets(m, t.dflt, t.labels);
        if (insn instanceof LookupSwitchInsnNode l) return targets(m, l.dflt, l.labels);
        if ((op >= Opcodes.IRETURN && op <= Opcodes.RETURN) || op == Opcodes.ATHROW) return new int[0];
        return i + 1 < n ? new int[] {i + 1} : new int[0];
    }

    private static int[] targets(MethodNode m, LabelNode dflt, List<LabelNode> labels) {
        int[] out = new int[labels.size() + 1];
        out[0] = m.instructions.indexOf(dflt);
        for (int k = 0; k < labels.size(); k++) out[k + 1] = m.instructions.indexOf(labels.get(k));
        return out;
    }
}
