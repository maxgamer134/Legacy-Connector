package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The bytes of packets a mod puts into a message of its own (each class's 1.7.10 func_148840_b), and what func_148837_a reads back. */
class ServerPacketBytes1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static PacketBuffer written(Packet packet) throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        packet.writePacketData(buf);
        return buf;
    }

    @Test
    void aTileEntitysData() throws Exception {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("energy", 4711);
        PacketBuffer buf = written(new S35PacketUpdateTileEntity(-3, 70, 258, 1, tag));
        assertArrayEquals(new byte[] {-1, -1, -1, -3, 0, 70, 0, 0, 1, 2, 1}, ByteBufUtil.getBytes(buf, 0, 11));
        var read = new S35PacketUpdateTileEntity();
        read.readPacketData(buf);
        assertEquals(-3, read.getX());
        assertEquals(70, read.getY());
        assertEquals(258, read.getZ());
        assertEquals(1, read.getTileEntityType());
        assertEquals(4711, read.getNbtCompound().getInteger("energy"));
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void theRespawnPacket() throws Exception {
        PacketBuffer buf = written(new S07PacketRespawn(-7, EnumDifficulty.HARD, WorldType.FLAT, WorldSettings.GameType.CREATIVE));
        assertArrayEquals(new byte[] {-1, -1, -1, -7, 3, 1, 4, 'f', 'l', 'a', 't'}, ByteBufUtil.getBytes(buf));
        var read = new S07PacketRespawn();
        read.readPacketData(buf);
        assertEquals(-7, read.func_149082_c());
        assertSame(EnumDifficulty.HARD, read.func_149081_d());
        assertSame(WorldSettings.GameType.CREATIVE, read.func_149083_e());
        assertSame(WorldType.FLAT, read.func_149080_f());
    }

    @Test
    void theEffectPacket() throws Exception {
        PacketBuffer buf = written(new S1DPacketEntityEffect(5, new PotionEffect(10, 40000, 2)));
        assertArrayEquals(new byte[] {0, 0, 0, 5, 10, 2, 127, -1}, ByteBufUtil.getBytes(buf));
        var read = new S1DPacketEntityEffect();
        read.readPacketData(buf);
        assertEquals(5, read.func_149426_d());
        assertEquals(10, read.func_149427_e());
        assertEquals(2, read.func_149428_f());
        assertEquals(32767, read.func_149425_g());
        assertTrue(read.func_149429_c());
        assertFalse(new S1DPacketEntityEffect(5, new PotionEffect(10, 200, 0)).func_149429_c());
    }

    @Test
    void theExperiencePacket() throws Exception {
        PacketBuffer buf = written(new S1FPacketSetExperience(0.5F, 300, 7));
        assertArrayEquals(new byte[] {63, 0, 0, 0, 0, 7, 1, 44}, ByteBufUtil.getBytes(buf));
        var read = new S1FPacketSetExperience();
        read.readPacketData(buf);
        assertEquals(0.5F, read.func_149397_c());
        assertEquals(300, read.func_149396_d());
        assertEquals(7, read.func_149395_e());
    }

    @Test
    void theGameStatePacket() throws Exception {
        PacketBuffer buf = written(new S2BPacketChangeGameState(7, 1F));
        assertArrayEquals(new byte[] {7, 63, -128, 0, 0}, ByteBufUtil.getBytes(buf));
        var read = new S2BPacketChangeGameState();
        read.readPacketData(buf);
        assertEquals(7, read.func_149138_c());
        assertEquals(1F, read.func_149137_d());
    }
}
