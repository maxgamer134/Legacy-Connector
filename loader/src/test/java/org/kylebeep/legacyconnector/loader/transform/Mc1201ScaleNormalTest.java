package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mod's PoseStack.scale goes to the layer's helper. */
class Mc1201ScaleNormalTest implements Opcodes {
    /** The helper asks the stack's own method: a super call that went there came back for ever. */
    @Test
    void theSuperCallOfAModsOwnStackStays() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "test/Own";
        node.superName = "com/mojang/blaze3d/vertex/PoseStack";
        MethodNode m = new MethodNode(ACC_PUBLIC, "scale", "(FFF)V", null, null);
        node.methods.add(m);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= 3; i++) m.instructions.add(new VarInsnNode(FLOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, node.superName, "scale", "(FFF)V", false));
        m.instructions.add(new InsnNode(RETURN));
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);

        Mc1201Migration.apply(node, h);

        MethodInsnNode now = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) now = c;
        assertEquals(Opcodes.INVOKESPECIAL, now.getOpcode());
        assertEquals("com/mojang/blaze3d/vertex/PoseStack.scale", now.owner + "." + now.name);
    }

    @Test
    void theCallGoesToTheHelper() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "test/Draw";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "draw", "(Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V", null, null);
        node.methods.add(m);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= 3; i++) m.instructions.add(new VarInsnNode(FLOAD, i));
        MethodInsnNode call = new MethodInsnNode(INVOKEVIRTUAL, "com/mojang/blaze3d/vertex/PoseStack", "scale", "(FFF)V", false);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(RETURN));
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);

        Mc1201Migration.apply(node, h);

        MethodInsnNode now = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) now = c;
        assertEquals(Opcodes.INVOKESTATIC, now.getOpcode());
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/ClientCompat", now.owner);
        assertEquals("scale", now.name);
    }
}
