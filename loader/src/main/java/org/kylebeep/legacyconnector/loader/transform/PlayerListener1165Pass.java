package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Up to 1.16.5 the server's player was itself the listener of the menu it has open; 1.17 gave it a listener object of its own. A mod's menu asked its
 * listeners {@code instanceof ServerPlayer} and sent the player what the menu shows. In the classes that deal with menu listeners these tests and casts take
 * the player's listener for the player, and a player cast to a listener is its listener. What is called on a listener is in {@code mc-calls.tsv}. Host names.
 */
final class PlayerListener1165Pass {
    static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/PlayerListeners1165";
    static final String LISTENER = "net/minecraft/world/inventory/ContainerListener";
    private static final String SERVER_PLAYER = "net/minecraft/server/level/ServerPlayer", PLAYER = "net/minecraft/world/entity/player/Player";

    private PlayerListener1165Pass() {}

    static int apply(ClassNode node) {
        if (!dealsWithListeners(node)) return 0;
        int changed = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode in = method.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof TypeInsnNode type)) continue;
                String name = switch (type.desc) {
                    case SERVER_PLAYER -> "ServerPlayer";
                    case PLAYER -> "Player";
                    case LISTENER -> "Listener";
                    default -> null;
                };
                if (name == null) continue;
                MethodInsnNode now = switch (type.getOpcode()) {
                    case Opcodes.INSTANCEOF -> helper("is" + name, "(Ljava/lang/Object;)Z");
                    case Opcodes.CHECKCAST -> helper("as" + name, "(Ljava/lang/Object;)L" + type.desc + ";");
                    default -> null;
                };
                if (now == null) continue;
                method.instructions.set(in, now);
                in = now;
                changed++;
            }
        }
        return changed;
    }

    private static boolean dealsWithListeners(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.desc.contains(LISTENER)) return true;
            for (AbstractInsnNode in : method.instructions) {
                if (in instanceof TypeInsnNode type && type.desc.equals(LISTENER)) return true;
                if (in instanceof MethodInsnNode call && (call.owner.equals(LISTENER) || call.desc.contains(LISTENER))) return true;
                // the menu's own list, whose elements a loop may take as plain objects
                if (in instanceof FieldInsnNode field && field.name.equals("containerListeners")) return true;
            }
        }
        return false;
    }

    private static MethodInsnNode helper(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, name, desc, false);
    }
}
