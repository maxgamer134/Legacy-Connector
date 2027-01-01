package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Takes the statements out of a method that use something 1.21.1 has no counterpart for, and leaves the rest: an {@code init} registering five hundred recipes
 * loses the one it cannot make, not all of them. A statement is what stands between two points where the operand stack is empty. With it goes every statement
 * that reads a local it would have set. The method is left as it was, and the caller empties it, when that is not enough to keep the rest true: the statement
 * decides where the method goes on or what it answers, a local or a parameter may hold its value or another, the rest reads a field it would have set (here or
 * in a method of the class it calls), or it sits in a loop and moves the loop on.
 */
final class DatagenStatements1201 {
    private DatagenStatements1201() {}

    /** The members ({@code Class.name}) whose calls went, or null: nothing changed. */
    static Set<String> drop(ClassNode owner, MethodNode m, Predicate<AbstractInsnNode> lacking) {
        AbstractInsnNode[] code = m.instructions.toArray();
        int n = code.length;
        Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new Sources()).analyze(owner.name, m);
        } catch (AnalyzerException | RuntimeException e) {
            return null;
        }
        boolean[] gone = new boolean[n];
        for (int i = 0; i < n; i++) if (lacking.test(code[i]) && !statement(i, frames, gone)) return null;

        boolean more = true;
        while (more) {
            more = false;
            for (int i = 0; i < n; i++) {
                if (gone[i] || frames[i] == null) continue;
                int read = code[i] instanceof VarInsnNode v && v.getOpcode() <= Opcodes.ALOAD ? v.var : code[i] instanceof IincInsnNode inc ? inc.var : -1;
                if (read >= 0) {
                    int lost = 0;
                    Set<AbstractInsnNode> from = frames[i].getLocal(read).insns;
                    for (AbstractInsnNode set : from) if (set != HANDED_IN && gone[m.instructions.indexOf(set)]) lost++;
                    if (lost == 0) continue;
                    if (lost < from.size() || !statement(i, frames, gone)) return null;
                    more = true;
                    continue;
                }
                // a branch of an expression that joins it with a value on the stack belongs to it
                for (int to : targets(code[i], m)) {
                    if (!gone[to] || frames[to] == null || frames[to].getStackSize() == 0) continue;
                    if (!statement(i, frames, gone)) return null;
                    more = true;
                    break;
                }
            }
        }
        if (!possible(code, m, gone, lacking) || !worthKeeping(code, gone) || readsALostField(owner, code, gone)) return null;

        Set<String> names = new TreeSet<>();
        for (int i = 0; i < n; i++) {
            if (!gone[i]) continue;
            if (lacking.test(code[i])) names.add(name(code[i]));
            else if (code[i] instanceof MethodInsnNode call && !call.name.equals("<init>") && last(i, code)) names.add("with " + name(call));
            if (!(code[i] instanceof LabelNode)) m.instructions.remove(code[i]);
        }
        return names;
    }

    /** Stands for the caller as the source of a parameter's value ({@link SourceInterpreter} itself names none, so a parameter set on one path looked set on all). */
    private static final AbstractInsnNode HANDED_IN = new LabelNode();

    private static final class Sources extends SourceInterpreter {
        Sources() {
            super(Opcodes.ASM9);
        }

        @Override
        public SourceValue newParameterValue(boolean isInstanceMethod, int local, org.objectweb.asm.Type type) {
            return new SourceValue(type.getSize(), HANDED_IN);
        }
    }

    /** Whether the code that stays, or a method of the class it calls, reads a field a statement that goes would have set. */
    private static boolean readsALostField(ClassNode owner, AbstractInsnNode[] code, boolean[] gone) {
        Set<String> lost = new HashSet<>();
        List<AbstractInsnNode> kept = new ArrayList<>();
        for (int i = 0; i < code.length; i++) {
            if (!gone[i]) kept.add(code[i]);
            else if (code[i] instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC)) lost.add(f.name + ":" + f.desc);
        }
        if (lost.isEmpty()) return false;
        Set<String> called = new HashSet<>();
        ArrayDeque<Iterable<AbstractInsnNode>> todo = new ArrayDeque<>();
        todo.add(kept);
        while (!todo.isEmpty()) {
            for (AbstractInsnNode in : todo.pop()) {
                if (in instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.GETSTATIC) && lost.contains(f.name + ":" + f.desc)) return true;
                if (!(in instanceof MethodInsnNode call) || !call.owner.equals(owner.name) || !called.add(call.name + call.desc)) continue;
                for (MethodNode m : owner.methods) if (m.name.equals(call.name) && m.desc.equals(call.desc)) todo.add(m.instructions);
            }
        }
        return false;
    }

    /** Whether a call is what its statement is for: nothing of the statement uses its result. */
    private static boolean last(int at, AbstractInsnNode[] code) {
        if (org.objectweb.asm.Type.getReturnType(((MethodInsnNode) code[at]).desc).getSort() == org.objectweb.asm.Type.VOID) return true;
        for (int i = at + 1; i < code.length; i++) {
            int op = code[i].getOpcode();
            if (op >= 0) return op == Opcodes.POP || op == Opcodes.POP2;
        }
        return false;
    }

    /** Marks the statement around an instruction; false when it has none (code nothing reaches). */
    private static boolean statement(int at, Frame<SourceValue>[] frames, boolean[] gone) {
        if (frames[at] == null) return false;
        int from = at;
        while (frames[from] == null || frames[from].getStackSize() > 0) if (--from < 0) return false;
        int to = at + 1;
        while (to < frames.length && (frames[to] == null || frames[to].getStackSize() > 0)) to++;
        for (int i = from; i < to; i++) gone[i] = true;
        return true;
    }

    private static boolean possible(AbstractInsnNode[] code, MethodNode m, boolean[] gone, Predicate<AbstractInsnNode> lacking) {
        for (int i = 0; i < code.length; i++) {
            AbstractInsnNode in = code[i];
            int op = in.getOpcode();
            if (!gone[i]) continue;
            if (op >= Opcodes.IRETURN && op <= Opcodes.RETURN || op == Opcodes.ATHROW || op == Opcodes.MONITORENTER || op == Opcodes.MONITOREXIT) return false;
            // every way out of the statement must lead to the code after it
            for (int to : targets(in, m)) if (from(to, code, gone) != from(i, code, gone)) return false;
        }
        for (TryCatchBlockNode t : m.tryCatchBlocks) {
            if (gone[m.instructions.indexOf(t.handler)]) return false;
            boolean left = false;
            for (int i = m.instructions.indexOf(t.start); i < m.instructions.indexOf(t.end); i++) left |= !gone[i] && code[i].getOpcode() >= 0;
            if (!left) return false;
        }
        // what a loop does on every turn may be what ends it (an iterator's next() handed straight to a provider)
        for (int j = 0; j < code.length; j++) {
            for (int to : targets(code[j], m)) {
                for (int i = to; i < j; i++) {
                    if (gone[i] && (code[i] instanceof IincInsnNode || code[i] instanceof MethodInsnNode call && !call.name.equals("<init>")
                            && !lacking.test(call))) return false;
                }
            }
        }
        return true;
    }

    /** Where the method goes on from here: the first instruction that stays. */
    private static int from(int at, AbstractInsnNode[] code, boolean[] gone) {
        while (at < code.length && (gone[at] || code[at].getOpcode() < 0)) at++;
        return at;
    }

    /** Whether what is left still does something: a method that only fed the generator has no use without it. */
    private static boolean worthKeeping(AbstractInsnNode[] code, boolean[] gone) {
        for (int i = 0; i < code.length; i++) {
            if (gone[i]) continue;
            if (code[i] instanceof MethodInsnNode call && !call.name.equals("<init>")) return true;
            if (code[i] instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC)) return true;
        }
        return false;
    }

    private static int[] targets(AbstractInsnNode in, MethodNode m) {
        if (in instanceof InsnNode) return NONE;
        if (in instanceof JumpInsnNode j) return new int[] {m.instructions.indexOf(j.label)};
        java.util.List<LabelNode> labels;
        LabelNode dflt;
        if (in instanceof TableSwitchInsnNode t) {
            labels = t.labels;
            dflt = t.dflt;
        } else if (in instanceof LookupSwitchInsnNode l) {
            labels = l.labels;
            dflt = l.dflt;
        } else {
            return NONE;
        }
        int[] out = new int[labels.size() + 1];
        for (int i = 0; i < labels.size(); i++) out[i] = m.instructions.indexOf(labels.get(i));
        out[labels.size()] = m.instructions.indexOf(dflt);
        return out;
    }

    private static final int[] NONE = {};

    private static String name(AbstractInsnNode in) {
        if (in instanceof InvokeDynamicInsnNode d) {
            for (Object arg : d.bsmArgs) if (arg instanceof Handle h) return h.getOwner().substring(h.getOwner().lastIndexOf('/') + 1) + "." + h.getName();
            return d.name;
        }
        String owner = in instanceof MethodInsnNode c ? c.owner : in instanceof FieldInsnNode f ? f.owner : ((TypeInsnNode) in).desc;
        String member = in instanceof MethodInsnNode c ? "." + c.name : in instanceof FieldInsnNode f ? "." + f.name : "";
        return owner.substring(owner.lastIndexOf('/') + 1).replace(";", "") + member;
    }
}
