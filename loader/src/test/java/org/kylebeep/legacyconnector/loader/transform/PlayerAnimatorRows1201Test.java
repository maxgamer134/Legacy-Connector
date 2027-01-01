package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** A mod written for Player Animation Lib 1.x against the installed 2.x: the registry's answer comes through the layer and keeps the mod's type. */
class PlayerAnimatorRows1201Test implements Opcodes {
    private static final String RL = "net/minecraft/resources/ResourceLocation", ANIMATION = "dev/kosmx/playerAnim/core/data/KeyframeAnimation";

    @Test
    void theRegistryIsAskedThroughTheHelper() {
        for (String source : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) {
            ClassNode n = new ClassNode();
            n.version = V17;
            n.name = "mod/Anims";
            n.superName = "java/lang/Object";
            MethodNode m = new MethodNode(ACC_STATIC, "find", "(L" + RL + ";)V", null, null);
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKESTATIC, "dev/kosmx/playerAnim/minecraftApi/PlayerAnimationRegistry", "getAnimation",
                    "(L" + RL + ";)L" + ANIMATION + ";", false));
            m.instructions.add(new InsnNode(POP));
            m.instructions.add(new InsnNode(RETURN));
            n.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(n);
            Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
            List<String> done = new ArrayList<>();
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode c) done.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
                if (in instanceof TypeInsnNode t) done.add("cast " + t.desc);
            }
            assertEquals(List.of("PlayerAnimatorCompat.getAnimation", "cast " + ANIMATION), done, source);
        }
    }
}
