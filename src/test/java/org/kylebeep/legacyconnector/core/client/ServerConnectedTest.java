package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.neoforged.bus.api.BusBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** Legacy mods hear of a connection once, and before the login packet makes the client's level. */
class ServerConnectedTest {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void everyConnectionIsToldOnce() {
        List<Connection> told = new ArrayList<>();
        List<String> addresses = new ArrayList<>();
        ServerConnected.listen(BusBuilder.builder().build(), c -> {
            told.add(c);
            addresses.add(ServerConnected.address());
        });
        ServerConnected.ended();
        Connection first = new Connection(PacketFlow.CLIENTBOUND), second = new Connection(PacketFlow.CLIENTBOUND);
        ServerConnected.tell(null, null);
        ServerConnected.tell(first, new ServerData("a server", "example.org:25570", ServerData.Type.OTHER));
        ServerConnected.tell(first, null); // the login event after the packet
        assertEquals("example.org:25570", ServerConnected.address());
        ServerConnected.tell(second, null);
        ServerConnected.ended();
        ServerConnected.tell(second, null); // left and joined
        assertEquals(List.of(first, second, second), told);
        assertEquals(List.of("example.org:25570", "", ""), addresses);
        ServerConnected.ended();
    }

    /** The place of {@code ClientPacketListenerConnectedMixin}: the level's constructor already asks the dimension, before its load event. */
    @Test
    void theLoginPacketMakesTheLevelAfterTheHook() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = net.minecraft.client.multiplayer.ClientPacketListener.class.getResourceAsStream("ClientPacketListener.class")) {
            new ClassReader(in).accept(node, 0);
        }
        var login = node.methods.stream().filter(m -> m.name.equals("handleLogin")).findFirst().orElseThrow();
        int hook = -1, level = -1, at = 0;
        for (AbstractInsnNode insn : login.instructions) {
            if (hook < 0 && insn instanceof MethodInsnNode call && call.name.equals("ensureRunningOnSameThread")) hook = at;
            if (level < 0 && insn.getOpcode() == Opcodes.NEW && ((TypeInsnNode) insn).desc.equals("net/minecraft/client/multiplayer/ClientLevel")) level = at;
            at++;
        }
        assertTrue(hook >= 0 && level > hook, hook + " " + level);
    }
}
