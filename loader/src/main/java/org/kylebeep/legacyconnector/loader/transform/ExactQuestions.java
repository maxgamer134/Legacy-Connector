package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Whether a method asks a value for one certain number ({@code if (time == 20)}, {@code switch (time)}), also behind a copy in a local variable, a cast, a sum
 * or a remainder. What stands behind such a question ran once in the old game; where the value keeps its number for several frames it would run in each.
 */
final class ExactQuestions {
    enum Answer { NONE, ZERO, NUMBER }

    private final MethodNode method;
    private final Frame<SourceValue>[] frames;

    ExactQuestions(MethodNode method) {
        this.method = method;
        this.frames = frames(method);
    }

    /** How the value that {@code from} puts on the stack is asked. {@code not}: instructions it is not followed into. A method that cannot be read may ask anything. */
    Answer of(AbstractInsnNode from, Set<AbstractInsnNode> not) {
        if (frames == null) return Answer.NUMBER;
        Map<AbstractInsnNode, Boolean> carriers = follow(from, not);
        Answer answer = Answer.NONE;
        for (AbstractInsnNode insn : method.instructions) {
            int op = insn.getOpcode();
            if (insn instanceof TableSwitchInsnNode || insn instanceof LookupSwitchInsnNode) {
                if (carried(carriers, insn, 0) != null) return Answer.NUMBER;
            } else if (insn instanceof JumpInsnNode) {
                if (op == Opcodes.IF_ICMPEQ || op == Opcodes.IF_ICMPNE) {
                    if (carried(carriers, insn, 0) != null || carried(carriers, insn, 1) != null) return Answer.NUMBER;
                } else if (op == Opcodes.IFEQ || op == Opcodes.IFNE) {
                    Boolean itself = carried(carriers, insn, 0);
                    if (itself != null && !itself) return Answer.NUMBER;
                    if (itself != null) answer = Answer.ZERO;
                }
            }
        }
        return answer;
    }

    /** Whether the method hands the value on to its caller. */
    boolean returns(AbstractInsnNode from, Set<AbstractInsnNode> not) {
        if (frames == null) return false;
        Map<AbstractInsnNode, Boolean> carriers = follow(from, not);
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() >= Opcodes.IRETURN && insn.getOpcode() <= Opcodes.DRETURN && carried(carriers, insn, 0) != null) return true;
        }
        return false;
    }

    /** The one instruction whose value lies on top of the stack before {@code insn}, or null. */
    AbstractInsnNode top(AbstractInsnNode insn) {
        SourceValue value = frames == null ? null : stack(insn, 0);
        return value == null || value.insns.size() != 1 ? null : value.insns.iterator().next();
    }

    /** All instructions that put the value on the stack or into a variable again: true where it is still itself, false where something was added or left of it. */
    private Map<AbstractInsnNode, Boolean> follow(AbstractInsnNode from, Set<AbstractInsnNode> not) {
        Map<AbstractInsnNode, Boolean> carriers = new HashMap<>();
        carriers.put(from, true);
        for (boolean more = true; more; ) {
            more = false;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn.getOpcode() < 0 || not.contains(insn) || carriers.getOrDefault(insn, true) == Boolean.FALSE) continue;
                Boolean now = carries(carriers, insn);
                if (now == null || now.equals(carriers.get(insn)) || now && carriers.containsKey(insn)) continue;
                carriers.put(insn, now);
                more = true;
            }
        }
        return carriers;
    }

    private Boolean carries(Map<AbstractInsnNode, Boolean> carriers, AbstractInsnNode insn) {
        int op = insn.getOpcode();
        if (insn instanceof IincInsnNode i) return local(carriers, insn, i.var) == null ? null : false;
        if (op >= Opcodes.ILOAD && op <= Opcodes.DLOAD) return local(carriers, insn, ((VarInsnNode) insn).var);
        if (op >= Opcodes.ISTORE && op <= Opcodes.DSTORE || op >= Opcodes.DUP && op <= Opcodes.DUP2_X2 || op >= Opcodes.I2L && op <= Opcodes.I2S) return carried(carriers, insn, 0);
        boolean zero = op == Opcodes.LCMP || op >= Opcodes.FCMPL && op <= Opcodes.DCMPG;
        if (!zero && (op < Opcodes.IADD || op > Opcodes.DMUL) && (op < Opcodes.IREM || op > Opcodes.DREM) && op != Opcodes.IAND && op != Opcodes.LAND) return null;
        Boolean right = carried(carriers, insn, 0), left = carried(carriers, insn, 1);
        if (left == null && right == null) return null;
        // compared with nothing it is still asked for zero
        return zero && (left == null || left) && (right == null || right) && zero(left == null ? 1 : 0, insn);
    }

    private boolean zero(int depth, AbstractInsnNode insn) {
        SourceValue value = stack(insn, depth);
        if (value == null || value.insns.size() != 1) return false;
        int op = value.insns.iterator().next().getOpcode();
        return op == Opcodes.LCONST_0 || op == Opcodes.FCONST_0 || op == Opcodes.DCONST_0;
    }

    private SourceValue stack(AbstractInsnNode insn, int depth) {
        Frame<SourceValue> frame = frames[method.instructions.indexOf(insn)];
        return frame == null || frame.getStackSize() <= depth ? null : frame.getStack(frame.getStackSize() - 1 - depth);
    }

    private Boolean carried(Map<AbstractInsnNode, Boolean> carriers, AbstractInsnNode insn, int depth) {
        return any(carriers, stack(insn, depth));
    }

    private Boolean local(Map<AbstractInsnNode, Boolean> carriers, AbstractInsnNode insn, int var) {
        Frame<SourceValue> frame = frames[method.instructions.indexOf(insn)];
        return frame == null ? null : any(carriers, frame.getLocal(var));
    }

    private static Boolean any(Map<AbstractInsnNode, Boolean> carriers, SourceValue value) {
        Boolean out = null;
        if (value != null) {
            for (AbstractInsnNode by : value.insns) {
                Boolean itself = carriers.get(by);
                if (itself != null) out = out == null ? itself : out && itself;
            }
        }
        return out;
    }

    /** Where each value of the method comes from, or null when it cannot be read. */
    static Frame<SourceValue>[] frames(MethodNode m) {
        int stack = m.maxStack, locals = m.maxLocals;
        m.maxStack += 16; // passes before this one may have made it larger
        m.maxLocals += 16;
        try {
            return new Analyzer<>(new SourceInterpreter()).analyze("mod", m);
        } catch (AnalyzerException | RuntimeException e) {
            return null;
        } finally {
            m.maxStack = stack;
            m.maxLocals = locals;
        }
    }
}
