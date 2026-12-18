package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A 1.20.1 mod asking whether the game is a production build always hears yes, also when the host runs from a development workspace. */
class LegacyProduction1201Test implements Opcodes {
    @Test
    void isProductionGoesToTheHelper() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Mod";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "isDev", "()Z", null, null);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/neoforged/fml/loading/FMLLoader", "isProduction", "()Z", false));
        m.instructions.add(new InsnNode(IRETURN));
        n.methods.add(m);

        assertEquals(1, ForgeApiRewrites1201.apply(n));

        MethodInsnNode call = (MethodInsnNode) m.instructions.getFirst();
        assertEquals("legacyconnector/v1_20_1/Early1201.isProduction()Z", call.owner + "." + call.name + call.desc);
        assertEquals(INVOKESTATIC, call.getOpcode());
    }

    @Test
    void theProductionFieldGivesTheSameAnswer() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Plugin";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "audit", "()Z", null, null);
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "net/neoforged/fml/loading/FMLEnvironment", "production", "Z"));
        m.instructions.add(new InsnNode(IRETURN));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);

        Mc1201Migration.apply(n, h);

        MethodInsnNode call = (MethodInsnNode) m.instructions.getFirst();
        assertEquals("legacyconnector/v1_20_1/Early1201.isProduction()Z", call.owner + "." + call.name + call.desc);
    }
}
