package org.kylebeep.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The config's dimension id comes from the hook, which also gets the config object to set it again. */
class TwilightForestApi1122Test implements Opcodes {
    private static List<String> constructor(String nativeId) {
        ClassNode n = new ClassNode();
        n.name = "twilightforest/TFConfig$Dimension";
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new IntInsnNode(BIPUSH, 7));
        m.instructions.add(new FieldInsnNode(PUTFIELD, n.name, "dimensionID", "I"));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        TwilightForestApi1122.isolate(nativeId, n);
        List<String> out = new ArrayList<>();
        for (var i : m.instructions) out.add(i instanceof MethodInsnNode call ? call.name + call.desc : Integer.toString(i.getOpcode()));
        return out;
    }

    @Test
    void theHookGetsTheConfigAfterItsNumberIsSet() {
        assertEquals(List.of("25", "<init>()V", "25", "dimensionId()I", "181", "25", "config(Ljava/lang/Object;)V", "177"), constructor("twilightforest"));
        assertEquals(List.of("25", "<init>()V", "25", "16", "181", "177"), constructor("another"));
    }
}
