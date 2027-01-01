package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * A mod's own box of blocks that cuts its heights to the world of Minecraft 1.17.1 and older, 0 to 255: {@code for (y = Math.max(minY, 0);
 * y < Math.min(maxY, 255); y++)}. The renderer library of Create for 1.16.5 copies the light around a moving contraption with such a loop, so below
 * 0 nothing was copied and the contraption was black. The box has no level at hand; the numbers come from the one the code runs for
 * ({@code BuildHeight1165.bottom()}, {@code top()}, {@code lastY()}).
 *
 * <p>Rule: one method takes {@code Math.max} of a field {@code minY} and 0 as well as {@code Math.min} of a field {@code maxY} of the same class and
 * 255 or 256. The box may be another class of a mod: Create's contraption cuts the renderer library's box once more before the light is copied. In
 * a class that cuts its own fields so the box of a whole chunk, its own constructor given 0 and 255 or 256 as the heights, follows too. Colours are cut to
 * 0 and 255 in the same way, but not under these names.</p>
 *
 * <p>The same box may be let down to the ground instead: {@code while (pos.getY() < 256) pos.move(UP); box.translate(pos); box.minY = 1;} (the rope of
 * a pulley). A constant 0 or 1 written to {@code minY} in a method that runs a height up to the old top counts from the real bottom.</p>
 */
final class WorldCutBoxes1171 {
    static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/BuildHeight1165";

    private WorldCutBoxes1171() {}

    /** Number of constants replaced in the class. */
    static int apply(ClassNode node) {
        return floors(node) + cutToWorld(node);
    }

    /** {@code box.minY = 1} beside {@code pos.getY() < 256}. */
    private static int floors(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || !searchesToTheTop(m)) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof FieldInsnNode f) || f.getOpcode() != Opcodes.PUTFIELD || !heightOfBox(f, "minY")) continue;
                AbstractInsnNode c = f.getPrevious();
                while (c != null && c.getOpcode() < 0) c = c.getPrevious();
                if (c == null || c.getOpcode() != Opcodes.ICONST_0 && c.getOpcode() != Opcodes.ICONST_1) continue;
                m.instructions.insert(c, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "fromBottom", "(I)I", false));
                n++;
            }
        }
        return n;
    }

    /** {@code pos.getY()} compared with 255 or 256, or with what {@link PosHeightChecks} put there for a position whose level is known. */
    private static boolean searchesToTheTop(MethodNode m) {
        for (AbstractInsnNode in : m.instructions) {
            if (!(in instanceof MethodInsnNode c) || !c.name.equals("getY") || !c.desc.equals("()I")) continue;
            AbstractInsnNode to = next(c);
            // the level PosHeightChecks asks is loaded first
            while (to != null && (to.getOpcode() == Opcodes.ALOAD || to.getOpcode() == Opcodes.GETFIELD)) to = next(to);
            boolean top = to != null && (isTop(to) || to instanceof MethodInsnNode h && h.owner.equals(HELPER) && (h.name.equals("top") || h.name.equals("lastY")));
            AbstractInsnNode jump = top ? next(to) : null;
            if (jump != null && jump.getOpcode() >= Opcodes.IF_ICMPEQ && jump.getOpcode() <= Opcodes.IF_ICMPLE) return true;
        }
        return false;
    }

    private static AbstractInsnNode next(AbstractInsnNode in) {
        do in = in.getNext(); while (in != null && in.getOpcode() < 0);
        return in;
    }

    private static int cutToWorld(ClassNode node) {
        // cheap look first: the stack is only worked out for a class that reads such a field at all
        if (node.methods.stream().noneMatch(WorldCutBoxes1171::readsHeights)) return 0;
        boolean ownBox = false;
        Map<MethodNode, Frame<SourceValue>[]> frames = new HashMap<>();
        Map<MethodNode, List<AbstractInsnNode>> cuts = new HashMap<>();
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            try {
                frames.put(m, new Analyzer<>(new SourceInterpreter()).analyze(node.name, m));
            } catch (AnalyzerException | RuntimeException e) {
                continue;
            }
            List<AbstractInsnNode> found = new ArrayList<>();
            for (Map.Entry<String, List<AbstractInsnNode>> box : cuts(m, frames.get(m)).entrySet()) {
                found.addAll(box.getValue());
                ownBox |= box.getKey().equals(node.name);
            }
            if (!found.isEmpty()) cuts.put(m, found);
        }
        if (cuts.isEmpty()) return 0;
        int n = 0;
        for (Map.Entry<MethodNode, Frame<SourceValue>[]> e : frames.entrySet()) {
            List<AbstractInsnNode> constants = new ArrayList<>(cuts.getOrDefault(e.getKey(), List.of()));
            if (ownBox) constants.addAll(columns(node, e.getKey(), e.getValue()));
            for (AbstractInsnNode c : constants) {
                String answer = c.getOpcode() == Opcodes.ICONST_0 ? "bottom" : ((IntInsnNode) c).operand == 255 ? "lastY" : "top";
                e.getKey().instructions.set(c, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, answer, "()I", false));
                n++;
            }
        }
        return n;
    }

    private static boolean readsHeights(MethodNode m) {
        if (m.instructions == null) return false;
        for (AbstractInsnNode in : m.instructions) if (boxOf(in, "minY") != null) return true;
        return false;
    }

    /** The constants of the cuts in one method by the class of the box; none for a box that is not cut at both ends. */
    private static Map<String, List<AbstractInsnNode>> cuts(MethodNode m, Frame<SourceValue>[] frames) {
        Map<String, List<AbstractInsnNode>> lower = new HashMap<>(), upper = new HashMap<>();
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            if (frames[i] == null || !(insns[i] instanceof MethodInsnNode c) || !c.owner.equals("java/lang/Math") || !c.desc.equals("(II)I")) continue;
            boolean max = c.name.equals("max");
            if (!max && !c.name.equals("min")) continue;
            AbstractInsnNode a = argument(frames[i], 1), b = argument(frames[i], 0);
            String field = max ? "minY" : "maxY";
            String box = boxOf(a, field);
            AbstractInsnNode constant = box != null ? b : a;
            if (box == null) box = boxOf(b, field);
            if (box == null) continue;
            if (constant == null || !(max ? constant.getOpcode() == Opcodes.ICONST_0 : isTop(constant))) continue;
            List<AbstractInsnNode> side = (max ? lower : upper).computeIfAbsent(box, k -> new ArrayList<>());
            if (!side.contains(constant)) side.add(constant);
        }
        lower.keySet().retainAll(upper.keySet());
        lower.forEach((box, constants) -> constants.addAll(upper.get(box)));
        return lower;
    }

    /** The heights of {@code new Box(x, 0, z, x + 16, 256, z + 16)}. */
    private static List<AbstractInsnNode> columns(ClassNode node, MethodNode m, Frame<SourceValue>[] frames) {
        List<AbstractInsnNode> out = new ArrayList<>();
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            if (frames[i] == null || !(insns[i] instanceof MethodInsnNode c) || c.getOpcode() != Opcodes.INVOKESPECIAL || !c.owner.equals(node.name)
                    || !c.name.equals("<init>") || !c.desc.equals("(IIIIII)V")) continue;
            AbstractInsnNode low = argument(frames[i], 4), high = argument(frames[i], 1);
            if (low != null && low.getOpcode() == Opcodes.ICONST_0 && high != null && isTop(high)) {
                out.add(low);
                out.add(high);
            }
        }
        return out;
    }

    /** What put the value there, counted from the top of the stack; null when more than one place did. */
    private static AbstractInsnNode argument(Frame<SourceValue> f, int fromTop) {
        int at = f.getStackSize() - 1 - fromTop;
        return at < 0 || f.getStack(at).insns.size() != 1 ? null : f.getStack(at).insns.iterator().next();
    }

    /** The mod's class whose field of that name is read; null for anything else, Minecraft's own boxes included. */
    private static String boxOf(AbstractInsnNode in, String name) {
        return in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && heightOfBox(f, name) ? f.owner : null;
    }

    private static boolean heightOfBox(FieldInsnNode f, String name) {
        return f.name.equals(name) && f.desc.equals("I") && !f.owner.startsWith("net/minecraft/") && !f.owner.startsWith("com/mojang/");
    }

    private static boolean isTop(AbstractInsnNode in) {
        return in.getOpcode() == Opcodes.SIPUSH && (((IntInsnNode) in).operand == 255 || ((IntInsnNode) in).operand == 256);
    }
}
