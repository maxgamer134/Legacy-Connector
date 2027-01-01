package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class Payload120PassTest {
    private static final String PAYLOAD = "net/minecraft/network/protocol/common/custom/CustomPacketPayload";

    @Test
    void anOldPayloadTakesTheLayersInterface() {
        ClassNode node = new ClassNode();
        node.name = "m/Payload";
        node.interfaces.add(PAYLOAD);
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "(L" + PAYLOAD + ";)V", null, null);
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, PAYLOAD, "id", "()Lnet/minecraft/resources/ResourceLocation;", true));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        assertEquals(2, Payload120Pass.apply(node));
        assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyPayload120"), node.interfaces);
        MethodInsnNode call = (MethodInsnNode) m.instructions.getFirst();
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals("idOf", call.name);
    }
}
