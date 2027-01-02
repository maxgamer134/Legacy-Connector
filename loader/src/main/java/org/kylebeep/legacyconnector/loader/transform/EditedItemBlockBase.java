package org.kylebeep.legacyconnector.loader.transform;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A jar mod that moved the item ids up: its copy of the game's {@code ItemBlock} takes the block of item id {@code i} to be {@code i + 4096} where the game says
 * {@code i + 256}, and its ModLoader makes block items with {@code blockID - 4096}. The layer drops both and gives block items the game's own {@code blockID - 256},
 * so the mod's own subclasses of {@code ItemBlock}, which repeat the edited sum, are given the game's number. Works on the jar's original names.
 */
final class EditedItemBlockBase {
    private static final int GAME_BASE = 256;

    private EditedItemBlockBase() {}

    /**
     * @param itemBlock whether a jar name is the game's {@code ItemBlock}
     * @param superOf the superclass of a game class
     */
    static List<String> apply(Map<String, byte[]> classes, Predicate<String> game, Predicate<String> itemBlock, UnaryOperator<String> superOf) {
        String edited = null;
        int base = 0;
        for (var e : classes.entrySet()) {
            if (!itemBlock.test(e.getKey())) continue;
            edited = e.getKey();
            base = base(read(e.getValue()));
        }
        if (edited == null || base <= GAME_BASE) return List.of();
        int rewritten = 0;
        for (var e : classes.entrySet()) {
            if (game.test(e.getKey())) continue;
            ClassNode node = read(e.getValue());
            if (node == null) continue;
            boolean block = family(classes, superOf, node.superName, edited);
            boolean changed = false;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode i : m.instructions) {
                    if (!(i instanceof IntInsnNode n) || n.getOpcode() != Opcodes.SIPUSH || n.operand != base) continue;
                    AbstractInsnNode op = next(n);
                    // the sum the edited ItemBlock had, in a subclass of it; the difference a caller hands to a block item's constructor, anywhere
                    boolean sum = block && op != null && op.getOpcode() == Opcodes.IADD;
                    boolean made = op != null && op.getOpcode() == Opcodes.ISUB && next(op) instanceof MethodInsnNode c && c.name.equals("<init>")
                            && c.desc.startsWith("(I") && family(classes, superOf, c.owner, edited);
                    if (sum || made) {
                        n.operand = GAME_BASE;
                        changed = true;
                        rewritten++;
                    }
                }
            }
            if (changed) {
                // only a constant changed: the frames stay
                ClassWriter cw = new ClassWriter(0);
                node.accept(cw);
                e.setValue(cw.toByteArray());
            }
        }
        return rewritten == 0 ? List.of()
                : List.of("This jar moved the item ids up (its ItemBlock adds " + base + "): " + rewritten + " place(s) of its own block items use the game's " + GAME_BASE);
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        try {
            new ClassReader(bytes).accept(node, 0);
        } catch (RuntimeException e) {
            return null; // unreadable: reported by the translation
        }
        return node;
    }

    /** The number the constructor {@code (int)} adds to its argument to get the block's id, or 0. */
    private static int base(ClassNode node) {
        if (node == null) return 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>") || !m.desc.equals("(I)V")) continue;
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof IntInsnNode n && n.getOpcode() == Opcodes.SIPUSH && next(n) != null && next(n).getOpcode() == Opcodes.IADD
                        && next(next(n)) instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTFIELD) {
                    return n.operand;
                }
            }
        }
        return 0;
    }

    /** The next instruction, past labels and line numbers. */
    private static AbstractInsnNode next(AbstractInsnNode i) {
        AbstractInsnNode n = i.getNext();
        while (n != null && n.getOpcode() < 0) n = n.getNext();
        return n;
    }

    private static boolean family(Map<String, byte[]> classes, UnaryOperator<String> superOf, String name, String of) {
        String c = name;
        for (int i = 0; i < 24 && c != null; i++) {
            if (c.equals(of)) return true;
            byte[] own = classes.get(c);
            c = own != null ? new ClassReader(own).getSuperName() : superOf.apply(c);
        }
        return false;
    }
}
