package org.kylebeep.legacyconnector.loader.transform;

import static org.kylebeep.legacyconnector.loader.transform.FrameCounters.isPut;
import static org.kylebeep.legacyconnector.loader.transform.FrameCounters.next;
import static org.kylebeep.legacyconnector.loader.transform.FrameCounters.previous;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.kylebeep.legacyconnector.loader.transform.FrameCounters.Drawn;
import org.kylebeep.legacyconnector.loader.transform.FrameCounters.Flow;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * What old mods move by a fixed amount in each drawn frame, in fractions: an angle that grows by 2.0F, a title that fades by 0.05F, a bar that goes a
 * tenth of the way to its value ({@code f += (to - f) * 0.1F}), a glow that keeps 0.95 of itself ({@code f *= 0.95F}). The constant asks
 * {@code FrameSteps}, which gives the part of it that belongs to the time since the last frame; at 60 frames a second and fewer the constant itself.
 *
 * <p>As with {@link FrameCounters}, only fields of the mod's own are taken, and nothing that counts within a frame, follows the ticks, a clock or a
 * press, or that other fields are moved by (a speed: the way made with it would grow with the frames).</p>
 */
final class FrameFractions {
    private enum Kind { PART, EASE, EASE_BY, FADE }

    private record Step(MethodNode method, AbstractInsnNode constant, Kind kind) {}

    private static final class Uses {
        final Map<AbstractInsnNode, Step> steps = new LinkedHashMap<>();
        /** The numbers the field is compared with, without their signs. */
        final Set<Double> compared = new HashSet<>();
        boolean no, parts, fades;
    }

    private FrameFractions() {}

    /** The fields taken, as {@code Class.field}, in order. */
    static Set<String> apply(Map<String, ClassNode> nodes, Map<MethodNode, Drawn> drawn) {
        Map<String, Uses> fields = new HashMap<>();
        Map<MethodNode, Map<AbstractInsnNode, Step>> found = new IdentityHashMap<>();
        for (Drawn d : drawn.values()) {
            Map<AbstractInsnNode, Step> steps = steps(nodes, d.method);
            if (steps.isEmpty()) continue;
            found.put(d.method, steps);
            for (AbstractInsnNode put : steps.keySet()) fields.computeIfAbsent(FrameCounters.field(nodes, (FieldInsnNode) put), k -> new Uses());
        }
        if (fields.isEmpty()) return Set.of();
        // the numbers a field is compared with first: a step as large as one of them brings it round, as 360 does an angle
        for (ClassNode node : nodes.values()) for (MethodNode m : node.methods) compared(nodes, m, fields);
        for (Drawn d : drawn.values()) askedExactly(nodes, d.method, fields);
        for (Drawn d : drawn.values()) uses(nodes, d, found.getOrDefault(d.method, Map.of()), fields);
        Set<String> taken = new TreeSet<>();
        for (Map.Entry<String, Uses> e : fields.entrySet()) {
            Uses u = e.getValue();
            // moved by a constant and drawn back by a factor as well: the two make a curve of their own
            if (u.no || u.steps.isEmpty() || u.parts && u.fades) continue;
            for (Step step : u.steps.values()) ask(step);
            taken.add(e.getKey().substring(e.getKey().lastIndexOf('/') + 1));
        }
        return taken;
    }

    private static void ask(Step step) {
        String type = wide(step.constant) ? "D" : "F", name = switch (step.kind) {
            case PART -> "part";
            case EASE -> "ease";
            case EASE_BY -> "easeBy";
            case FADE -> "fade";
        };
        step.method.instructions.insert(step.constant, new MethodInsnNode(Opcodes.INVOKESTATIC, FrameCounters.STEPS, name, "(" + type + ")" + type, false));
    }

    /** The steps of one method by the instruction that writes the field. */
    private static Map<AbstractInsnNode, Step> steps(Map<String, ClassNode> nodes, MethodNode m) {
        Map<AbstractInsnNode, Step> out = new LinkedHashMap<>();
        boolean candidate = false;
        for (AbstractInsnNode insn : m.instructions) candidate |= insn instanceof FieldInsnNode f && isPut(f) && fraction(f) && FrameCounters.field(nodes, f) != null;
        if (!candidate) return out;
        Frame<SourceValue>[] frames = ExactQuestions.frames(m);
        if (frames == null) return out;
        for (AbstractInsnNode insn : m.instructions) {
            if (!(insn instanceof FieldInsnNode put) || !isPut(put) || !fraction(put) || FrameCounters.field(nodes, put) == null) continue;
            Step step = step(m, frames, put);
            if (step != null) out.put(put, step);
        }
        return out;
    }

    private static Step step(MethodNode m, Frame<SourceValue>[] frames, FieldInsnNode put) {
        AbstractInsnNode value = through(m, frames, source(m, frames, put, 0));
        if (value == null) return null;
        int op = value.getOpcode();
        AbstractInsnNode right = source(m, frames, value, 0), left = binary(op) ? source(m, frames, value, 1) : null;
        if (left == null || right == null) return null;
        if (multiplies(op)) {
            // f * 0.95, 0.95 * f
            AbstractInsnNode k = reads(m, frames, left, put) ? right : reads(m, frames, right, put) ? left : null;
            return k != null && factor(k) ? new Step(m, k, Kind.FADE) : null;
        }
        if (divides(op)) return reads(m, frames, left, put) && by(right) ? new Step(m, right, Kind.FADE) : null;
        boolean minus = op == Opcodes.FSUB || op == Opcodes.DSUB;
        AbstractInsnNode change = reads(m, frames, left, put) ? right : !minus && reads(m, frames, right, put) ? left : null;
        if (change == null) return null;
        if (constant(change)) return number(change) == 0 ? null : new Step(m, change, Kind.PART);
        // f + (to - f) * 0.1, f + (to - f) / 10, f - (f - to) * 0.1
        change = through(m, frames, change);
        if (change == null || !multiplies(change.getOpcode()) && !divides(change.getOpcode())) return null;
        AbstractInsnNode b = source(m, frames, change, 0), a = source(m, frames, change, 1);
        if (a == null || b == null) return null;
        AbstractInsnNode k, way;
        if (constant(b)) {
            k = b;
            way = a;
        } else if (multiplies(change.getOpcode()) && constant(a)) {
            k = a;
            way = b;
        } else return null;
        way = through(m, frames, way);
        if (way == null || way.getOpcode() != Opcodes.FSUB && way.getOpcode() != Opcodes.DSUB) return null;
        AbstractInsnNode to = source(m, frames, way, minus ? 0 : 1), from = source(m, frames, way, minus ? 1 : 0);
        if (to == null || from == null || !reads(m, frames, from, put) || reads(m, frames, to, put)) return null;
        boolean divided = divides(change.getOpcode());
        return divided ? by(k) ? new Step(m, k, Kind.EASE_BY) : null : factor(k) ? new Step(m, k, Kind.EASE) : null;
    }

    /** The one instruction that made the value {@code depth} below the top before {@code insn}, past copies; null when there are several. */
    private static AbstractInsnNode source(MethodNode m, Frame<SourceValue>[] frames, AbstractInsnNode insn, int depth) {
        Frame<SourceValue> frame = frames[m.instructions.indexOf(insn)];
        if (frame == null || frame.getStackSize() <= depth) return null;
        SourceValue value = frame.getStack(frame.getStackSize() - 1 - depth);
        if (value.insns.size() != 1) return null;
        AbstractInsnNode by = value.insns.iterator().next();
        // f += 1 as an expression: the copy stands in front of the write
        if (by.getOpcode() >= Opcodes.DUP && by.getOpcode() <= Opcodes.DUP2_X2) return source(m, frames, by, 0);
        return by;
    }

    /** Past the change between float and double: {@code f = (float) (f + 0.05)}. */
    private static AbstractInsnNode through(MethodNode m, Frame<SourceValue>[] frames, AbstractInsnNode insn) {
        while (insn != null && (insn.getOpcode() == Opcodes.D2F || insn.getOpcode() == Opcodes.F2D)) insn = source(m, frames, insn, 0);
        return insn;
    }

    private static boolean reads(MethodNode m, Frame<SourceValue>[] frames, AbstractInsnNode insn, FieldInsnNode put) {
        return through(m, frames, insn) instanceof FieldInsnNode f && !isPut(f) && same(m, frames, f, put);
    }

    /** The same field of the same thing. */
    private static boolean same(MethodNode m, Frame<SourceValue>[] frames, FieldInsnNode read, FieldInsnNode put) {
        if (!read.name.equals(put.name) || !read.desc.equals(put.desc) || !read.owner.equals(put.owner)) return false;
        if (read.getOpcode() == Opcodes.GETSTATIC) return put.getOpcode() == Opcodes.PUTSTATIC;
        AbstractInsnNode a = source(m, frames, read, 0), b = source(m, frames, put, 1);
        return a != null && (a == b || a instanceof VarInsnNode x && b instanceof VarInsnNode y && x.var == y.var
                || a instanceof FieldInsnNode x && b instanceof FieldInsnNode y && x.name.equals(y.name) && x.owner.equals(y.owner));
    }

    /** Asked for one certain number behind a copy or a cast ({@code (int) angle == 20}): with smaller steps that is so in several frames, or in none. */
    private static void askedExactly(Map<String, ClassNode> nodes, MethodNode m, Map<String, Uses> fields) {
        ExactQuestions questions = null;
        for (AbstractInsnNode insn : m.instructions) {
            if (!(insn instanceof FieldInsnNode f) || isPut(f)) continue;
            String key = FrameCounters.field(nodes, f);
            Uses u = key == null ? null : fields.get(key);
            if (u == null || u.no) continue;
            if (questions == null) questions = new ExactQuestions(m);
            if (questions.of(f, Set.of()) != ExactQuestions.Answer.NONE) u.no = true;
        }
    }

    private static void compared(Map<String, ClassNode> nodes, MethodNode m, Map<String, Uses> fields) {
        for (AbstractInsnNode insn : m.instructions) {
            int op = insn.getOpcode();
            if (op != Opcodes.FCMPL && op != Opcodes.FCMPG && op != Opcodes.DCMPL && op != Opcodes.DCMPG) continue;
            boolean equal = next(insn) instanceof JumpInsnNode j && (j.getOpcode() == Opcodes.IFEQ || j.getOpcode() == Opcodes.IFNE);
            Uses u = null;
            AbstractInsnNode number = null, n = previous(insn);
            for (int i = 0; n != null && i < 6 && !(n instanceof JumpInsnNode) && !(n instanceof FieldInsnNode f && isPut(f)); i++, n = previous(n)) {
                if (constant(n)) number = n;
                String key = n instanceof FieldInsnNode f ? FrameCounters.field(nodes, f) : null;
                if (key != null && fields.containsKey(key)) {
                    u = fields.get(key);
                    // asked for one certain value, which smaller steps may pass by
                    if (equal) u.no = true;
                }
            }
            if (u != null && number != null) u.compared.add(Math.abs(number(number)));
        }
    }

    private static void uses(Map<String, ClassNode> nodes, Drawn d, Map<AbstractInsnNode, Step> steps, Map<String, Uses> fields) {
        Flow flow = null;
        for (AbstractInsnNode insn : d.method.instructions) {
            if (!(insn instanceof FieldInsnNode put) || !isPut(put)) continue;
            // a field moved by the value of another: what it moves by is a speed
            Set<String> read = new HashSet<>();
            boolean itself = false;
            AbstractInsnNode n = previous(put);
            for (; n != null && !(n instanceof JumpInsnNode) && !(n instanceof FieldInsnNode f && isPut(f)) && !(n.getOpcode() >= Opcodes.ISTORE && n.getOpcode() <= Opcodes.SASTORE);
                    n = previous(n)) {
                if (!(n instanceof FieldInsnNode f)) continue;
                if (f.name.equals(put.name) && f.owner.equals(put.owner)) itself = true;
                else read.add(FrameCounters.field(nodes, f));
            }
            Step step = steps.get(put);
            if (itself) for (String key : read) if (key != null && fields.containsKey(key) && (step == null || step.kind == Kind.PART || step.kind == Kind.FADE)) fields.get(key).no = true;
            String key = FrameCounters.field(nodes, put);
            Uses u = key == null ? null : fields.get(key);
            if (u == null) continue;
            if (flow == null) flow = new Flow(d.method);
            if (step == null) {
                // set in every frame: it says something of one frame. Kept between two bounds it stays what it is
                if (!itself && (!constant(previous(put)) || d.always && flow.straight(put))) u.no = true;
                else if (itself && !bounds(put)) u.no = true;
                continue;
            }
            if (step.kind == Kind.PART && u.compared.contains(Math.abs(number(step.constant)))) continue; // brought round
            if (step.kind == Kind.PART && Math.abs(number(step.constant)) >= 180) continue;
            if (d.looped || flow.looped(put) || d.once || flow.once(put, put.name) || flow.asks(FrameCounters.PRESSES) || flow.asks(FrameCounters.CLOCKS)) u.no = true;
            u.parts |= step.kind == Kind.PART;
            u.fades |= step.kind == Kind.FADE;
            u.steps.put(put, step);
        }
    }

    /** {@code f = min(f, 1)}, {@code f = clamp(f, 0, 1)}, {@code f %= 360}. */
    private static boolean bounds(FieldInsnNode put) {
        AbstractInsnNode n = previous(put);
        while (n != null && (n.getOpcode() == Opcodes.D2F || n.getOpcode() == Opcodes.F2D)) n = previous(n);
        if (n == null) return false;
        if (n.getOpcode() == Opcodes.FREM || n.getOpcode() == Opcodes.DREM) return true;
        return n instanceof MethodInsnNode call && (call.name.equals("min") || call.name.equals("max") || call.name.startsWith("clamp") || call.name.startsWith("wrap"));
    }

    private static boolean fraction(FieldInsnNode f) {
        return f.desc.equals("F") || f.desc.equals("D");
    }

    private static boolean binary(int op) {
        return op >= Opcodes.IADD && op <= Opcodes.DREM;
    }

    private static boolean multiplies(int op) {
        return op == Opcodes.FMUL || op == Opcodes.DMUL;
    }

    private static boolean divides(int op) {
        return op == Opcodes.FDIV || op == Opcodes.DDIV;
    }

    private static boolean constant(AbstractInsnNode insn) {
        if (insn == null) return false;
        int op = insn.getOpcode();
        return op >= Opcodes.FCONST_0 && op <= Opcodes.DCONST_1 || insn instanceof LdcInsnNode ldc && (ldc.cst instanceof Float || ldc.cst instanceof Double);
    }

    private static boolean wide(AbstractInsnNode constant) {
        return constant.getOpcode() == Opcodes.DCONST_0 || constant.getOpcode() == Opcodes.DCONST_1 || constant instanceof LdcInsnNode ldc && ldc.cst instanceof Double;
    }

    private static double number(AbstractInsnNode constant) {
        int op = constant.getOpcode();
        if (constant instanceof LdcInsnNode ldc) return ((Number) ldc.cst).doubleValue();
        return op >= Opcodes.DCONST_0 ? op - Opcodes.DCONST_0 : op - Opcodes.FCONST_0;
    }

    private static boolean factor(AbstractInsnNode k) {
        return constant(k) && number(k) > 0 && number(k) < 1;
    }

    private static boolean by(AbstractInsnNode k) {
        return constant(k) && number(k) > 1;
    }
}
