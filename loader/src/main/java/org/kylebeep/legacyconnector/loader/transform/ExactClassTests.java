package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * {@code x.getClass() == Some.class}, by {@code ==}, {@code !=} or {@code equals}, where the object's class today is not the one the mod's version had: only
 * there the {@code getClass()} asks a helper's {@code classOf(Object)}. The answer may be kept in a variable and compared with several classes. A
 * {@code getClass()} that is used for anything else as well (a key, a cast, a name) keeps the object's own class.
 */
final class ExactClassTests {
    private ExactClassTests() {}

    /** @param constants the classes whose tests are meant; @param helper the class with {@code static Class classOf(Object)}; @return the calls changed */
    static int apply(ClassNode node, Set<String> constants, String helper) {
        int changed = 0;
        for (MethodNode m : node.methods) changed += apply(node.name, m, constants, helper);
        return changed;
    }

    private static int apply(String owner, MethodNode m, Set<String> constants, String helper) {
        if (m.instructions == null || m.instructions.size() == 0) return 0;
        boolean asked = false, constant = false;
        for (AbstractInsnNode i : m.instructions) {
            if (isGetClass(i)) asked = true;
            else if (isConstant(i, constants)) constant = true;
        }
        if (!asked || !constant) return 0;
        Uses uses = new Uses();
        int maxStack = m.maxStack;
        try {
            m.maxStack = maxStack + 8; // earlier passes insert calls
            new Analyzer<>(uses).analyze(owner, m);
        } catch (AnalyzerException | RuntimeException e) {
            return 0;
        } finally {
            m.maxStack = maxStack;
        }
        Set<AbstractInsnNode> marked = new HashSet<>();
        for (List<? extends SourceValue> pair : uses.compares.values()) {
            uses.compared(pair.get(0), pair.get(1), constants, marked);
            uses.compared(pair.get(1), pair.get(0), constants, marked);
        }
        marked.removeAll(uses.otherwise);
        for (AbstractInsnNode call : marked) {
            m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "classOf", "(Ljava/lang/Object;)Ljava/lang/Class;", false));
        }
        return marked.size();
    }

    /** Where each {@code getClass()} goes: a copy in a variable is the call itself. */
    private static final class Uses extends SourceInterpreter {
        /** The two sides of each comparison; the last visit of an instruction sees all that reaches it. */
        final Map<AbstractInsnNode, List<? extends SourceValue>> compares = new HashMap<>();
        final Set<AbstractInsnNode> otherwise = new HashSet<>();

        Uses() {
            super(Opcodes.ASM9);
        }

        private void used(SourceValue value) {
            for (AbstractInsnNode i : value.insns) if (isGetClass(i)) otherwise.add(i);
        }

        /** Marks the {@code getClass()} calls of {@code value} when {@code other} is one of the constants; compared with something that is no class constant they are used otherwise. */
        void compared(SourceValue value, SourceValue other, Set<String> constants, Set<AbstractInsnNode> marked) {
            boolean classes = !other.insns.isEmpty(), meant = classes;
            for (AbstractInsnNode o : other.insns) {
                classes &= o instanceof LdcInsnNode ldc && ldc.cst instanceof Type;
                meant &= isConstant(o, constants);
            }
            if (!classes) used(value);
            if (!meant || value.insns.isEmpty()) return;
            List<AbstractInsnNode> calls = new ArrayList<>();
            for (AbstractInsnNode v : value.insns) {
                if (!isGetClass(v)) return;
                calls.add(v);
            }
            marked.addAll(calls);
        }

        @Override
        public SourceValue copyOperation(AbstractInsnNode insn, SourceValue value) {
            return value;
        }

        @Override
        public SourceValue unaryOperation(AbstractInsnNode insn, SourceValue value) {
            used(value);
            return super.unaryOperation(insn, value);
        }

        @Override
        public SourceValue binaryOperation(AbstractInsnNode insn, SourceValue a, SourceValue b) {
            if (GameClassCompares.isCompare(insn)) {
                compares.put(insn, List.of(a, b));
            } else {
                used(a);
                used(b);
            }
            return super.binaryOperation(insn, a, b);
        }

        @Override
        public SourceValue ternaryOperation(AbstractInsnNode insn, SourceValue a, SourceValue b, SourceValue c) {
            used(a);
            used(b);
            used(c);
            return super.ternaryOperation(insn, a, b, c);
        }

        @Override
        public SourceValue naryOperation(AbstractInsnNode insn, List<? extends SourceValue> values) {
            if (GameClassCompares.isCompare(insn)) compares.put(insn, List.copyOf(values));
            else values.forEach(this::used);
            return super.naryOperation(insn, values);
        }
    }

    static boolean isGetClass(AbstractInsnNode i) {
        return GameClassCompares.isGetClass(i);
    }

    private static boolean isConstant(AbstractInsnNode i, Set<String> constants) {
        return i instanceof LdcInsnNode ldc && ldc.cst instanceof Type t && t.getSort() == Type.OBJECT && constants.contains(t.getInternalName());
    }
}
