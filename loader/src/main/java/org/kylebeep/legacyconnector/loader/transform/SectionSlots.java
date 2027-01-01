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
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Worlds up to 1.17 were 0..255 high, and a mod that keeps something of its own for each 16 high section of a chunk keeps it in an array of sixteen, read
 * and written at {@code y >> 4}. Today's overworld reaches from -64 to 319: the index is -4 or 16, and the mod stops with an
 * {@code ArrayIndexOutOfBoundsException} (a tick handler that fails every tick is switched off in the end, with everything it does in the other heights).
 * The chunk's own section array has its own passes ({@link SectionArrayRewriter}, {@link ChunkSectionIndexRewriter}).
 *
 * <p>Rules, both only for an array with sixteen entries:</p>
 * <ul>
 * <li>A private array field that only ever gets a {@code new T[16]} and never leaves the class's own reads and writes of entries: the array is made with
 * room for the sections outside 0..15, every read and write of an entry finds them there, and {@code length} stays 16 for the mod. So what the mod puts
 * in below 0 is there when it reads it. A loop over the length (which saves the array, say) sees the sixteen it always saw: the saved form is as before,
 * and what belongs to the other heights is not in it.</li>
 * <li>Any other array read or written at an index that is an {@code >> 4} (or {@code / 16}): outside the array there is nothing (null, 0, false), and nothing is put there.</li>
 * </ul>
 * <p>Left alone are classes that catch the exception themselves.</p>
 */
final class SectionSlots {
    static final String HELPER = "org/kylebeep/legacyconnector/core/SectionSlots";
    private static final int SECTIONS = 16;

    private SectionSlots() {}

    private record Access(MethodNode method, AbstractInsnNode insn, Type array, String field, boolean bySection) {}

    /** Number of array reads and writes rewritten in the class. */
    static int apply(ClassNode node) {
        boolean shifts = false;
        for (MethodNode m : node.methods) {
            for (TryCatchBlockNode t : m.tryCatchBlocks) if (t.type != null && t.type.endsWith("IndexOutOfBoundsException")) return 0;
            shifts |= mentionsSlot(m);
        }
        if (!shifts) return 0;

        Map<String, Type> kept = new HashMap<>(); // private array fields that stay in the class
        boolean nest = node.nestHostClass != null || node.nestMembers != null && !node.nestMembers.isEmpty(); // those read each other's private fields
        for (FieldNode f : node.fields) if (!nest && (f.access & Opcodes.ACC_PRIVATE) != 0 && f.desc.startsWith("[")) kept.put(f.name, Type.getType(f.desc));
        List<Access> accesses = new ArrayList<>();
        Map<AbstractInsnNode, String> allocations = new HashMap<>(), lengths = new HashMap<>();
        Map<AbstractInsnNode, MethodNode> owners = new HashMap<>();
        Set<String> written = new HashSet<>();
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            boolean slot = mentionsSlot(m), field = false;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null && !field; in = in.getNext()) field = own(in, node, kept) != null;
            if (!slot && !field) continue;
            Frame<SourceValue>[] frames;
            try {
                frames = new Analyzer<>(new Origins()).analyze(node.name, m);
            } catch (AnalyzerException | RuntimeException e) {
                if (!field) continue;
                kept.clear(); // one method of the class cannot be read: no field is known to stay in it
                continue;
            }
            AbstractInsnNode[] insns = m.instructions.toArray();
            Map<AbstractInsnNode, String> made = new HashMap<>();
            for (int i = 0; i < insns.length; i++) {
                if (!(insns[i] instanceof FieldInsnNode f) || frames[i] == null || own(f, node, kept) == null) continue;
                if (f.getOpcode() != Opcodes.PUTFIELD && f.getOpcode() != Opcodes.PUTSTATIC) continue;
                written.add(f.name);
                for (AbstractInsnNode from : top(frames[i], 0).insns) {
                    if (from.getOpcode() == Opcodes.ACONST_NULL) continue;
                    String other = sixteen(from) ? made.putIfAbsent(from, f.name) : null;
                    if (!sixteen(from) || other != null) kept.remove(f.name);
                    if (other != null) kept.remove(other); // one array in two fields
                }
            }
            for (int i = 0; i < insns.length; i++) {
                Frame<SourceValue> f = frames[i];
                AbstractInsnNode in = insns[i];
                int op = in.getOpcode();
                if (f == null || op < 0) continue;
                int array = reads(op) ? 1 : writes(op) ? 2 : -1;
                if (array >= 0) {
                    SourceValue from = top(f, array);
                    boolean bySection = section(top(f, array - 1));
                    String name = only(from, node, kept, made);
                    Type type = name != null ? kept.get(name) : type(from);
                    if (name == null) escape(from, node, kept, made);
                    if (type != null && !chunks(type)) accesses.add(new Access(m, in, type, name, bySection));
                    if (op == Opcodes.AASTORE) escape(top(f, 0), node, kept, made);
                } else if (op == Opcodes.ARRAYLENGTH) {
                    String name = only(top(f, 0), node, kept, made);
                    if (name == null) escape(top(f, 0), node, kept, made);
                    else lengths.put(in, name);
                } else if (op == Opcodes.PUTFIELD || op == Opcodes.PUTSTATIC) {
                    if (own(in, node, kept) == null) escape(top(f, 0), node, kept, made);
                    else if (only(top(f, 0), node, kept, made) == null) {
                        for (AbstractInsnNode from : top(f, 0).insns) if (own(from, node, kept) != null) kept.remove(own(from, node, kept));
                    }
                } else {
                    for (int k = taken(in, f) - 1; k >= 0; k--) escape(top(f, k), node, kept, made);
                }
                owners.put(in, m);
            }
            allocations.putAll(made);
        }
        kept.keySet().retainAll(written);
        Set<String> grown = new HashSet<>();
        for (Access a : accesses) if (a.field != null && a.bySection && kept.containsKey(a.field)) grown.add(a.field);

        int changed = 0;
        for (Access a : accesses) {
            boolean own = a.field != null && grown.contains(a.field);
            if (!own && !a.bySection) continue;
            replace(a, own ? "" : "OrNothing");
            changed++;
        }
        allocations.forEach((in, field) -> {
            if (!grown.contains(field)) return;
            owners.get(in).instructions.insertBefore(in, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "room", "(I)I", false));
        });
        lengths.forEach((in, field) -> {
            if (!grown.contains(field)) return;
            InsnList out = new InsnList();
            out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "length", "(Ljava/lang/Object;)I", false));
            owners.get(in).instructions.insert(in, out);
            owners.get(in).instructions.remove(in);
        });
        return changed;
    }

    private static void replace(Access a, String kind) {
        Type element = a.array.getDimensions() > 1 ? Type.getType(a.array.getDescriptor().substring(1)) : a.array.getElementType();
        boolean object = element.getSort() == Type.OBJECT || element.getSort() == Type.ARRAY;
        String array = object ? "[Ljava/lang/Object;" : a.array.getDescriptor(), value = object ? "Ljava/lang/Object;" : element.getDescriptor();
        InsnList out = new InsnList();
        if (writes(a.insn.getOpcode())) {
            out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "set" + kind, "(" + array + "I" + value + ")V", false));
        } else {
            out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "get" + kind, "(" + array + "I)" + value, false));
            if (object && !element.getInternalName().equals("java/lang/Object")) out.add(new TypeInsnNode(Opcodes.CHECKCAST, element.getInternalName()));
        }
        a.method.instructions.insertBefore(a.insn, out);
        a.method.instructions.remove(a.insn);
    }

    /** A shift by 4 and an array entry somewhere after it: the cheap look before the analysis. */
    private static boolean mentionsSlot(MethodNode m) {
        boolean shift = false;
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            shift |= shiftBy4(in);
            if (shift && (reads(in.getOpcode()) || writes(in.getOpcode()))) return true;
        }
        return false;
    }

    /** {@code y >> 4}, {@code y >>> 4} or {@code y / 16}. */
    private static boolean shiftBy4(AbstractInsnNode in) {
        if (in.getOpcode() == Opcodes.IDIV) return real(in.getPrevious()) instanceof IntInsnNode by && by.operand == 16;
        return (in.getOpcode() == Opcodes.ISHR || in.getOpcode() == Opcodes.IUSHR) && real(in.getPrevious()) != null && real(in.getPrevious()).getOpcode() == Opcodes.ICONST_4;
    }

    private static AbstractInsnNode real(AbstractInsnNode in) {
        while (in != null && in.getOpcode() < 0 && in.getType() != AbstractInsnNode.LABEL) in = in.getPrevious();
        return in;
    }

    /** Whether the index is the number of a section wherever it comes from. */
    private static boolean section(SourceValue index) {
        if (index.insns.isEmpty()) return false;
        for (AbstractInsnNode from : index.insns) if (!shiftBy4(from)) return false;
        return true;
    }

    private static boolean sixteen(AbstractInsnNode in) {
        if (in.getOpcode() != Opcodes.ANEWARRAY && in.getOpcode() != Opcodes.NEWARRAY) return false;
        return real(in.getPrevious()) instanceof IntInsnNode size && size.getOpcode() == Opcodes.BIPUSH && size.operand == SECTIONS;
    }

    /** The name of the class's own kept field the instruction reads or writes, or null. */
    private static String own(AbstractInsnNode in, ClassNode node, Map<String, Type> kept) {
        return in instanceof FieldInsnNode f && f.owner.equals(node.name) && kept.containsKey(f.name) && f.desc.equals(kept.get(f.name).getDescriptor()) ? f.name : null;
    }

    private static String fieldOf(AbstractInsnNode from, ClassNode node, Map<String, Type> kept, Map<AbstractInsnNode, String> made) {
        String name = made.get(from);
        return name != null ? kept.containsKey(name) ? name : null : own(from, node, kept);
    }

    /** The one kept field every origin of the array is, or null. */
    private static String only(SourceValue v, ClassNode node, Map<String, Type> kept, Map<AbstractInsnNode, String> made) {
        String one = null;
        for (AbstractInsnNode from : v.insns) {
            String name = fieldOf(from, node, kept, made);
            if (name == null || one != null && !one.equals(name)) return null;
            one = name;
        }
        return one;
    }

    private static void escape(SourceValue v, ClassNode node, Map<String, Type> kept, Map<AbstractInsnNode, String> made) {
        for (AbstractInsnNode from : v.insns) {
            String name = fieldOf(from, node, kept, made);
            if (name != null) kept.remove(name);
        }
    }

    /** The array's type as its origins declare it; null when they do not, or differ. */
    private static Type type(SourceValue v) {
        Type one = null;
        for (AbstractInsnNode from : v.insns) {
            Type t = from instanceof FieldInsnNode f ? Type.getType(f.desc)
                    : from instanceof MethodInsnNode c ? Type.getReturnType(c.desc)
                    : from instanceof TypeInsnNode c && c.getOpcode() == Opcodes.CHECKCAST ? Type.getObjectType(c.desc) : null;
            if (t == null || t.getSort() != Type.ARRAY || one != null && !one.equals(t)) return null;
            one = t;
        }
        return one;
    }

    private static boolean chunks(Type array) {
        return array.getDescriptor().endsWith("/ExtendedBlockStorage;") || array.getDescriptor().endsWith("/LevelChunkSection;");
    }

    private static boolean reads(int op) {
        return op >= Opcodes.IALOAD && op <= Opcodes.SALOAD;
    }

    private static boolean writes(int op) {
        return op >= Opcodes.IASTORE && op <= Opcodes.SASTORE;
    }

    private static SourceValue top(Frame<SourceValue> f, int down) {
        return f.getStack(f.getStackSize() - 1 - down);
    }

    /** How many values the instruction takes in which an array could leave (the copying ones hand their origins on). */
    private static int taken(AbstractInsnNode in, Frame<SourceValue> f) {
        if (in instanceof MethodInsnNode c) return Type.getArgumentTypes(c.desc).length + (c.getOpcode() == Opcodes.INVOKESTATIC ? 0 : 1);
        if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode c) return Type.getArgumentTypes(c.desc).length;
        return switch (in.getOpcode()) {
            case Opcodes.ARETURN, Opcodes.CHECKCAST, Opcodes.INSTANCEOF, Opcodes.ATHROW, Opcodes.MONITORENTER, Opcodes.MONITOREXIT, Opcodes.GETFIELD -> 1;
            case Opcodes.IF_ACMPEQ, Opcodes.IF_ACMPNE -> 2;
            default -> 0;
        };
    }

    /**
     * Where a value was made, through every local and copy of it, as far as the rules above ask: the arrays and the section numbers. Everything else has one
     * origin, and so has each field, each array type and every shift: with an origin for each instruction, a long method with many branches (a mod's
     * renderer) would gather thousands of them for each local and take hours.
     */
    private static final class Origins extends SourceInterpreter {
        private static final SourceValue ELSE = new SourceValue(1, new LabelNode()), WIDE = new SourceValue(2, new LabelNode());
        private final Map<String, SourceValue> known = new HashMap<>();

        Origins() {
            super(Opcodes.ASM9);
        }

        private SourceValue origin(AbstractInsnNode in, SourceValue made) {
            if (made == null) return null;
            if (sixteen(in)) return made;
            String key = in.getOpcode() == Opcodes.ACONST_NULL ? "null" : shiftBy4(in) ? "section" : null;
            if (in instanceof FieldInsnNode f && f.desc.startsWith("[")) key = f.owner + '.' + f.name + ' ' + f.desc;
            else if (in instanceof MethodInsnNode c && c.desc.contains(")[")) key = c.desc.substring(c.desc.indexOf(')'));
            else if (in instanceof TypeInsnNode c && c.getOpcode() == Opcodes.CHECKCAST && c.desc.startsWith("[")) key = c.desc;
            return key != null ? known.computeIfAbsent(key, k -> made) : made.size == 2 ? WIDE : ELSE;
        }

        @Override
        public SourceValue newOperation(AbstractInsnNode insn) {
            return origin(insn, super.newOperation(insn));
        }

        @Override
        public SourceValue unaryOperation(AbstractInsnNode insn, SourceValue value) {
            return origin(insn, super.unaryOperation(insn, value));
        }

        @Override
        public SourceValue binaryOperation(AbstractInsnNode insn, SourceValue value1, SourceValue value2) {
            return origin(insn, super.binaryOperation(insn, value1, value2));
        }

        @Override
        public SourceValue ternaryOperation(AbstractInsnNode insn, SourceValue value1, SourceValue value2, SourceValue value3) {
            return origin(insn, super.ternaryOperation(insn, value1, value2, value3));
        }

        @Override
        public SourceValue naryOperation(AbstractInsnNode insn, List<? extends SourceValue> values) {
            return origin(insn, super.naryOperation(insn, values));
        }

        @Override
        public SourceValue newParameterValue(boolean isInstanceMethod, int local, Type type) {
            return type.getSize() == 2 ? WIDE : ELSE;
        }

        @Override
        public SourceValue newExceptionValue(TryCatchBlockNode handler, Frame<SourceValue> frame, Type type) {
            return ELSE;
        }

        @Override
        public SourceValue copyOperation(AbstractInsnNode insn, SourceValue value) {
            return value;
        }
    }
}
