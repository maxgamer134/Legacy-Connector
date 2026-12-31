package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge has its toss event since Minecraft 1.3. Before that {@code EntityPlayer.dropPlayerItem(stack)} was nothing but
 * {@code dropPlayerItemWithRandomChoice(stack, false)}, and the drop key's method dropped the same way, so in the jars of 1.2.5 and older both become the
 * bare drop (the names are those of 1.4.7, whose tables these jars share: there they are the toss with the event). In 1.0 and 1.1 the drop key's method
 * returned nothing. Runs before {@link BridgeMethods}.
 */
public final class Pre13Drops {
    private Pre13Drops() {}

    private static final String MC = "legacyconnector/v1_7_10/net/minecraft/";
    private static final String PLAYER = MC + "entity/player/EntityPlayer";
    private static final String STACK = "L" + MC + "item/ItemStack;";
    private static final String DROPPED = "L" + MC + "entity/item/EntityItem;";

    /** @return the number of calls rewritten */
    public static int apply(ClassNode node, Hierarchy h) {
        int n = 0;
        for (MethodNode method : node.methods) {
            if (method.instructions == null) continue;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode m)) continue;
                boolean stack = m.name.equals("dropPlayerItem") && m.desc.equals("(" + STACK + ")" + DROPPED);
                boolean held = m.name.equals("mcc125$dropItem") && (m.desc.equals("()" + DROPPED) || m.desc.equals("()V"));
                if (!stack && !held || !onThePlayer(m, h)) continue;
                if (stack) {
                    method.instructions.insertBefore(m, new InsnNode(Opcodes.ICONST_0));
                    method.maxStack++;
                    m.name = "dropPlayerItemWithRandomChoice";
                    m.desc = "(" + STACK + "Z)" + DROPPED;
                } else {
                    m.name = "mcc125$dropHeld";
                    if (m.desc.equals("()V")) {
                        m.desc = "()" + DROPPED;
                        method.instructions.insert(m, new InsnNode(Opcodes.POP));
                        method.maxStack = Math.max(method.maxStack, 1);
                    }
                }
                n++;
            }
        }
        return n;
    }

    /** Whether the call means the game's method: a player class of a mod that has its own keeps it. */
    private static boolean onThePlayer(MethodInsnNode m, Hierarchy h) {
        Set<String> seen = new HashSet<>();
        for (String c = m.owner; c != null && seen.add(c); ) {
            ClassInfo info = h.find(c);
            if (info == null || h.isShim(c)) break;
            if (info.hasMethod(m.name, m.desc)) return false;
            c = info.superName;
        }
        return h.isSubclassOf(m.owner, PLAYER);
    }
}
