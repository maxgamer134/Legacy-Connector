package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class OldTextures1165PassTest {
    private static String sent(String owner, String name, String desc) {
        ClassNode node = new ClassNode();
        node.name = "test/Draw";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "draw", "()V", null, null);
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, desc, false));
        node.methods.add(m);
        int n = OldTextures1165Pass.apply(node);
        MethodInsnNode call = (MethodInsnNode) m.instructions.getFirst();
        assertEquals(desc, call.desc);
        assertEquals(n == 1, call.owner.equals(name.contains("Tex") || name.contains("tex") ? OldTextures1165Pass.HELPER : OldTextures1165Pass.STATE_HELPER));
        return n == 0 ? null : call.name;
    }

    @Test
    void textureCallsGoToTheHelperWhateverClassTheyName() {
        String image = "(IIIIIIIILjava/nio/ByteBuffer;)V";
        for (String gl : new String[] {"GL11", "GL11C", "GL20", "GL30", "GL32C", "GL43", "GL46C"}) assertEquals("glTexImage2D", sent("org/lwjgl/opengl/" + gl, "glTexImage2D", image));
        assertEquals("glTexSubImage2D", sent("org/lwjgl/opengl/GL11", "glTexSubImage2D", "(IIIIIIIIJ)V"));
        assertEquals("glCopyTexImage2D", sent("org/lwjgl/opengl/GL30", "glCopyTexImage2D", "(IIIIIIII)V"));
        assertEquals("glTexParameteri", sent("org/lwjgl/opengl/GL11", "glTexParameteri", "(III)V"));
        assertEquals("glGetTexImage", sent("org/lwjgl/opengl/GL11C", "glGetTexImage", "(IIII[I)V"));
        assertEquals("glTexParameterfv", sent("org/lwjgl/opengl/GL11", "glTexParameterfv", "(II[F)V"));
    }

    /** The helper keeps what it knows by the texture's name, and the driver gives a deleted name out again. */
    @Test
    void deletionsAreSeen() {
        assertEquals("glDeleteTextures", sent("org/lwjgl/opengl/GL11", "glDeleteTextures", "(I)V"));
        assertEquals("glDeleteTextures", sent("org/lwjgl/opengl/GL20C", "glDeleteTextures", "(Ljava/nio/IntBuffer;)V"));
        assertEquals("glDeleteTextures", sent("org/lwjgl/opengl/GL30", "glDeleteTextures", "([I)V"));
        assertEquals("nglDeleteTextures", sent("org/lwjgl/opengl/GL11C", "nglDeleteTextures", "(IJ)V"));
    }

    @Test
    void theGamesOwnNamesForThemDoToo() {
        assertEquals("glTexParameteri", sent("com/mojang/blaze3d/systems/RenderSystem", "texParameter", "(III)V"));
        assertEquals("glTexParameterf", sent("com/mojang/blaze3d/platform/GlStateManager", "_texParameter", "(IIF)V"));
        assertEquals("glGetTexImage", sent("com/mojang/blaze3d/platform/GlStateManager", "_getTexImage", "(IIIIJ)V"));
        assertEquals("glTexImage2D", sent("com/mojang/blaze3d/platform/GlStateManager", "_texImage2D", "(IIIIIIIILjava/nio/IntBuffer;)V"));
    }

    @Test
    void settingsGoToTheirs() {
        assertEquals("glHint", sent("org/lwjgl/opengl/GL11", "glHint", "(II)V"));
        assertEquals("glDrawBuffer", sent("org/lwjgl/opengl/GL30", "glDrawBuffer", "(I)V"));
        assertEquals("glReadBuffer", sent("org/lwjgl/opengl/GL11C", "glReadBuffer", "(I)V"));
        assertEquals("glPolygonMode", sent("org/lwjgl/opengl/GL20C", "glPolygonMode", "(II)V"));
        assertEquals(null, sent("org/lwjgl/opengl/GL20", "glDrawBuffers", "([I)V"));
    }

    @Test
    void otherCallsStay() {
        assertEquals(null, sent("org/lwjgl/opengl/GL32", "glTexImage2DMultisample", "(IIIIIZ)V"));
        assertEquals(null, sent("org/lwjgl/opengl/GL30", "glTexParameterIiv", "(II[I)V"));
        assertEquals(null, sent("org/lwjgl/opengl/GL11", "glDrawArrays", "(III)V"));
        assertEquals(null, sent("org/lwjgl/opengl/GL45C", "glTextureParameteri", "(III)V"));
        assertEquals(null, sent("test/Other", "glTexImage2D", "(IIIIIIIILjava/nio/ByteBuffer;)V"));
    }
}
