package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class RegistryBufBridge1201Test {
    @Test
    void containerFactoryAdaptsErasedCreateWithoutDuplicatingTheBridge() {
        var node = new ClassNode();
        node.name = "example/Factory";
        String desc = "(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/FriendlyByteBuf;)Lnet/minecraft/world/inventory/AbstractContainerMenu;";
        node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE, "create", desc, null, null));
        assertEquals(0, RegistryBufBridge1201.apply(node, null));
        node.interfaces.add("net/neoforged/neoforge/network/IContainerFactory");
        assertEquals(1, RegistryBufBridge1201.apply(node, null));
        var bridge = node.methods.getLast();
        assertEquals(desc.replace("/FriendlyByteBuf;", "/RegistryFriendlyByteBuf;"), bridge.desc);
        assertEquals(desc, ((MethodInsnNode) bridge.instructions.getLast().getPrevious()).desc);
        assertEquals(0, RegistryBufBridge1201.apply(node, null));
    }
}
