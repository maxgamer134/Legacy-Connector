package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.Screen;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.ServerPlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import legacyconnector.vb1_7_3.net.minecraft.server.MinecraftServer;
import legacyconnector.vb1_7_3.net.minecraft.server.command.*;
import legacyconnector.vb1_7_3.net.minecraft.src.*;
import legacyconnector.vb1_7_3.net.minecraft.src.forge.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** ModLoaderMP's dispatch, its packet's bytes, and the special armour rule. The connection itself needs a game. */
class ModLoaderMpB173Test {
    static class First extends BaseModMp {
        final List<String> seen = new ArrayList<>();
        final Screen screen = new Screen();
        @Override public String Version() { return "1"; }
        @Override public void HandlePacket(Packet230ModLoader packet) { seen.add("client " + packet.packetType); }
        @Override public void HandlePacket(Packet230ModLoader packet, ServerPlayerEntity player) { seen.add("server " + packet.packetType); }
        @Override public void HandleSendKey(ServerPlayerEntity player, int key) { seen.add("key " + key); }
        @Override public void HandleTileEntityPacket(int x, int y, int z, int type, int[] ints, float[] floats, String[] strings) {
            seen.add("tile " + x + " " + y + " " + z + " " + type + " " + java.util.Arrays.toString(ints) + " " + strings[0]);
        }
        @Override public Screen HandleGUI(int id) { return id == 7001 ? screen : null; }
        @Override public boolean HandleCommand(String command, String username, CommandOutput output, ServerCommandHandler console) {
            if (!command.startsWith("first")) return false;
            output.sendMessage(username + " ran " + command);
            return true;
        }
        @Override public void GetCommandInfo(CommandOutput output) { output.sendMessage("first help"); }
    }
    static final class Second extends First {}

    static final First FIRST = new First();
    static final Second SECOND = new Second();

    @BeforeAll static void boot() throws Exception {
        InteractionManagerB173Test.bootstrap();
        ContentB173.addMod(FIRST);
        ContentB173.addMod(SECOND);
    }

    @Test void findsTheLoadedModOfAClass() {
        assertSame(FIRST, ModLoaderMp.GetModInstance(First.class));
        assertSame(SECOND, ModLoaderMp.GetModInstance(Second.class));
        assertNull(ModLoaderMp.GetModInstance(String.class));
    }

    @Test void packetsReachTheModWithTheirId() {
        FIRST.seen.clear(); SECOND.seen.clear();
        var packet = new Packet230ModLoader();
        packet.packetType = 13;
        ModLoaderMp.SendPacketToAll(SECOND, packet);
        assertEquals(SECOND.getId(), packet.modId);
        ModLoaderMp.HandleAllPackets(packet);
        ModLoaderMp.HandleAllPackets(packet, null);
        assertEquals(List.of("client 13", "server 13"), SECOND.seen);
        assertTrue(FIRST.seen.isEmpty());
        ModLoaderMp.mcc$left();
    }

    @Test void aPacketWithoutAModIsRefused() {
        assertInstanceOf(IllegalArgumentException.class, assertThrows(RuntimeException.class, () -> ModLoaderMp.SendPacket(null, new Packet230ModLoader())).getCause());
        assertInstanceOf(IllegalArgumentException.class, assertThrows(RuntimeException.class, () -> ModLoaderMp.SendPacketTo(null, null, new Packet230ModLoader())).getCause());
    }

    @Test void keysAndTilePacketsUseModLoaderMpsOwnId() {
        FIRST.seen.clear();
        var key = new Packet230ModLoader();
        key.modId = "ModLoaderMP".hashCode();
        key.packetType = 1;
        key.dataInt = new int[] {FIRST.getId(), 33};
        ModLoaderMp.HandleAllPackets(key, null);
        var tile = (Packet230ModLoader) ModLoaderMp.GetTileEntityPacket(FIRST, 1, 2, 3, 4, new int[] {5, 6}, null, new String[] {"s"});
        assertTrue(tile.worldPacket);
        ModLoaderMp.HandleAllPackets(tile);
        assertEquals(List.of("key 33", "tile 1 2 3 4 [5, 6] s"), FIRST.seen);
        ModLoaderMp.mcc$left();
    }

    @Test void theFirstModKeepsAWindowId() {
        ModLoaderMp.RegisterGUI(FIRST, 7001);
        ModLoaderMp.RegisterGUI(SECOND, 7001);
        assertSame(FIRST.screen, ModLoaderMp.mcc$screen(7001));
        assertNull(ModLoaderMp.mcc$screen(7002));
    }

    @Test void commandsGoToEveryMod() {
        var said = new ArrayList<String>();
        var output = new CommandOutput() {
            @Override public void sendMessage(String message) { said.add(message); }
            @Override public String getName() { return "CONSOLE"; }
        };
        assertFalse(ModLoaderMp.handleCommand("other", "CONSOLE", output, ServerCommandHandler.mcc$instance()));
        assertTrue(ModLoaderMp.handleCommand("first a", "CONSOLE", output, ServerCommandHandler.mcc$instance()));
        assertEquals(List.of("CONSOLE ran first a", "CONSOLE ran first a"), said);
        ModLoaderMp.getCommandInfo(output);
        assertEquals(4, said.size());
    }

    @Test void packetBytesComeBack() throws IOException {
        var packet = new Packet230ModLoader();
        packet.modId = -5; packet.packetType = 9;
        packet.dataInt = new int[] {1, Integer.MIN_VALUE};
        packet.dataFloat = null;
        packet.dataString = new String[] {"", "\u00a7grün"};
        var bytes = new ByteArrayOutputStream();
        packet.write(new DataOutputStream(bytes));
        var read = new Packet230ModLoader();
        read.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertEquals(-5, read.modId);
        assertEquals(9, read.packetType);
        assertArrayEquals(packet.dataInt, read.dataInt);
        assertEquals(0, read.dataFloat.length);
        assertArrayEquals(packet.dataString, read.dataString);
        // a length that is not there, too large or negative is an error and not an array of that size
        for (int length : new int[] {60000, 70000, -1}) {
            var broken = java.nio.ByteBuffer.allocate(16).putInt(1).putInt(2).putInt(length).array();
            assertThrows(IOException.class, () -> new Packet230ModLoader().read(new DataInputStream(new ByteArrayInputStream(broken))));
        }
    }

    @Test void velocityPacketIsCutAt39BlocksAndPacked() {
        var packet = new EntityVelocityUpdateS2CPacket(3, 5D, -5D, .1D);
        assertEquals(31200, packet.velocityX);
        assertEquals(-31200, packet.velocityY);
        assertEquals(800, packet.velocityZ);
        var modern = packet.mcc$toModern();
        assertEquals(3, modern.id());
        assertEquals(3.9D, modern.getXa(), 1e-3);
        assertEquals(.1D, modern.getZa(), 1e-3);
    }

    @Test void theServerObjectWorksBeforeAServerRuns() {
        var server = MinecraftServer.mcc$instance();
        assertFalse(MinecraftServer.method_2163(server));
        assertEquals(0, server.playerManager.players.size());
        assertEquals(0, MinecraftServer.mcc$get$worlds(server).length);
        assertNull(server.getWorld(0));
        assertNull(server.playerManager.getPlayer("nobody"));
        assertFalse(server.playerManager.isOperator("nobody"));
        server.playerManager.broadcast("nobody hears it");
    }

    private static ISpecialArmor piece(List<String> asked, int removed, boolean ordinary) {
        return (PlayerEntity player, int initial, int current) -> {
            asked.add(initial + "/" + current);
            return new ArmorProperties(removed, ordinary);
        };
    }

    @Test void specialArmourTakesItsPartPieceByPiece() {
        var asked = new ArrayList<String>();
        assertEquals(new SpecialArmorB173.Answer(5, true), SpecialArmorB173.ask(List.of(piece(asked, 2, true), piece(asked, 3, true)), null, 10));
        assertEquals(List.of("10/10", "10/8"), asked);
        assertEquals(new SpecialArmorB173.Answer(2, false), SpecialArmorB173.ask(List.of(piece(asked, 2, false), piece(asked, 0, true)), null, 10));
        assertEquals(new SpecialArmorB173.Answer(10, false), SpecialArmorB173.ask(List.of(piece(asked, 99, false)), null, 10), "never more than the hit");
        assertEquals(new SpecialArmorB173.Answer(0, true), SpecialArmorB173.ask(List.of((player, initial, current) -> null), null, 10));
    }
}
