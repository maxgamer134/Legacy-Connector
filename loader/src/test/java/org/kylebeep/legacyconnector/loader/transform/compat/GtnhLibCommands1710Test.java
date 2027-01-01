package org.kylebeep.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

class GtnhLibCommands1710Test {
    private static ClassNode proxy(String name) {
        ClassNode n = new ClassNode();
        n.name = name;
        for (String method : new String[] {"serverStarting", "elsewhere"}) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, method, "()Z", null, null);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, name, "isThermosServer", "()Z", false);
            m.visitInsn(Opcodes.IRETURN);
            n.methods.add(m);
        }
        return n;
    }

    @Test
    void onlyTheStepAtTheServersStartIsTaken() {
        ClassNode n = proxy("com/gtnewhorizon/gtnhlib/CommonProxy");
        assertTrue(GtnhLibCommands1710.apply(n));
        assertEquals(Opcodes.ICONST_1, n.methods.get(0).instructions.get(0).getOpcode());
        assertEquals(Opcodes.INVOKESTATIC, n.methods.get(1).instructions.get(0).getOpcode());
        assertFalse(GtnhLibCommands1710.apply(proxy("mod/CommonProxy")));
    }
}
