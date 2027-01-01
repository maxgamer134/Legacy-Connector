package org.kylebeep.legacyconnector.loader.transform;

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

/** The size of the drawing area of 1.13.2 to 1.20.1 mods goes through the game, which a performance mod watches. */
class DrawTargetsRowsTest {
    private static final String HELPER = "org/kylebeep/legacyconnector/core/client/DrawTargets";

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
        Mc1201Migration.apply(node, h, Mc1201Tables.load());
        List<MethodInsnNode> calls = Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i).toList();
        assertEquals(1, calls.size());
        return calls.get(0);
    }

    @Test
    void aSizeSetWithOpenGlReachesTheGame() {
        for (String gl : new String[] {"GL11", "GL11C"}) {
            MethodInsnNode call = rewrite("org/lwjgl/opengl/" + gl, "glViewport", "(IIII)V");
            assertEquals(HELPER, call.owner, gl);
            assertEquals("glViewport", call.name);
            assertEquals("(IIII)V", call.desc);
        }
    }
}
