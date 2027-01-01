package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A boat looks for the highest water it touches. Up to Minecraft 1.17.1 the search began at {@code Double.MIN_VALUE}, which is the smallest number
 * above 0 and not the lowest one; no water lay below 0 then, so it made no difference. Mods copied that code for their own boats and ships. Over
 * water at y -61 such a boat believed the water stood at 0 and was thrown into the sky. Today's {@code Boat.checkInWater} begins at
 * {@code -Double.MAX_VALUE}, and so does the mods' code after this pass.
 *
 * <p>Rule, per method, all of it in the same method: a double field is set to the constant {@code Double.MIN_VALUE}, is later set to
 * {@code Math.max} of something, and is read; and the method reads the lower height ({@code minY}) of a box. The last part tells a height from any
 * other largest value, whose start at 0 may be meant. With water at 0 and above the result is the same as before.</p>
 */
final class WaterLevelStart {
    /** The lower height of a box as the passes see it: by name, by id, or through the accessor the linker made of it. */
    private static final Set<String> LOWER = Set.of("minY", "field_72338_b", "mcc$get$minY");

    private WaterLevelStart() {}

    /** The jars of 1.7.10 and 1.12.2 and all that run on their layers. */
    static int applyOld(ClassNode node, LegacyVersion version) {
        return version.family() == LegacyVersion.V1_7_10 || version.family() == LegacyVersion.V1_12_2 ? apply(node) : 0;
    }

    /** Number of starts replaced in the class. */
    static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof LdcInsnNode start) || !Double.valueOf(Double.MIN_VALUE).equals(start.cst)) continue;
                if (!(next(start) instanceof FieldInsnNode set) || set.getOpcode() != Opcodes.PUTFIELD || !set.desc.equals("D")) continue;
                if (!raised(m, set) || !readsLowerHeight(m)) continue;
                start.cst = -Double.MAX_VALUE;
                n++;
            }
        }
        return n;
    }

    /** Whether the method reads the field and stores a {@code Math.max} into it. */
    private static boolean raised(MethodNode m, FieldInsnNode field) {
        boolean read = false, max = false;
        for (AbstractInsnNode in = field.getNext(); in != null; in = in.getNext()) {
            if (!(in instanceof FieldInsnNode f) || !f.name.equals(field.name) || !f.desc.equals("D")) continue;
            if (f.getOpcode() == Opcodes.GETFIELD) read = true;
            if (f.getOpcode() == Opcodes.PUTFIELD && previous(f) instanceof MethodInsnNode c && c.owner.equals("java/lang/Math")
                    && c.name.equals("max") && c.desc.equals("(DD)D")) max = true;
        }
        return read && max;
    }

    private static boolean readsLowerHeight(MethodNode m) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.desc.equals("D") && LOWER.contains(f.name)) return true;
            if (in instanceof MethodInsnNode c && c.desc.endsWith(")D") && LOWER.contains(c.name)) return true;
        }
        return false;
    }

    private static AbstractInsnNode next(AbstractInsnNode in) {
        do in = in.getNext(); while (in != null && in.getOpcode() < 0);
        return in;
    }

    private static AbstractInsnNode previous(AbstractInsnNode in) {
        do in = in.getPrevious(); while (in != null && in.getOpcode() < 0);
        return in;
    }
}
