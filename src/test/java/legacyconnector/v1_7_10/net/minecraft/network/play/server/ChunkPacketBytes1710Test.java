package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's bytes of one chunk (S21PacketChunkData) and of several (S26PacketMapChunkBulk), func_148840_b and func_148837_a. */
class ChunkPacketBytes1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Kept extends Chunk {
        final ExtendedBlockStorage[] sections = new ExtendedBlockStorage[16];
        final byte[] biomes = new byte[256];

        Kept(int x, int section, int planks) {
            super(null, x, 3);
            sections[section] = new ExtendedBlockStorage(section << 4, true);
            sections[section].func_150818_a(1, 2, 3, Blocks.planks);
            sections[section].setExtBlockMetadata(1, 2, 3, planks);
            Arrays.fill(biomes, (byte) x);
        }

        @Override
        public ExtendedBlockStorage[] getBlockStorageArray() {
            return sections;
        }

        @Override
        public byte[] getBiomeArray() {
            return biomes;
        }
    }

    private static PacketBuffer written(Packet packet) throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        packet.writePacketData(buf);
        return buf;
    }

    private static final int PLACE = 2 << 8 | 3 << 4 | 1;

    @Test
    void oneChunk() throws Exception {
        Kept chunk = new Kept(-5, 4, 3);
        PacketBuffer buf = written(new S21PacketChunkData(chunk, true, 65535));
        assertEquals(-5, buf.getInt(0));
        assertEquals(3, buf.getInt(4));
        assertTrue(buf.getBoolean(8));
        assertEquals(1 << 4, buf.getShort(9));
        assertEquals(0, buf.getShort(11));
        assertEquals(buf.readableBytes() - 17, buf.getInt(13));
        var read = new S21PacketChunkData();
        read.readPacketData(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(-5, read.func_149273_e());
        assertEquals(3, read.func_149271_f());
        assertEquals(1 << 4, read.func_149276_g());
        assertTrue(read.func_149274_i());
        byte[] data = read.func_149272_d();
        assertEquals(12288 + 256, data.length);
        assertEquals(5, data[PLACE], "planks");
        assertEquals(3, data[4096 + (PLACE >> 1)] >> 4 & 15, "their kind");
        byte[] taken = S21PacketChunkData.func_149269_a(chunk, true, 65535).field_150282_a;
        assertArrayEquals(taken, Arrays.copyOf(data, taken.length));
    }

    /** What is done to the chunk after the packet was made is not in it: 1.7.10 took everything out in the constructor. */
    @Test
    void theChunkAsItWas() throws Exception {
        Kept chunk = new Kept(-5, 4, 3);
        var one = new S21PacketChunkData(chunk, true, 65535);
        var several = new S26PacketMapChunkBulk(List.of(chunk));
        chunk.sections[4].func_150818_a(1, 2, 3, Blocks.stone);
        chunk.sections[6] = new ExtendedBlockStorage(6 << 4, true);
        chunk.sections[6].func_150818_a(1, 2, 3, Blocks.stone);
        assertEquals(1 << 4, one.func_149276_g());
        assertEquals(5, one.func_149272_d()[PLACE]);
        assertEquals(1 << 4, several.func_149252_e()[0]);
        assertEquals(5, several.func_149256_c(0)[PLACE]);
    }

    /** No section asked for and not the whole chunk: no bytes, as 1.7.10's array of no length. */
    @Test
    void nothingIsSentAsNothing() throws Exception {
        PacketBuffer buf = written(new S21PacketChunkData(new Kept(-5, 4, 3), false, 0));
        assertEquals(0, buf.getInt(13));
        assertEquals(17, buf.readableBytes());
        var read = new S21PacketChunkData();
        read.readPacketData(buf);
        assertEquals(0, read.func_149272_d().length);
    }

    @Test
    void severalChunks() throws Exception {
        List<Chunk> chunks = List.of(new Kept(7, 4, 3), new Kept(8, 0, 1));
        PacketBuffer buf = written(new S26PacketMapChunkBulk(chunks));
        assertEquals(2, buf.getShort(0));
        var read = new S26PacketMapChunkBulk();
        read.readPacketData(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(2, read.func_149254_d());
        for (int i = 0; i < 2; i++) {
            assertEquals(7 + i, read.func_149255_a(i));
            assertEquals(3, read.func_149253_b(i));
            assertEquals(i == 0 ? 1 << 4 : 1, read.func_149252_e()[i]);
            assertEquals(0, read.func_149257_f()[i]);
            assertArrayEquals(S21PacketChunkData.func_149269_a(chunks.get(i), true, 65535).field_150282_a, read.func_149256_c(i));
            assertEquals(5, read.func_149256_c(i)[PLACE]);
        }
        PacketBuffer again = written(read);
        var twice = new S26PacketMapChunkBulk();
        twice.readPacketData(again);
        assertArrayEquals(read.func_149256_c(1), twice.func_149256_c(1));
    }
}
