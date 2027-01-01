package legacyconnector.v1_7_10.net.minecraft.network.play;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C15PacketClientSettings;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S01PacketJoinGame;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's join and settings packets: their bytes (S01PacketJoinGame.func_148840_b, C15PacketClientSettings.func_148840_b) and what is read back. */
class SilentMembersPackets1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theJoinPacket() throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        new S01PacketJoinGame(258, WorldSettings.GameType.CREATIVE, true, -1, EnumDifficulty.HARD, 20, WorldType.FLAT).writePacketData(buf);
        assertArrayEquals(new byte[] {0, 0, 1, 2, 9, -1, 3, 20, 4, 'f', 'l', 'a', 't'}, ByteBufUtil.getBytes(buf));
        var read = new S01PacketJoinGame();
        read.readPacketData(buf);
        assertEquals(258, read.func_149197_c());
        assertTrue(read.func_149195_d());
        assertSame(WorldSettings.GameType.CREATIVE, read.func_149198_e());
        assertEquals(-1, read.func_149194_f());
        assertSame(EnumDifficulty.HARD, read.func_149192_g());
        assertEquals(20, read.func_149193_h());
        assertSame(WorldType.FLAT, read.func_149196_i());
    }

    @Test
    void theSettingsPacket() throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        new C15PacketClientSettings("en_US", 12, EntityPlayer.EnumChatVisibility.SYSTEM, true, EnumDifficulty.EASY, false).writePacketData(buf);
        assertArrayEquals(new byte[] {5, 'e', 'n', '_', 'U', 'S', 12, 1, 1, 1, 0}, ByteBufUtil.getBytes(buf));
        var read = new C15PacketClientSettings();
        read.readPacketData(buf);
        assertEquals("en_US", read.getLang());
        assertEquals(12, read.getView());
        assertSame(EntityPlayer.EnumChatVisibility.SYSTEM, read.getChatVisibility());
        assertTrue(read.isColorsEnabled());
        assertSame(EnumDifficulty.EASY, read.getDifficulty());
        assertFalse(read.isShowCape());
    }
}
