package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Up to 1.19.4 {@code textures/gui/title/minecraft.png} was a square sheet with the logo in two pieces; 1.20 made it one wide picture under the same name. An
 * older mod that draws the logo (a title screen of its own) gets the sheet in the old layout, which the runtime keeps under another name
 * ({@code LegacyTitleSheet}). Only the game's own file: a constant that names it with its namespace, or one a location is made of right away, alone or after
 * the constant {@code "minecraft"}. A mod's own picture with the same path is left alone.
 */
final class TitleSheet1194Pass {
    static final String LOGO = "textures/gui/title/minecraft.png", SHEET = "textures/gui/title/legacy_minecraft.png";
    private static final String NAMESPACE = "minecraft:", ONE = "(Ljava/lang/String;)", TWO = "(Ljava/lang/String;Ljava/lang/String;)";

    private TitleSheet1194Pass() {}

    /** Returns the number of constants renamed. */
    static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions) {
                if (!(in instanceof LdcInsnNode path)) continue;
                if ((NAMESPACE + LOGO).equals(path.cst)) path.cst = NAMESPACE + SHEET;
                else if (LOGO.equals(path.cst) && ofTheGame(path)) path.cst = SHEET;
                else continue;
                n++;
            }
        }
        return n;
    }

    private static boolean ofTheGame(LdcInsnNode path) {
        if (!(next(path) instanceof MethodInsnNode made)) return false;
        if (made.desc.startsWith(ONE)) return true;
        return made.desc.startsWith(TWO) && previous(path) instanceof LdcInsnNode namespace && "minecraft".equals(namespace.cst);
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
