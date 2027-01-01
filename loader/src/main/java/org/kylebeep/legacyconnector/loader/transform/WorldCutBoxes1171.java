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
 * <p>Rule: one method takes {@code Math.max} of a field {@code minY} and 0 as well as {@code Math.min} of a field {@code maxY} and 255 or 256. In a
 * class with such a method the box of a whole chunk, its own constructor given 0 and 255 or 256 as the heights, follows too. Colours are cut to
 * 0 and 255 in the same way, but not under these names.</p>
 */
final class WorldCutBoxes1171 {
    static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/BuildHeight1165";

    private WorldCutBoxes1171() {}

    /** Number of constants replaced in the class. */
    static int apply(ClassNode node) {
        if (node.fields.stream().noneMatch(f -> f.name.equals("minY") && f.desc.equals("I"))) return 0;
        Map<MethodNode, Frame<SourceValue>[]> frames = new HashMap<>();
        Map<MethodNode, List<AbstractInsnNode>> cuts = new HashMap<>();
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            try {
                frames.put(m, new Analyzer<>(new SourceInterpreter()).analyze(node.name, m));
            } catch (AnalyzerException | RuntimeException e) {
                continue;
            }
            List<AbstractInsnNode> found = cuts(node, m, frames.get(m));
            if (!found.isEmpty()) cuts.put(m, found);
        }
        if (cuts.isEmpty()) return 0;
        int n = 0;
        for (Map.Entry<MethodNode, Frame<SourceValue>[]> e : frames.entrySet()) {
            List<AbstractInsnNode> constants = new ArrayList<>(cuts.getOrDefault(e.getKey(), List.of()));
            constants.addAll(columns(node, e.getKey(), e.getValue()));
            for (AbstractInsnNode c : constants) {
                String answer = c.getOpcode() == Opcodes.ICONST_0 ? "bottom" : ((IntInsnNode) c).operand == 255 ? "lastY" : "top";
                e.getKey().instructions.set(c, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, answer, "()I", false));
                n++;
            }
        }
        return n;
    }

    /** The constants of the cuts in one method; none unless the box is cut at both ends. */
    private static List<AbstractInsnNode> cuts(ClassNode node, MethodNode m, Frame<SourceValue>[] frames) {
        List<AbstractInsnNode> lower = new ArrayList<>(), upper = new ArrayList<>();
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            if (frames[i] == null || !(insns[i] instanceof MethodInsnNode c) || !c.owner.equals("java/lang/Math") || !c.desc.equals("(II)I")) continue;
            boolean max = c.name.equals("max");
            if (!max && !c.name.equals("min")) continue;
            AbstractInsnNode a = argument(frames[i], 1), b = argument(frames[i], 0);
            String field = max ? "minY" : "maxY";
            AbstractInsnNode constant = isField(node, a, field) ? b : isField(node, b, field) ? a : null;
            if (constant == null || !(max ? constant.getOpcode() == Opcodes.ICONST_0 : isTop(constant))) continue;
            List<AbstractInsnNode> side = max ? lower : upper;
            if (!side.contains(constant)) side.add(constant);
        }
        if (lower.isEmpty() || upper.isEmpty()) return List.of();
        lower.addAll(upper);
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

    private static boolean isField(ClassNode node, AbstractInsnNode in, String name) {
        return in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.owner.equals(node.name) && f.name.equals(name) && f.desc.equals("I");
    }

    private static boolean isTop(AbstractInsnNode in) {
        return in.getOpcode() == Opcodes.SIPUSH && (((IntInsnNode) in).operand == 255 || ((IntInsnNode) in).operand == 256);
    }
}
