package org.kylepitcock.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class EvilCraftJeiRegistrar1201Test implements Opcodes {
    private static final String DESC = "Ljava/util/function/Consumer;";

    private static ClassNode withField(String name, int op) {
        ClassNode n = new ClassNode();
        n.name = name;
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "m", "()V", null, null);
        if (op == PUTSTATIC) m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new FieldInsnNode(op, EvilCraftJeiRegistrar1201.CONFIG, EvilCraftJeiRegistrar1201.FIELD, DESC));
        if (op == GETSTATIC) m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        return n;
    }

    @Test
    void theClientReadGetsThePendingRegistrar() {
        ClassNode n = withField(EvilCraftJeiRegistrar1201.LOADER, GETSTATIC);
        assertEquals(1, EvilCraftJeiRegistrar1201.apply(n));
        MethodInsnNode call = (MethodInsnNode) n.methods.get(0).instructions.get(1);
        assertEquals("orPending", call.name);
        assertEquals(EvilCraftJeiRegistrar1201.RUNTIME, call.owner);
    }

    @Test
    void jeisStoreHandsOverWhatCameFirst() {
        ClassNode n = withField(EvilCraftJeiRegistrar1201.CONFIG, PUTSTATIC);
        assertEquals(1, EvilCraftJeiRegistrar1201.apply(n));
        MethodInsnNode call = (MethodInsnNode) n.methods.get(0).instructions.get(1);
        assertEquals("registered", call.name);
        assertTrue(n.methods.get(0).instructions.get(2) instanceof FieldInsnNode);
    }

    @Test
    void otherClassesAreLeft() {
        assertEquals(0, EvilCraftJeiRegistrar1201.apply(withField("some/Other", GETSTATIC)));
    }
}
