package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Which jars get the pose of a level stage with the camera's rotation in it: those whose own classes hand matrices to GL. */
class RawPose1201PassTest {
    private static ClassNode asks() {
        return one("mod/Listener", RawPose1201Pass.REWRITTEN, "levelStagePose", "(L" + RawPose1201Pass.EVENT + ";)" + RawPose1201Pass.POSE);
    }

    private static ClassNode one(String name, String owner, String method, String desc) {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "run", "(L" + RawPose1201Pass.EVENT + ";)V", null, null);
        // only the call matters: the pass reads no frames
        m.visitMethodInsn(Opcodes.INVOKESTATIC, owner, method, desc, false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(8, 8);
        node.methods.add(m);
        return node;
    }

    private static String asked(ClassNode... others) {
        ClassNode listener = asks();
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(listener);
        for (ClassNode other : others) h.add(other);
        RawPose1201Pass.apply(listener, h);
        for (AbstractInsnNode in : listener.methods.get(0).instructions) if (in instanceof MethodInsnNode c) return c.owner + "." + c.name;
        throw new AssertionError();
    }

    private static final String WHOLE = RawPose1201Pass.HELPER + ".pose", USUAL = RawPose1201Pass.REWRITTEN + ".levelStagePose";

    @Test
    void aJarThatUploadsMatricesGetsTheWholePose() {
        assertEquals(WHOLE, asked(one("mod/Program", "org/lwjgl/opengl/GL20", "glUniformMatrix4fv", "(IZLjava/nio/FloatBuffer;)V")));
        assertEquals(WHOLE, asked(one("mod/Program", "org/lwjgl/opengl/GL20C", "nglUniformMatrix4fv", "(IIZJ)V")));
        assertEquals(WHOLE, asked(one("mod/Program", "com/mojang/blaze3d/platform/GlStateManager", "_glUniformMatrix4", "(IZLjava/nio/FloatBuffer;)V")));
        assertEquals(WHOLE, asked(one("mod/Program", "com/mojang/blaze3d/systems/RenderSystem", "glUniformMatrix4", "(IZLjava/nio/FloatBuffer;)V")));
    }

    @Test
    void everyOtherJarKeepsTheUsualOne() {
        assertEquals(USUAL, asked());
        assertEquals(USUAL, asked(one("mod/Program", "org/lwjgl/opengl/GL20", "glUniform1i", "(II)V")));
        assertEquals(USUAL, asked(one("mod/Program", "mod/Math", "uploadUniformMatrix4", "()V")));
    }
}
