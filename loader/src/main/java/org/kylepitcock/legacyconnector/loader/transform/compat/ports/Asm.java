package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Small matching and editing helpers for the port fixes. Matching skips labels, line numbers and frames. The transformer writes classes
 * with {@code ClassWriter(0)} (no recomputed maxima or frames), so a fix never adds a branch: logic that needs one goes into a runtime hook
 * ({@code org/kylepitcock/legacyconnector/compat/mods/ports/...}) that the fix calls, and a fix raises {@link #grow} for what it pushes.
 */
public final class Asm {
    public static final String HOOKS = "org/kylepitcock/legacyconnector/compat/mods/ports/";
    public final ClassNode node;
    public final LegacyVersion version;

    Asm(ClassNode node, LegacyVersion version) {
        this.node = node;
        this.version = version;
    }

    /** A Minecraft or Forge class of the shim: {@code mc("net/minecraft/world/World")}. */
    public String mc(String path) {
        return version.linkPrefix() + path;
    }

    /** The descriptor of a shim class. */
    public String mcDesc(String path) {
        return "L" + mc(path) + ";";
    }

    public MethodNode method(String name) {
        MethodNode found = null;
        for (MethodNode m : node.methods) {
            if (!m.name.equals(name)) continue;
            if (found != null) return null; // overloaded: give the descriptor
            found = m;
        }
        return found;
    }

    public MethodNode method(String name, String desc) {
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    public boolean hasField(String name) {
        return node.fields.stream().anyMatch(f -> f.name.equals(name));
    }

    // ------------------------------------------------------------------ matching

    public static boolean real(AbstractInsnNode i) {
        return i != null && i.getOpcode() >= 0;
    }

    public static AbstractInsnNode next(AbstractInsnNode i) {
        do i = i.getNext(); while (i != null && !real(i));
        return i;
    }

    public static AbstractInsnNode prev(AbstractInsnNode i) {
        do i = i.getPrevious(); while (i != null && !real(i));
        return i;
    }

    public static List<AbstractInsnNode> code(MethodNode m) {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (real(i)) out.add(i);
        return out;
    }

    /** Every start of a run of consecutive instructions matching {@code shape}. */
    @SafeVarargs
    public static List<AbstractInsnNode[]> find(MethodNode m, Predicate<AbstractInsnNode>... shape) {
        List<AbstractInsnNode[]> out = new ArrayList<>();
        if (m == null) return out;
        List<AbstractInsnNode> code = code(m);
        outer:
        for (int s = 0; s + shape.length <= code.size(); s++) {
            for (int k = 0; k < shape.length; k++) if (!shape[k].test(code.get(s + k))) continue outer;
            out.add(code.subList(s, s + shape.length).toArray(new AbstractInsnNode[0]));
        }
        return out;
    }

    /** The only run matching {@code shape}, or null when there is none or more than one. */
    @SafeVarargs
    public static AbstractInsnNode[] one(MethodNode m, Predicate<AbstractInsnNode>... shape) {
        List<AbstractInsnNode[]> all = find(m, shape);
        return all.size() == 1 ? all.get(0) : null;
    }

    public static Predicate<AbstractInsnNode> op(int opcode) {
        return i -> i.getOpcode() == opcode;
    }

    public static Predicate<AbstractInsnNode> any() {
        return i -> true;
    }

    public static Predicate<AbstractInsnNode> ldc(Object value) {
        return i -> i instanceof LdcInsnNode l && l.cst.equals(value);
    }

    /** An int constant of any encoding (iconst, bipush, sipush, ldc). */
    public static Predicate<AbstractInsnNode> intConst(int value) {
        return i -> intValue(i) != null && intValue(i) == value;
    }

    public static Integer intValue(AbstractInsnNode i) {
        int op = i.getOpcode();
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) return op - Opcodes.ICONST_0;
        if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH) return ((IntInsnNode) i).operand;
        if (i instanceof LdcInsnNode l && l.cst instanceof Integer n) return n;
        return null;
    }

    public static Predicate<AbstractInsnNode> call(String name) {
        return i -> i instanceof MethodInsnNode c && c.name.equals(name);
    }

    public static Predicate<AbstractInsnNode> call(String name, String desc) {
        return i -> i instanceof MethodInsnNode c && c.name.equals(name) && c.desc.equals(desc);
    }

    /** A call whose owner ends with {@code ownerSuffix} (a shim class is matched by its path below the version prefix). */
    public static Predicate<AbstractInsnNode> callOn(String ownerSuffix, String name) {
        return i -> i instanceof MethodInsnNode c && c.owner.endsWith(ownerSuffix) && c.name.equals(name);
    }

    public static Predicate<AbstractInsnNode> field(String name) {
        return i -> i instanceof FieldInsnNode f && f.name.equals(name);
    }

    public static Predicate<AbstractInsnNode> field(int opcode, String name) {
        return i -> i.getOpcode() == opcode && i instanceof FieldInsnNode f && f.name.equals(name);
    }

    public static Predicate<AbstractInsnNode> type(int opcode, String internalSuffix) {
        return i -> i.getOpcode() == opcode && i instanceof TypeInsnNode t && t.desc.endsWith(internalSuffix);
    }

    public static Predicate<AbstractInsnNode> load(int opcode, int var) {
        return i -> i.getOpcode() == opcode && ((VarInsnNode) i).var == var;
    }

    // ------------------------------------------------------------------ editing

    public static void remove(MethodNode m, AbstractInsnNode... insns) {
        for (AbstractInsnNode i : insns) m.instructions.remove(i);
    }

    public static void replace(MethodNode m, AbstractInsnNode old, AbstractInsnNode... with) {
        InsnList list = new InsnList();
        for (AbstractInsnNode i : with) list.add(i);
        m.instructions.insertBefore(old, list);
        m.instructions.remove(old);
    }

    public static void before(MethodNode m, AbstractInsnNode at, AbstractInsnNode... insns) {
        InsnList list = new InsnList();
        for (AbstractInsnNode i : insns) list.add(i);
        m.instructions.insertBefore(at, list);
    }

    public static void after(MethodNode m, AbstractInsnNode at, AbstractInsnNode... insns) {
        InsnList list = new InsnList();
        for (AbstractInsnNode i : insns) list.add(i);
        m.instructions.insert(at, list);
    }

    /** Inserts at the start of the method (after a constructor's super call when {@code m} is a constructor is not handled: use {@link #before}). */
    public static void head(MethodNode m, AbstractInsnNode... insns) {
        before(m, code(m).get(0), insns);
    }

    /** Inserts before every return of the method. */
    public static int beforeReturns(MethodNode m, java.util.function.Supplier<AbstractInsnNode[]> insns) {
        int n = 0;
        for (AbstractInsnNode i : code(m)) {
            int op = i.getOpcode();
            if (op >= Opcodes.IRETURN && op <= Opcodes.RETURN) {
                before(m, i, insns.get());
                n++;
            }
        }
        return n;
    }

    /** A static call to a runtime hook class {@code HOOKS + hookClass}. */
    public static MethodInsnNode hook(String hookClass, String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS + hookClass, name, desc, false);
    }

    public static VarInsnNode aload(int var) {
        return new VarInsnNode(Opcodes.ALOAD, var);
    }

    public static VarInsnNode iload(int var) {
        return new VarInsnNode(Opcodes.ILOAD, var);
    }

    public static InsnNode insn(int opcode) {
        return new InsnNode(opcode);
    }

    public static LdcInsnNode cst(Object value) {
        return new LdcInsnNode(value);
    }

    /** Raises the method's maximum stack depth and locals by what a fix added. */
    public static void grow(MethodNode m, int stack, int locals) {
        m.maxStack += stack;
        m.maxLocals += locals;
    }

    /**
     * Replaces the whole body with a call to a static hook taking {@code this} (as Object, for an instance method) and every argument, and
     * returning what the method returns. The hook receives mod types as Object: {@code hookDesc} must say so.
     */
    public static void delegate(MethodNode m, String hookClass, String hookName, String hookDesc) {
        boolean isStatic = (m.access & Opcodes.ACC_STATIC) != 0;
        InsnList body = new InsnList();
        int var = 0;
        if (!isStatic) body.add(new VarInsnNode(Opcodes.ALOAD, var++));
        for (org.objectweb.asm.Type t : org.objectweb.asm.Type.getArgumentTypes(m.desc)) {
            body.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), var));
            var += t.getSize();
        }
        body.add(hook(hookClass, hookName, hookDesc));
        org.objectweb.asm.Type ret = org.objectweb.asm.Type.getReturnType(m.desc);
        if (ret.getSort() == org.objectweb.asm.Type.OBJECT || ret.getSort() == org.objectweb.asm.Type.ARRAY) {
            if (!org.objectweb.asm.Type.getReturnType(hookDesc).equals(ret)) body.add(new TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
        }
        body.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        m.instructions.clear();
        m.instructions.add(body);
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        m.maxStack = Math.max(var, 2) + 1;
        m.maxLocals = var;
    }

    /** Replaces the method's only {@code new ...Exception; ...; athrow} with {@code result} (a return). */
    public static boolean throwTo(MethodNode m, AbstractInsnNode... result) {
        if (m == null) return false;
        AbstractInsnNode start = null;
        int throwsSeen = 0;
        for (AbstractInsnNode i : code(m)) {
            if (i.getOpcode() == Opcodes.NEW && ((TypeInsnNode) i).desc.endsWith("Exception") && throwsSeen == 0) start = i;
            if (i.getOpcode() == Opcodes.ATHROW) throwsSeen++;
        }
        if (start == null || throwsSeen != 1) return false;
        List<AbstractInsnNode> range = new ArrayList<>();
        for (AbstractInsnNode i = start; ; i = i.getNext()) {
            if (real(i)) range.add(i);
            if (i.getOpcode() == Opcodes.ATHROW) break;
        }
        before(m, start, result);
        for (AbstractInsnNode i : range) m.instructions.remove(i);
        return true;
    }
}
