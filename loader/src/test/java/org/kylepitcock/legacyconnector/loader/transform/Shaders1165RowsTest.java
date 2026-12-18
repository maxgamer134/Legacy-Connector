package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** 1.16 shader programs of mods (ShaderLoader, ShaderLinkHelper, raw uniforms) reach the layer's virtual programs through stage A1 rows. */
class Shaders1165RowsTest {
    private static final String HELPER = "org/kylepitcock/legacyconnector/v1_16_5/client/Shaders1165";

    private static MethodInsnNode rewrite(String owner, String name, String desc) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/ShaderUser";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "run", desc, null, null);
        int slot = 0;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
        m.maxStack = Math.max(1, slot);
        m.maxLocals = slot;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.load(ForwardStage.A1_1165));
        List<MethodInsnNode> calls = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i).toList();
        assertEquals(1, calls.size());
        return calls.get(0);
    }

    @Test
    void programStagesAndLinkingBecomeVirtualPrograms() {
        MethodInsnNode compile = rewrite("com/mojang/blaze3d/shaders/Program", "compileShader",
                "(Lcom/mojang/blaze3d/shaders/Program$Type;Ljava/lang/String;Ljava/io/InputStream;Ljava/lang/String;)Lcom/mojang/blaze3d/shaders/Program;");
        assertEquals(HELPER, compile.owner);
        assertEquals("compileShader", compile.name);
        MethodInsnNode link = rewrite("com/mojang/blaze3d/shaders/ProgramManager", "linkProgram", "(Lcom/mojang/blaze3d/shaders/Effect;)V");
        assertEquals(HELPER, link.owner);
        assertEquals("(Lcom/mojang/blaze3d/shaders/Shader;)V", link.desc);
        assertEquals(HELPER, rewrite("com/mojang/blaze3d/shaders/ProgramManager", "createProgram", "()I").owner);
        assertEquals("useProgram", rewrite("com/mojang/blaze3d/shaders/ProgramManager", "glUseProgram", "(I)V").name);
    }

    @Test
    void rawUniformCallsGoThroughTheHelper() {
        String gl = "com/mojang/blaze3d/platform/GlStateManager";
        assertEquals(HELPER, rewrite(gl, "_glGetUniformLocation", "(ILjava/lang/CharSequence;)I").owner);
        assertEquals("uniform1i", rewrite(gl, "_glUniform1i", "(II)V").name);
        MethodInsnNode m4 = rewrite("com/mojang/blaze3d/systems/RenderSystem", "glUniformMatrix4", "(IZLjava/nio/FloatBuffer;)V");
        assertEquals(HELPER, m4.owner);
        assertEquals("uniformMatrix4", m4.name);
        assertEquals("uniform3", rewrite(gl, "_glUniform3", "(ILjava/nio/FloatBuffer;)V").name);
    }

    @Test
    void rawLwjglAndGlStateManagerProgramsGetTwins() {
        String raw = "org/kylepitcock/legacyconnector/v1_16_5/client/RawPrograms1165";
        assertEquals(raw, rewrite("org/lwjgl/opengl/GL20", "glUseProgram", "(I)V").owner);
        assertEquals(raw, rewrite("org/lwjgl/opengl/GL20", "glUniformMatrix4fv", "(IZ[F)V").owner);
        MethodInsnNode arb = rewrite("org/lwjgl/opengl/ARBShaderObjects", "glUniform1fARB", "(IF)V");
        assertEquals(raw, arb.owner);
        assertEquals("glUniform1f", arb.name);
        assertEquals(raw, rewrite("org/lwjgl/opengl/ARBShaderObjects", "glLinkProgramARB", "(I)V").owner);
        // 1.21.1's GlStateManager has no (int, CharSequence) source call
        MethodInsnNode src = rewrite("com/mojang/blaze3d/platform/GlStateManager", "glShaderSource", "(ILjava/lang/CharSequence;)V");
        assertEquals(raw, src.owner);
        assertEquals(raw, rewrite("org/lwjgl/opengl/GL11", "glDrawArrays", "(III)V").owner);
    }
}
