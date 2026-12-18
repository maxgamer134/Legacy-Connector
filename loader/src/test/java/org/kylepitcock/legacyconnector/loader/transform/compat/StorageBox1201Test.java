package org.kylepitcock.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

class StorageBox1201Test implements Opcodes {
    private static final String MAIN = "net/minecraft/storagebox/mod_StorageBox";
    private static final String PROXY = "net/minecraft/storagebox/ProxyClient";
    private static final String CHANNEL = "legacyconnector/v1_20_1/net/minecraftforge/network/event/EventNetworkChannel";
    private static final String PAYLOAD = "net/minecraft/network/protocol/common/custom/CustomPacketPayload";
    private static final String HELPER_DESC = "(Lnet/neoforged/neoforge/registries/RegisterEvent$RegisterHelper;)V";

    @Test
    void mainChannelAndRegistrationHelpersAreFixedOnlyAfterSuccessfulRegistration() {
        ClassNode node = mainClass();

        assertEquals(4, StorageBox1201.apply(node));
        assertEquals("storagebox:mod_storagebox", node.methods.stream().filter(m -> "<init>".equals(m.name))
                .flatMap(m -> java.util.stream.Stream.of(m.instructions.toArray()))
                .filter(LdcInsnNode.class::isInstance).map(LdcInsnNode.class::cast).map(ldc -> ldc.cst)
                .filter("storagebox:mod_storagebox"::equals).findFirst().orElse(null));
        for (String helper : List.of("registerItems", "registerContainerType", "registerRecipes")) {
            MethodNode method = node.methods.stream().filter(m -> helper.equals(m.name)).findFirst().orElseThrow();
            assertTrue((method.access & ACC_SYNCHRONIZED) != 0);
            assertTrue(node.fields.stream().anyMatch(field -> ("storageboxfix$" + helper).equals(field.name)));
            AbstractInsnNode[] instructions = method.instructions.toArray();
            assertEquals(GETSTATIC, instructions[0].getOpcode());
            assertEquals(IFEQ, instructions[1].getOpcode());
            assertEquals(RETURN, instructions[2].getOpcode());
        }
        assertEmittable(node);
    }

    @Test
    void proxyConvertsBothRawPacketSendsToChannelPayloads() {
        ClassNode node = proxyClass();

        assertEquals(2, StorageBox1201.apply(node));
        long distributorCalls = calls(node, "net/neoforged/neoforge/network/PacketDistributor", "sendToServer");
        assertEquals(2, distributorCalls);
        assertEquals(2, calls(node, "legacyconnector/v1_20_1/net/minecraftforge/network/RawChannels", "fromWire"));
        assertEquals(0, calls(node, "net/minecraft/network/protocol/game/ServerboundCustomPayloadPacket", "<init>"));
        assertEmittable(node);
    }

    @Test
    void unrelatedClassesRemainUntouched() {
        ClassNode node = new ClassNode();
        node.name = "example/NotStorageBox";
        assertEquals(0, StorageBox1201.apply(node));
    }

    private static ClassNode mainClass() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = MAIN;
        node.superName = "java/lang/Object";
        node.fields = new java.util.ArrayList<>();
        node.methods = new java.util.ArrayList<>();
        MethodNode constructor = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.instructions.add(new LdcInsnNode("mod_storagebox"));
        constructor.instructions.add(new MethodInsnNode(INVOKESTATIC, "legacyconnector/v1_20_1/net/minecraftforge/network/NetworkRegistry", "newEventChannel", "()L" + CHANNEL + ";", false));
        constructor.instructions.add(new InsnNode(POP));
        constructor.instructions.add(new InsnNode(RETURN));
        node.methods.add(constructor);
        for (String name : List.of("registerItems", "registerContainerType", "registerRecipes")) {
            MethodNode method = new MethodNode(ACC_PRIVATE | ACC_STATIC, name, HELPER_DESC, null, null);
            method.instructions.add(new InsnNode(RETURN));
            node.methods.add(method);
        }
        return node;
    }

    private static ClassNode proxyClass() {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = PROXY;
        node.superName = "java/lang/Object";
        node.fields = new java.util.ArrayList<>();
        node.methods = new java.util.ArrayList<>();
        MethodNode method = new MethodNode(ACC_PUBLIC, "inputKeyEvent", "()V", null, null);
        for (int i = 0; i < 2; i++) {
            method.instructions.add(new VarInsnNode(ALOAD, 1));
            method.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/client/Minecraft", "getConnection", "()Lnet/minecraft/client/multiplayer/ClientPacketListener;", false));
            method.instructions.add(new TypeInsnNode(NEW, "net/minecraft/network/protocol/game/ServerboundCustomPayloadPacket"));
            method.instructions.add(new InsnNode(DUP));
            method.instructions.add(new TypeInsnNode(NEW, "net/minecraft/resources/ResourceLocation"));
            method.instructions.add(new InsnNode(DUP));
            method.instructions.add(new LdcInsnNode("mod_storagebox"));
            method.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/resources/ResourceLocation", "<init>", "(Ljava/lang/String;)V", false));
            method.instructions.add(new VarInsnNode(ALOAD, i == 0 ? 3 : 4));
            if (i == 0) method.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/storagebox/ChestKeyEventData", "write", "()[B", false));
            method.instructions.add(new MethodInsnNode(INVOKESTATIC, PROXY, "toPacketBuffer", "([B)Lnet/minecraft/network/FriendlyByteBuf;", false));
            method.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/network/protocol/game/ServerboundCustomPayloadPacket", "<init>", "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)V", false));
            method.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/client/multiplayer/ClientPacketListener", "send", "(Lnet/minecraft/network/protocol/Packet;)V", false));
            method.instructions.add(new InsnNode(RETURN));
        }
        node.methods.add(method);
        return node;
    }

    private static void assertEmittable(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        assertTrue(writer.toByteArray().length > 0);
    }

    private static long calls(ClassNode node, String owner, String name) {
        return node.methods.stream().flatMap(method -> java.util.stream.Stream.of(method.instructions.toArray()))
                .filter(MethodInsnNode.class::isInstance).map(MethodInsnNode.class::cast)
                .filter(call -> owner.equals(call.owner) && name.equals(call.name)).count();
    }
}
