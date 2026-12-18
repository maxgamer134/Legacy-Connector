package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A frame's method name goes through Frames1192 with the SRG ids the jar's own constants name. */
class FrameNames1192PassTest {
    @Test
    void getMethodNameCarriesTheJarsSrgIds() {
        ClassNode list = new ClassNode();
        list.version = Opcodes.V17;
        list.name = "m/Callers";
        list.superName = "java/lang/Object";
        list.fields.add(new FieldNode(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "SKIP", "Ljava/lang/String;", null, "Gui:m_93009_"));
        MethodNode clinit = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.instructions.add(new LdcInsnNode("net.minecraft.client.gui.Gui.m_93030_, plain text"));
        clinit.instructions.add(new InsnNode(Opcodes.POP));
        clinit.instructions.add(new InsnNode(Opcodes.RETURN));
        list.methods.add(clinit);

        ClassNode walker = new ClassNode();
        walker.version = Opcodes.V17;
        walker.name = "m/Walker";
        walker.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "name", "(Ljava/lang/StackTraceElement;)Ljava/lang/String;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StackTraceElement", "getMethodName", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        walker.methods.add(m);

        Mc1201Hierarchy h = new Mc1201Hierarchy().add(list).add(walker);
        assertEquals(1, FrameNames1192Pass.apply(walker, h));
        List<String> seen = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof LdcInsnNode ldc) seen.add("ldc " + ldc.cst);
            if (in instanceof MethodInsnNode mi) seen.add(mi.owner + "." + mi.name + mi.desc);
        }
        assertEquals(List.of("ldc Gui:m_93009_ Gui:m_93030_", FrameNames1192Pass.HELPER + ".methodName(Ljava/lang/StackTraceElement;Ljava/lang/String;)Ljava/lang/String;"), seen);
    }
}
