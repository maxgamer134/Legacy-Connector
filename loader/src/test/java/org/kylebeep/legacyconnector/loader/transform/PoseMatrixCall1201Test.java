package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@code PoseStack.mulPoseMatrix} is not 1.21.1's {@code mulPose(Matrix4f)}, which changes the normals too. */
class PoseMatrixCall1201Test implements Opcodes {
    private static final String STACK = "com/mojang/blaze3d/vertex/PoseStack", MATRIX = "(Lorg/joml/Matrix4f;)V", HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/ClientCompat";

    private static MethodInsnNode call(String sup, int op, String name) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "m/Draws";
        n.superName = sup;
        MethodNode m = new MethodNode(ACC_PUBLIC, name, op == INVOKESPECIAL ? MATRIX : "(L" + STACK + ";Lorg/joml/Matrix4f;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, op == INVOKESPECIAL ? 0 : 1));
        m.instructions.add(new VarInsnNode(ALOAD, op == INVOKESPECIAL ? 1 : 2));
        m.instructions.add(new MethodInsnNode(op, STACK, "mulPoseMatrix", MATRIX, false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = 3;
        m.maxStack = 2;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n));
        for (MethodNode x : n.methods) for (AbstractInsnNode in : x.instructions) if (in instanceof MethodInsnNode c && c.name.toLowerCase(java.util.Locale.ROOT).contains("mulpose")) return c;
        throw new AssertionError("the call is gone");
    }

    @Test
    void theCallGoesToThePoseAlone() {
        MethodInsnNode c = call("java/lang/Object", INVOKEVIRTUAL, "draw");
        assertEquals(HELPER + ".mulPoseMatrix(L" + STACK + ";Lorg/joml/Matrix4f;)V", c.owner + "." + c.name + c.desc);
    }

    @Test
    void aModsOwnStackIsAskedWhicheverClassIsTranslatedFirst() {
        // its override is mulPose, which the game calls too: the caller names it, or the helper finds it on the stack's class
        assertEquals("m/Own.mulPose", callOnAModsStack(false));
        assertEquals(HELPER + ".mulPoseMatrix", callOnAModsStack(true));
    }

    private static String callOnAModsStack(boolean stackFirst) {
        ClassNode own = new ClassNode();
        own.version = V17;
        own.access = ACC_PUBLIC;
        own.name = "m/Own";
        own.superName = STACK;
        MethodNode over = new MethodNode(ACC_PUBLIC, "mulPoseMatrix", MATRIX, null, null);
        over.instructions.add(new InsnNode(RETURN));
        own.methods.add(over);
        ClassNode user = new ClassNode();
        user.version = V17;
        user.access = ACC_PUBLIC;
        user.name = "m/User";
        user.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC, "draw", "(Lm/Own;Lorg/joml/Matrix4f;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "m/Own", "mulPoseMatrix", MATRIX, false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = 3;
        m.maxStack = 2;
        user.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(own).add(user);
        Mc1201Migration.apply(stackFirst ? own : user, h);
        Mc1201Migration.apply(stackFirst ? user : own, h);
        assertEquals("mulPose", over.name);
        MethodInsnNode c = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode x) c = x;
        return c.owner + "." + c.name;
    }

    @Test
    void aSuperCallInAModsOwnStackToo() {
        MethodInsnNode c = call(STACK, INVOKESPECIAL, "mulPoseMatrix");
        assertEquals(HELPER + ".superMulPoseMatrix", c.owner + "." + c.name);
    }
}
