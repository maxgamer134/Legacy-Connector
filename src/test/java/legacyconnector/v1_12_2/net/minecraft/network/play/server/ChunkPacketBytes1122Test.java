package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's bytes of a chunk (SPacketChunkData, BlockStateContainer.func_186009_b and func_186010_a): a mod keeps them in a file and reads them back. */
class ChunkPacketBytes1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Told extends TileEntity {
        private final int value;

        Told(int value) {
            this.value = value;
        }

        @Override
        public NBTTagCompound getUpdateTag() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("value", value);
            return tag;
        }
    }

    private static final class Kept extends Chunk {
        final ExtendedBlockStorage[] sections = new ExtendedBlockStorage[16];
        final byte[] biomes = new byte[256];

        Kept() {
            super(null, -4, 9);
            biomes[17] = 21;
        }

        @Override
        public ExtendedBlockStorage[] getBlockStorageArray() {
            return sections;
        }

        @Override
        public byte[] getBiomeArray() {
            return biomes;
        }

        @Override
        public Map<BlockPos, TileEntity> getTileEntityMap() {
            return Map.of(new BlockPos(-64, 40, 144), new Told(2), new BlockPos(-64, 100, 144), new Told(6));
        }
    }

    private static List<IBlockState> states(int count) {
        List<IBlockState> out = new ArrayList<>();
        for (IBlockState state : Block.BLOCK_STATE_IDS) {
            if (out.size() < count && state != null && Block.BLOCK_STATE_IDS.getByValue(Block.BLOCK_STATE_IDS.get(state)) == state) out.add(state);
        }
        assertEquals(count, out.size());
        return out;
    }

    private static Kept chunk() {
        Kept chunk = new Kept();
        int[] kinds = {2, 40, 300}; // a list, a map, and the numbers of all states
        for (int n = 0; n < 3; n++) {
            var section = chunk.sections[n + 1] = new ExtendedBlockStorage(n + 1 << 4, true);
            List<IBlockState> states = states(kinds[n]);
            for (int i = 0; i < 2000; i++) section.set(i & 15, i >> 8, i >> 4 & 15, states.get(i % states.size()));
            section.set(15, 15, 15, Blocks.STONE.getDefaultState());
            section.setBlockLight(3, 4, 5, 11);
        }
        chunk.sections[5] = new ExtendedBlockStorage(80, true);
        return chunk;
    }

    private static SPacketChunkData sent(SPacketChunkData packet) throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        packet.writePacketData(buf);
        var read = new SPacketChunkData();
        read.readPacketData(buf);
        assertEquals(0, buf.readableBytes());
        return read;
    }

    @Test
    void aWholeChunk() throws Exception {
        Kept chunk = chunk();
        var made = new SPacketChunkData(chunk, 65535);
        var read = sent(made);
        assertEquals(-4, read.getChunkX());
        assertEquals(9, read.getChunkZ());
        assertTrue(read.isFullChunk());
        assertEquals(0b1110, read.getExtractedSize(), "the empty section is left out");
        assertEquals(2, read.getTileEntityTags().size());
        PacketBuffer data = read.getReadBuffer();
        assertEquals(made.calculateChunkSize(chunk, false, 65535), data.readableBytes());
        for (int n = 1; n <= 3; n++) {
            var section = new ExtendedBlockStorage(n << 4, false);
            section.getData().read(data);
            for (int i = 0; i < 4096; i++) assertSame(chunk.sections[n].getData().get(i), section.getData().get(i), n + " " + i);
            data.readBytes(section.getBlockLight().getData());
            assertEquals(11, section.getBlockLight(3, 4, 5));
            assertEquals(0, section.getBlockLight(4, 4, 5));
        }
        byte[] biomes = new byte[256];
        data.readBytes(biomes);
        assertArrayEquals(chunk.biomes, biomes);
        assertEquals(0, data.readableBytes());
    }

    @Test
    void someSections() throws Exception {
        var read = sent(new SPacketChunkData(chunk(), 1 << 2 | 1 << 5));
        assertEquals(1 << 2 | 1 << 5, read.getExtractedSize(), "an empty section is sent when it is asked for");
        assertEquals(1, read.getTileEntityTags().size());
        assertEquals(2, read.getTileEntityTags().get(0).getInteger("value"));
    }

    /** What is done to the chunk after the packet was made is not in it: 1.12.2 took everything out in the constructor. */
    @Test
    void theChunkAsItWas() throws Exception {
        Kept chunk = chunk();
        var made = new SPacketChunkData(chunk, 65535);
        IBlockState before = chunk.sections[1].getData().get(7);
        IBlockState other = before == Blocks.STONE.getDefaultState() ? Blocks.DIRT.getDefaultState() : Blocks.STONE.getDefaultState();
        chunk.sections[1].set(7, 0, 0, other);
        chunk.sections[2] = null;
        chunk.biomes[0]++;
        assertEquals(0b1110, made.getExtractedSize());
        PacketBuffer data = sent(made).getReadBuffer();
        var section = new ExtendedBlockStorage(16, false);
        section.getData().read(data);
        assertSame(before, section.getData().get(7));
        assertEquals((byte) (chunk.biomes[0] - 1), data.getByte(data.writerIndex() - 256));
    }

    /** Without mods 1.12.2 had 5365 states under 1674 numbers, so that an entry of a section with more than 256 kinds has 13 bits (counted in the game itself). */
    @Test
    void theBitsOfAnEntry() {
        assertEquals(32 - Integer.numberOfLeadingZeros(Block.BLOCK_STATE_IDS.size() - 1), chunk().sections[3].getData().mcc$entryBits());
        assertTrue(Block.BLOCK_STATE_IDS.size() >= 5365);
        int mods = 0;
        for (Block b : Block.REGISTRY) if (Block.getIdFromBlock(b) >= 256) mods++;
        if (mods == 0) assertEquals(13, chunk().sections[3].getData().mcc$entryBits());
    }

    /** The first bytes of a section of one kind of block: 4 bits an entry, air and the block, 256 longs. */
    @Test
    void theBytesOfASection() {
        var section = new ExtendedBlockStorage(0, false);
        IBlockState stone = Blocks.STONE.getDefaultState();
        section.set(1, 0, 0, stone);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        section.getData().write(buf);
        assertEquals(section.getData().getSerializedSize(), buf.readableBytes());
        assertEquals(4, buf.readByte());
        assertEquals(2, buf.readVarInt());
        assertEquals(0, buf.readVarInt());
        assertEquals(Block.BLOCK_STATE_IDS.get(stone), buf.readVarInt());
        assertEquals(256, buf.readVarInt());
        assertEquals(0x10L, buf.readLong());
    }
}
