package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.Interpreter;
import org.objectweb.asm.tree.analysis.Value;

/**
 * The world's time up to 1.5.2 was a clock that never stood: the world counted it up each tick, and no rule could stop it ({@code doDaylightCycle} came with
 * 1.6). Mods used it for both things it was: the time of day, and the count of ticks (RedPower's conductors work their voltage out when it has changed, other
 * mods keep the time of their last run). Where the rule is off today, the second use stands still or, worse, lets one half of a machine run on without the other.
 *
 * <p>So each call is told apart by what the mod does with the number: divided by a day's length or handed to the sky it is the time of day and stays the
 * game's; any other use reads the clock that runs on ({@code OldClock}, runtime side), which equals the time of day while the day runs. A question whether one
 * moment of the day has come ({@code time % 24000 == x}) is one for the running clock too: once a day it came, also where the sky stands. Where one number
 * serves both uses the running clock wins, for it is the one machines need.
 *
 * <p>1.2.5 and older had one number for both, and it is the world's age here, which always runs; there only the uses as the time of day are turned to the
 * time the sky shows (they differ since the first night slept through).
 */
final class OldClockPass {
    static final String CLOCK = "org/kylebeep/legacyconnector/v1_6_4/bridge/OldClock";
    static final String WORLD = "legacyconnector/v1_7_10/net/minecraft/world/World";
    static final String PROVIDER = "legacyconnector/v1_7_10/net/minecraft/world/WorldProvider";
    static final String INFO = "legacyconnector/v1_7_10/net/minecraft/world/storage/WorldInfo";
    private static final Set<String> SKY = Set.of("setWorldTime", "calculateCelestialAngle", "getMoonPhase");
    private static final int DAY = 24000;

    private OldClockPass() {}

    static boolean handles(LegacyVersion version) {
        return version == LegacyVersion.V1_4_7 || version == LegacyVersion.V1_5_2;
    }

    /** @param oneTime the jar is for 1.2.5 or older, where the world's age and its time were one number */
    static int apply(ClassNode node, Hierarchy h, boolean oneTime) {
        int changed = 0;
        if (true) return 0;
        for (MethodNode method : node.methods) {
            Map<MethodInsnNode, String> asked = new IdentityHashMap<>();
            List<MethodInsnNode> order = new ArrayList<>();
            for (AbstractInsnNode n : method.instructions) {
                if (!(n instanceof MethodInsnNode m) || !m.desc.equals("()J")) continue;
                String helper = helper(m, h, oneTime);
                if (helper == null) continue;
                asked.put(m, helper);
                order.add(m);
            }
            if (asked.isEmpty()) continue;
            Map<MethodInsnNode, Use> uses = uses(node.name, method, asked.keySet());
            for (MethodInsnNode m : order) {
                Use use = uses == null ? null : uses.get(m);
                boolean sky = use != null && use.sky && !use.ticks;
                if (sky != asked.get(m).equals("day")) continue;
                m.setOpcode(Opcodes.INVOKESTATIC);
                m.owner = CLOCK;
                m.name = asked.get(m);
                m.desc = "(Ljava/lang/Object;)J";
                m.itf = false;
                changed++;
            }
        }
        return changed;
    }

    /** The helper a question for the time may be turned to, or null for any other call. */
    private static String helper(MethodInsnNode m, Hierarchy h, boolean oneTime) {
        boolean above = m.getOpcode() == Opcodes.INVOKESPECIAL;
        if (m.getOpcode() != Opcodes.INVOKEVIRTUAL && !above) return null;
        if (oneTime) return !above && m.name.equals("getTotalWorldTime") && is(m.owner, WORLD, h) ? "day" : null;
        if (!m.name.equals("getWorldTime")) return null;
        if (above) return ownBase(m, h) ? "ofProviderItself" : null; // a dimension that adds to the time the game gives it
        return is(m.owner, WORLD, h) ? "of" : is(m.owner, PROVIDER, h) ? "ofProvider" : is(m.owner, INFO, h) ? "ofInfo" : null;
    }

    private static boolean is(String owner, String shim, Hierarchy h) {
        return owner.equals(shim) || h != null && h.isSubclassOf(owner, shim);
    }

    /** Whether a super call reaches the shim's own provider, no class of a mod on the way answering. */
    private static boolean ownBase(MethodInsnNode m, Hierarchy h) {
        Set<String> seen = new HashSet<>();
        for (String c = m.owner; c != null && seen.add(c); ) {
            if (c.equals(PROVIDER)) return true;
            ClassInfo info = h == null ? null : h.find(c);
            if (info == null || info.hasMethod(m.name, m.desc)) return false;
            c = info.superName;
        }
        return false;
    }

    /** What becomes of the number of one call. */
    private static final class Use {
        /** Used as the time of day. */
        boolean sky;
        /** Used as a count of ticks (or for a moment of the day, where nothing in the method reads the time of day). */
        boolean ticks;
        boolean moment;
    }

    /** How the number has been worked on since the call. */
    private enum Kind { PLAIN, REMAINDER, PART }

    /** A value on its way through the method: the calls it comes from, what was done to it, and the number when it is a constant. */
    private record Time(int size, Set<MethodInsnNode> from, Kind kind, Long constant) implements Value {
        @Override
        public int getSize() {
            return size;
        }

        Time sized(int size) {
            return new Time(size, from, kind, constant);
        }
    }

    private static Map<MethodInsnNode, Use> uses(String owner, MethodNode method, Set<MethodInsnNode> asked) {
        Frame<Time>[] frames;
        int stack = method.maxStack, locals = method.maxLocals;
        method.maxStack += 8; // passes before this one may have put more on the stack than the class file says
        method.maxLocals += 8;
        try {
            frames = new Analyzer<>(new Follow(asked)).analyze(owner, method);
        } catch (AnalyzerException | RuntimeException e) {
            return null; // as a count of ticks
        } finally {
            method.maxStack = stack;
            method.maxLocals = locals;
        }
        Map<MethodInsnNode, Use> uses = new IdentityHashMap<>();
        for (MethodInsnNode m : asked) uses.put(m, new Use());
        for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
            Frame<Time> frame = frames[method.instructions.indexOf(n)];
            if (frame == null || n.getOpcode() < 0) continue;
            int op = n.getOpcode();
            if (op >= Opcodes.ILOAD && op <= Opcodes.ALOAD || op >= Opcodes.ISTORE && op <= Opcodes.ASTORE || op >= Opcodes.POP && op <= Opcodes.SWAP || op == Opcodes.IINC
                    || op >= Opcodes.IADD && op <= Opcodes.DREM || op >= Opcodes.INEG && op <= Opcodes.DNEG
                    || op >= Opcodes.ISHL && op <= Opcodes.LXOR || op >= Opcodes.I2L && op <= Opcodes.I2S
                    || n instanceof MethodInsnNode math && math.owner.equals("java/lang/Math")) continue; // the number goes on in the result
            int taken = taken(n);
            for (int i = 0; i < taken && i < frame.getStackSize(); i++) {
                Time value = frame.getStack(frame.getStackSize() - 1 - i);
                if (value.from.isEmpty()) continue;
                for (MethodInsnNode m : value.from) note(uses.get(m), value.kind, n);
            }
        }
        for (Use use : uses.values()) if (use.moment && !use.sky) use.ticks = true;
        return uses;
    }


    private static void note(Use use, Kind kind, AbstractInsnNode n) {
        if (kind == Kind.PLAIN) {
            if (n instanceof MethodInsnNode m && SKY.contains(m.name)) use.sky = true;
            else use.ticks = true;
        } else if (kind == Kind.REMAINDER && moment(n)) {
            use.moment = true;
        } else {
            use.sky = true;
        }
    }

    /** Whether a comparison only asks for equality. */
    private static boolean moment(AbstractInsnNode n) {
        int op = n.getOpcode();
        if (op == Opcodes.LCMP) {
            AbstractInsnNode next = n.getNext();
            while (next != null && next.getOpcode() < 0) next = next.getNext();
            return next != null && (next.getOpcode() == Opcodes.IFEQ || next.getOpcode() == Opcodes.IFNE);
        }
        return op == Opcodes.IFEQ || op == Opcodes.IFNE || op == Opcodes.IF_ICMPEQ || op == Opcodes.IF_ICMPNE;
    }

    /** How many values an instruction that ends a number's way takes from the stack. */
    private static int taken(AbstractInsnNode n) {
        int op = n.getOpcode();
        if (n instanceof MethodInsnNode m) return Type.getArgumentTypes(m.desc).length + (op == Opcodes.INVOKESTATIC ? 0 : 1);
        if (n instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) return Type.getArgumentTypes(d.desc).length;
        if (op >= Opcodes.IASTORE && op <= Opcodes.SASTORE) return 3;
        if (op >= Opcodes.IALOAD && op <= Opcodes.SALOAD || op >= Opcodes.LCMP && op <= Opcodes.DCMPG || op >= Opcodes.IF_ICMPEQ && op <= Opcodes.IF_ACMPNE || op == Opcodes.PUTFIELD) return 2;
        if (op >= Opcodes.IFEQ && op <= Opcodes.IFLE || op == Opcodes.TABLESWITCH || op == Opcodes.LOOKUPSWITCH || op >= Opcodes.IRETURN && op <= Opcodes.ARETURN
                || op == Opcodes.PUTSTATIC || op == Opcodes.NEWARRAY || op == Opcodes.ANEWARRAY) return 1;
        if (n instanceof org.objectweb.asm.tree.MultiANewArrayInsnNode a) return a.dims;
        return 0;
    }

    private static final class Follow extends Interpreter<Time> {
        private final Set<MethodInsnNode> asked;

        Follow(Set<MethodInsnNode> asked) {
            super(Opcodes.ASM9);
            this.asked = asked;
        }

        private static Time other(int size) {
            return new Time(size, Set.of(), Kind.PLAIN, null);
        }

        @Override
        public Time newValue(Type type) {
            return type == Type.VOID_TYPE ? null : other(type == null ? 1 : type.getSize());
        }

        @Override
        public Time newOperation(AbstractInsnNode n) {
            int op = n.getOpcode();
            if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) return constant(1, op - Opcodes.ICONST_0);
            if (op == Opcodes.LCONST_0 || op == Opcodes.LCONST_1) return constant(2, op - Opcodes.LCONST_0);
            if (n instanceof IntInsnNode push) return constant(1, push.operand);
            if (n instanceof LdcInsnNode literal) {
                if (literal.cst instanceof Integer i) return constant(1, i);
                if (literal.cst instanceof Long l) return constant(2, l);
                if (literal.cst instanceof Float f) return constant(1, f == (long) (float) f ? (long) (float) f : null);
                if (literal.cst instanceof Double d) return constant(2, d == (long) (double) d ? (long) (double) d : null);
                return other(1);
            }
            return other(op == Opcodes.DCONST_0 || op == Opcodes.DCONST_1 || op == Opcodes.GETSTATIC
                    && Type.getType(((org.objectweb.asm.tree.FieldInsnNode) n).desc).getSize() == 2 ? 2 : 1);
        }

        private static Time constant(int size, Number value) {
            return new Time(size, Set.of(), Kind.PLAIN, value == null ? null : value.longValue());
        }

        @Override
        public Time copyOperation(AbstractInsnNode n, Time value) {
            return value;
        }

        @Override
        public Time unaryOperation(AbstractInsnNode n, Time value) {
            int op = n.getOpcode();
            if (op >= Opcodes.INEG && op <= Opcodes.DNEG || op == Opcodes.IINC) return new Time(value.size, value.from, value.from.isEmpty() ? Kind.PLAIN : value.kind, null);
            if (op >= Opcodes.I2L && op <= Opcodes.I2S) {
                return value.sized(op == Opcodes.I2L || op == Opcodes.I2D || op == Opcodes.L2D || op == Opcodes.F2L || op == Opcodes.F2D || op == Opcodes.D2L ? 2 : 1);
            }
            return other(op == Opcodes.GETFIELD && Type.getType(((org.objectweb.asm.tree.FieldInsnNode) n).desc).getSize() == 2 ? 2 : 1);
        }

        @Override
        public Time binaryOperation(AbstractInsnNode n, Time a, Time b) {
            int op = n.getOpcode();
            if (op >= Opcodes.IADD && op <= Opcodes.DREM || op >= Opcodes.ISHL && op <= Opcodes.LXOR) {
                Set<MethodInsnNode> from = union(a.from, b.from);
                Kind kind = a.kind.compareTo(b.kind) > 0 ? a.kind : b.kind;
                boolean days = !a.from.isEmpty() && b.constant != null && b.constant != 0 && b.constant % DAY == 0;
                if (from.isEmpty()) kind = Kind.PLAIN;
                else if (days && op >= Opcodes.IREM && op <= Opcodes.DREM) kind = a.kind == Kind.PLAIN ? Kind.REMAINDER : a.kind;
                else if (days && op >= Opcodes.IDIV && op <= Opcodes.DDIV) kind = Kind.PART;
                else if (kind == Kind.REMAINDER && !(op >= Opcodes.IADD && op <= Opcodes.DSUB)) kind = Kind.PART; // the hour, the angle
                return new Time(a.size, from, kind, null);
            }
            return other(op == Opcodes.LALOAD || op == Opcodes.DALOAD ? 2 : 1);
        }

        @Override
        public Time ternaryOperation(AbstractInsnNode n, Time a, Time b, Time c) {
            return other(1);
        }

        @Override
        public Time naryOperation(AbstractInsnNode n, List<? extends Time> values) {
            if (n instanceof MethodInsnNode m) {
                if (asked.contains(m)) return new Time(2, Set.of(m), Kind.PLAIN, null);
                // what the number becomes in a calculation goes on: Math.abs(time), Math.max(...)
                Type result = Type.getReturnType(m.desc);
                if (m.owner.equals("java/lang/Math") && !values.isEmpty()) {
                    Set<MethodInsnNode> from = Set.of();
                    Kind kind = Kind.PLAIN;
                    for (Time v : values) {
                        from = union(from, v.from);
                        if (v.kind.compareTo(kind) > 0) kind = v.kind;
                    }
                    return new Time(result.getSize(), from, kind, null);
                }
                return other(Math.max(1, result.getSize()));
            }
            if (n instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) return other(Math.max(1, Type.getReturnType(d.desc).getSize()));
            return other(1);
        }

        @Override
        public void returnOperation(AbstractInsnNode n, Time value, Time expected) {}

        @Override
        public Time merge(Time a, Time b) {
            if (a.equals(b)) return a;
            Set<MethodInsnNode> from = union(a.from, b.from);
            Kind kind = a.kind.compareTo(b.kind) > 0 ? a.kind : b.kind;
            Long constant = Objects.equals(a.constant, b.constant) ? a.constant : null;
            Time merged = new Time(Math.min(a.size, b.size), from, kind, constant);
            return merged.equals(a) ? a : merged;
        }

        private static Set<MethodInsnNode> union(Set<MethodInsnNode> a, Set<MethodInsnNode> b) {
            if (b.isEmpty() || a.containsAll(b)) return a;
            if (a.isEmpty()) return b;
            Set<MethodInsnNode> both = new HashSet<>(a);
            both.addAll(b);
            return Collections.unmodifiableSet(both);
        }
    }
}
