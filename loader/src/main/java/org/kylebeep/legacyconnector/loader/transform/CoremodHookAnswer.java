package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * What a patched method does on each answer of a hook that says true or false: the instructions after the call are followed once for each answer, over jumps
 * and constants, until the method returns or reaches something else (then it goes on). So it does not matter how the transformer wrote it down: a return of
 * its own, a jump to a return the method already had, the condition the other way round.
 */
final class CoremodHookAnswer {
    private static final int STEPS = 64;

    private final List<AbstractInsnNode> insns = new ArrayList<>();
    private final Map<LabelNode, Integer> labels = new IdentityHashMap<>();

    private CoremodHookAnswer(MethodNode m) {
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof LabelNode l) labels.put(l, insns.size());
            else if (insn.getOpcode() >= 0) insns.add(insn);
        }
    }

    /**
     * The op ({@link CoremodHookDiscovery.Hook#combineOp()}) for the hook called at instruction {@code call}, or "" when its answer does not decide whether the
     * method returns. {@code goesOn}: the first instruction after the call that is the method's own; reaching it, the method goes on.
     */
    static String op(MethodNode m, int call, int goesOn) {
        char returns = m.desc.charAt(m.desc.indexOf(')') + 1);
        CoremodHookAnswer after = new CoremodHookAnswer(m);
        String yes = after.returned(call + 1, goesOn, "1"), no = after.returned(call + 1, goesOn, "0");
        if (yes == null && no == null) return "";
        if (returns == 'V' || returns == 'L' || returns == '[') return yes == null ? CoremodHookDiscovery.RETURNS_ON_FALSE : "";
        if (returns == 'Z' && "1".equals(yes) && "0".equals(no)) return CoremodHookDiscovery.ANSWERS + "itself";
        return CoremodHookDiscovery.ANSWERS + (yes == null ? "" : "true:" + yes) + (yes != null && no != null ? "," : "") + (no == null ? "" : "false:" + no);
    }

    /** What the method returned with {@code answer} on the stack ("" for nothing), or null when it went on. */
    private String returned(int from, int goesOn, String answer) {
        Deque<String> stack = new ArrayDeque<>();
        Map<Integer, String> locals = new HashMap<>();
        stack.push(answer);
        int at = from;
        for (int step = 0; step < STEPS && at != goesOn && at < insns.size(); step++) {
            AbstractInsnNode insn = insns.get(at++);
            int op = insn.getOpcode();
            switch (op) {
                case Opcodes.NOP -> {}
                case Opcodes.ACONST_NULL -> stack.push("null");
                case Opcodes.ICONST_M1, Opcodes.ICONST_0, Opcodes.ICONST_1, Opcodes.ICONST_2, Opcodes.ICONST_3, Opcodes.ICONST_4, Opcodes.ICONST_5 ->
                    stack.push(String.valueOf(op - Opcodes.ICONST_0));
                case Opcodes.LCONST_0, Opcodes.LCONST_1 -> stack.push(String.valueOf(op - Opcodes.LCONST_0));
                case Opcodes.FCONST_0, Opcodes.FCONST_1, Opcodes.FCONST_2 -> stack.push(String.valueOf(op - Opcodes.FCONST_0));
                case Opcodes.DCONST_0, Opcodes.DCONST_1 -> stack.push(String.valueOf(op - Opcodes.DCONST_0));
                case Opcodes.BIPUSH, Opcodes.SIPUSH -> stack.push(String.valueOf(((IntInsnNode) insn).operand));
                case Opcodes.LDC -> {
                    if (!(((LdcInsnNode) insn).cst instanceof Number n)) return null;
                    stack.push(n.toString());
                }
                case Opcodes.ISTORE -> {
                    if (stack.isEmpty()) return null;
                    locals.put(((VarInsnNode) insn).var, stack.pop());
                }
                case Opcodes.ILOAD -> {
                    String known = locals.get(((VarInsnNode) insn).var);
                    if (known == null) return null;
                    stack.push(known);
                }
                case Opcodes.DUP -> {
                    if (stack.isEmpty()) return null;
                    stack.push(stack.peek());
                }
                case Opcodes.POP -> {
                    if (stack.isEmpty()) return null;
                    stack.pop();
                }
                case Opcodes.IAND, Opcodes.IOR, Opcodes.IXOR -> {
                    if (stack.size() < 2) return null;
                    int b = Integer.parseInt(stack.pop()), a = Integer.parseInt(stack.pop());
                    stack.push(String.valueOf(op == Opcodes.IAND ? a & b : op == Opcodes.IOR ? a | b : a ^ b));
                }
                case Opcodes.GOTO -> at = labels.get(((JumpInsnNode) insn).label);
                case Opcodes.IFEQ, Opcodes.IFNE -> {
                    if (stack.isEmpty()) return null;
                    if (stack.pop().equals("0") == (op == Opcodes.IFEQ)) at = labels.get(((JumpInsnNode) insn).label);
                }
                case Opcodes.RETURN -> {
                    return "";
                }
                case Opcodes.IRETURN, Opcodes.LRETURN, Opcodes.FRETURN, Opcodes.DRETURN, Opcodes.ARETURN -> {
                    return stack.isEmpty() ? null : stack.pop();
                }
                default -> {
                    return null;
                }
            }
        }
        return null;
    }
}
