package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod's RenderSystem.applyModelViewMatrix goes to the layer's helper, which first takes over what the mod wrote into the stack. */
class Mc1201ApplyModelViewTest implements Opcodes {
    @Test
    void theCallGoesToTheHelper() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "test/Draw";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "draw", "()V", null, null);
        node.methods.add(m);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "com/mojang/blaze3d/systems/RenderSystem", "applyModelViewMatrix", "()V", false));
        m.instructions.add(new InsnNode(RETURN));
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);

        Mc1201Migration.apply(node, h);

        MethodInsnNode now = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) now = c;
        assertEquals(Opcodes.INVOKESTATIC, now.getOpcode());
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/ClientCompat", now.owner);
        assertEquals("applyModelViewMatrix", now.name);
    }
}
