package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * Mods up to 1.12.2 that ask whether an object is of exactly one class of the game. The object the layer hands them may be a stand-in, a subclass of that
 * class ({@code gui.getClass() == GuiMainMenu.class} was never true for the title screen). Two questions go to the runtime's {@code GameClasses}, which
 * knows the class a stand-in stands for:
 * <ul>
 * <li>two classes compared by {@code ==}, {@code !=} or {@code equals}: a {@code getClass()}, the constant of a game class, or one from elsewhere (a field,
 * a parameter, a list). Two objects are of one class when they stand for the same one;</li>
 * <li>a class looked up in a map, a set or a list, or taken out of it: the stand-in itself first, then the class it stands for.</li>
 * </ul>
 * Every other {@code getClass()} keeps the object's own class: one that makes an instance, reads fields or resources, is compared with one of the mod's
 * own classes, or is put into a collection.
 */
final class GameClassCompares {
    private GameClassCompares() {}

    static final String HELPER = "org/kylebeep/legacyconnector/compat/jdk/GameClasses";
    private static final String CLASS = "Ljava/lang/Class;";
    private static final String TWO = "(Ljava/lang/Object;Ljava/lang/Object;)Z";
    private static final Set<String> LOOKUPS = Set.of("get", "containsKey", "contains", "indexOf", "lastIndexOf", "getInt", "getBoolean", "getFloat", "getDouble", "getLong", "getByte",
            "remove", "removeInt", "removeBoolean", "removeFloat", "removeDouble", "removeLong", "removeByte", "removeAll", "count");

    /** What the analysis knows of a value of type {@code Class}. */
    private static final class Kind extends BasicValue {
        /** A class from a field, a parameter, a call. */
        static final Kind ANY = new Kind();
        /** The answer of {@code getClass()}. */
        static final Kind ASKED = new Kind();
        /** The constant of a class of the game. */
        static final Kind GAME = new Kind();
        /** The constant of any other class: a stand-in stands for none of them. */
        static final Kind OTHER = new Kind();

        private Kind() {
            super(Type.getObjectType("java/lang/Class"));
        }

        @Override
        public boolean equals(Object o) {
            return this == o;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this);
        }
    }

    private static final class Kinds extends BasicInterpreter {
        Kinds() {
            super(Opcodes.ASM9);
        }

        @Override
        public BasicValue newValue(Type type) {
            return type != null && type.getDescriptor().equals(CLASS) ? Kind.ANY : super.newValue(type);
        }

        /** {@code null}: a value that is null on one way is what it is on the other. */
        private static final BasicValue NULL = new BasicValue(NULL_TYPE);

        @Override
        public BasicValue newOperation(AbstractInsnNode insn) throws AnalyzerException {
            if (insn.getOpcode() == Opcodes.ACONST_NULL) return NULL;
            if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Type t && t.getSort() != Type.METHOD) return isGame(t) ? Kind.GAME : Kind.OTHER;
            return super.newOperation(insn);
        }

        @Override
        public BasicValue unaryOperation(AbstractInsnNode insn, BasicValue value) throws AnalyzerException {
            return insn.getOpcode() == Opcodes.CHECKCAST && value instanceof Kind ? value : super.unaryOperation(insn, value);
        }

        @Override
        public BasicValue naryOperation(AbstractInsnNode insn, List<? extends BasicValue> values) throws AnalyzerException {
            return isGetClass(insn) ? Kind.ASKED : super.naryOperation(insn, values);
        }

        @Override
        public BasicValue merge(BasicValue a, BasicValue b) {
            if (a == b || b == NULL && a.isReference()) return a;
            if (a == NULL && b.isReference()) return b;
            if (a instanceof Kind && b instanceof Kind) return Kind.ANY;
            if (a instanceof Kind && b.isReference() || b instanceof Kind && a.isReference()) return BasicValue.REFERENCE_VALUE;
            return super.merge(a, b);
        }
    }

    /** @return the questions changed */
    static int apply(ClassNode node, LegacyVersion version) {
        LegacyVersion shim = version.family();
        if (shim != LegacyVersion.V1_7_10 && shim != LegacyVersion.V1_12_2 || JavaCompatRedirects.runsOutsideTheGame(node.name)) return 0;
        int changed = 0;
        for (MethodNode m : node.methods) changed += apply(node.name, m);
        return changed;
    }

    private static int apply(String owner, MethodNode m) {
        if (!concerned(m)) return 0;
        Frame<BasicValue>[] frames;
        int maxStack = m.maxStack, maxLocals = m.maxLocals;
        try {
            m.maxStack = maxStack + 8; // earlier passes insert calls
            frames = new Analyzer<>(new Kinds()).analyze(owner, m);
        } catch (AnalyzerException | RuntimeException e) {
            return 0;
        } finally {
            m.maxStack = maxStack;
            m.maxLocals = maxLocals;
        }
        AbstractInsnNode[] insns = m.instructions.toArray();
        List<AbstractInsnNode> compares = new ArrayList<>(), lookups = new ArrayList<>();
        for (int i = 0; i < insns.length; i++) {
            Frame<BasicValue> f = frames[i];
            if (f == null || f.getStackSize() < 2) continue;
            BasicValue top = f.getStack(f.getStackSize() - 1);
            if (isCompare(insns[i])) {
                if (asksForGame(f.getStack(f.getStackSize() - 2), top)) compares.add(insns[i]);
            } else if (insns[i] instanceof MethodInsnNode call) {
                if (isLookup(call) && looksUp(top) || pair(call) != null && f.getStackSize() > 2 && looksUp(f.getStack(f.getStackSize() - 2))) lookups.add(call);
            }
        }
        for (AbstractInsnNode insn : compares) rewriteCompare(m, insn);
        for (AbstractInsnNode insn : lookups) rewriteLookup(m, (MethodInsnNode) insn);
        if (!lookups.isEmpty()) m.maxStack += 2;
        return compares.size() + lookups.size();
    }

    /** The walk every method pays for: a question and something of type {@code Class} to ask it with. */
    private static boolean concerned(MethodNode m) {
        boolean compare = false, lookup = false, game = false, asked = false, any = m.desc.contains(CLASS);
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (isCompare(i)) compare = true;
            else if (i instanceof LdcInsnNode ldc) game |= ldc.cst instanceof Type t && isGame(t);
            else if (isGetClass(i)) asked = true;
            else if (i instanceof MethodInsnNode call) {
                lookup |= isLookup(call) || pair(call) != null;
                any |= call.desc.endsWith(CLASS);
            } else if (i instanceof org.objectweb.asm.tree.FieldInsnNode field) any |= field.desc.equals(CLASS);
            else if (i instanceof org.objectweb.asm.tree.TypeInsnNode type) any |= type.desc.equals("java/lang/Class");
        }
        return compare && (game || asked || any) || lookup && (asked || any);
    }

    private static boolean asksForGame(BasicValue a, BasicValue b) {
        if (a == Kind.OTHER || b == Kind.OTHER) return false;
        return a == Kind.ANY && b == Kind.ANY || a == Kind.GAME || b == Kind.GAME || a == Kind.ASKED || b == Kind.ASKED; // an element of an array has no type here: what a getClass() is compared with is a class
    }

    private static boolean looksUp(BasicValue key) {
        return key == Kind.ASKED || key == Kind.ANY;
    }

    private static boolean isCompare(AbstractInsnNode i) {
        int op = i.getOpcode();
        return op == Opcodes.IF_ACMPEQ || op == Opcodes.IF_ACMPNE || i instanceof MethodInsnNode call && (isEquals(call) || isEqualsOrNull(call));
    }

    private static boolean isEquals(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals("equals") && call.desc.equals("(Ljava/lang/Object;)Z")
                && (call.owner.equals("java/lang/Object") || call.owner.equals("java/lang/Class"));
    }

    private static boolean isEqualsOrNull(MethodInsnNode call) {
        if (call.getOpcode() != Opcodes.INVOKESTATIC || !call.desc.equals(TWO)) return false;
        return switch (call.owner) {
            case "java/util/Objects" -> call.name.equals("equals");
            case "com/google/common/base/Objects" -> call.name.equals("equal");
            case "kotlin/jvm/internal/Intrinsics" -> call.name.equals("areEqual");
            default -> false;
        };
    }

    /** A question for one key, or the order to take it out, that a collection of the JDK, Guava or fastutil is asked. */
    private static boolean isLookup(MethodInsnNode call) {
        if (!isCollectionCall(call) || !LOOKUPS.contains(call.name) || !call.desc.startsWith("(Ljava/lang/Object;)")) return false;
        return !call.name.equals("contains") || !call.owner.endsWith("Map") && !call.owner.endsWith("Hashtable"); // there it asks for a value
    }

    /** The type of the collection whose question has a second value after the key ({@code map.getOrDefault(key, other)}), or null for every other call. */
    private static String pair(MethodInsnNode call) {
        if (!isCollectionCall(call)) return null;
        boolean map = call.owner.startsWith("java/util/"), many = call.owner.endsWith("Multimap");
        return switch (call.name + call.desc) {
            case "getOrDefault(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;" -> map ? "java/util/Map" : null;
            case "remove(Ljava/lang/Object;Ljava/lang/Object;)Z" -> map ? "java/util/Map" : many ? "com/google/common/collect/Multimap" : null;
            case "containsEntry(Ljava/lang/Object;Ljava/lang/Object;)Z" -> many ? "com/google/common/collect/Multimap" : null;
            default -> null;
        };
    }

    private static boolean isCollectionCall(MethodInsnNode call) {
        return (call.getOpcode() == Opcodes.INVOKEVIRTUAL || call.getOpcode() == Opcodes.INVOKEINTERFACE)
                && (call.owner.startsWith("java/util/") || call.owner.startsWith("com/google/common/collect/") || call.owner.startsWith("it/unimi/dsi/fastutil/"));
    }

    private static void rewriteCompare(MethodNode m, AbstractInsnNode insn) {
        if (insn instanceof JumpInsnNode jump) {
            m.instructions.insertBefore(jump, helper("same", TWO));
            jump.setOpcode(jump.getOpcode() == Opcodes.IF_ACMPEQ ? Opcodes.IFNE : Opcodes.IFEQ);
        } else {
            m.instructions.set(insn, helper(insn.getOpcode() == Opcodes.INVOKESTATIC ? "equalOrNull" : "equal", TWO));
        }
    }

    private static void rewriteLookup(MethodNode m, MethodInsnNode call) {
        String pair = pair(call);
        if (pair != null) {
            m.instructions.set(call, helper(call.name, "(L" + pair + ";" + call.desc.substring(1)));
            return;
        }
        // container, key -> container, key, the key to ask for -> container, the key to ask for
        InsnList key = new InsnList();
        key.add(new InsnNode(Opcodes.DUP2));
        key.add(helper("key", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
        key.add(new InsnNode(Opcodes.SWAP));
        key.add(new InsnNode(Opcodes.POP));
        m.instructions.insertBefore(call, key);
    }

    private static MethodInsnNode helper(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, name, desc, false);
    }

    private static boolean isGetClass(AbstractInsnNode i) {
        return i instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals("getClass") && call.desc.equals("()" + CLASS);
    }

    /** A class of the shim or a synthesized one: the relocated classes of the game. */
    private static boolean isGame(Type t) {
        return t.getSort() == Type.OBJECT && (t.getInternalName().startsWith("legacyconnector/v") || t.getInternalName().startsWith("legacyconnector_synth/v"));
    }
}
