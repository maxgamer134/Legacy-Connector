package org.kylebeep.legacyconnector.loader.transform.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * GTNHLib (1.7.10) has a command tree of its own that other mods add to ({@code BrigadierApi}; Nutrition's {@code /nutrition}). A mixin in
 * {@code CommandHandler.executeCommand} looks there when no ordinary command has the name. On servers that do not run commands through that method (it knows
 * Thermos) it registers each of them as an ordinary command instead, as the server starts. The modern game's commands do not go through it either, so that
 * step is taken here too. No umbrella way: the tree and the step that registers it are this library's own classes, no Minecraft or Forge API.
 */
public final class GtnhLibCommands1710 {
    private static final String PROXY = "com/gtnewhorizon/gtnhlib/CommonProxy";

    private GtnhLibCommands1710() {}

    public static boolean apply(ClassNode node) {
        if (!node.name.equals(PROXY)) return false;
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("serverStarting")) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i instanceof MethodInsnNode call && call.owner.equals(PROXY) && call.name.equals("isThermosServer") && call.desc.equals("()Z")) {
                    m.instructions.set(call, new InsnNode(Opcodes.ICONST_1));
                    changed = true;
                }
            }
        }
        return changed;
    }
}
