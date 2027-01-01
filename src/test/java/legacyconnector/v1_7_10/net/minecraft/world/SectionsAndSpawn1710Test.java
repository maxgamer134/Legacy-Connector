package legacyconnector.v1_7_10.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** A chunk section's arrays and a dimension's spawn answers, as 1.7.10's ExtendedBlockStorage and WorldProvider. */
class SectionsAndSpawn1710Test {
    @BeforeAll static void boot() {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    /** The high bits of the ids were an array of their own: setting it left the low bits of every block. */
    @Test void clearingTheHighIdBitsKeepsTheBlocks() {
        var section = new ExtendedBlockStorage(0, true);
        section.func_150818_a(1, 2, 3, Blocks.stone);
        section.setBlockMSBArray(null);
        assertSame(Blocks.stone, section.getBlockByExtId(1, 2, 3));
    }

    /** The metadata array was the section's own: writing it changed the blocks. */
    @Test void writingTheMetadataArrayChangesTheSection() {
        var section = new ExtendedBlockStorage(0, true);
        section.func_150818_a(1, 2, 3, Blocks.stone);
        section.getMetadataArray().set(1, 2, 3, 5);
        assertEquals(5, section.getExtBlockMetadata(1, 2, 3));
    }

    /** So was the array of the high bits: 1.7.10's createBlockMSBArray gave the section the one it returned. */
    @Test void writingTheHighIdBitsChangesTheSection() {
        var section = new ExtendedBlockStorage(0, true);
        section.func_150818_a(1, 2, 3, Blocks.stone);
        var high = section.createBlockMSBArray();
        high.set(1, 2, 3, 15);
        var then = Block.getBlockById(15 << 8 | Block.getIdFromBlock(Blocks.stone));
        assertSame(then == null ? Blocks.air : then, section.getBlockByExtId(1, 2, 3));
        high.set(1, 2, 3, 0);
        assertSame(Blocks.stone, section.getBlockByExtId(1, 2, 3), "the low bits were kept meanwhile");
    }

    /** What another hand put into the section between two calls counts. */
    @Test void theLowBitsAreThoseOfTheBlockThatStandsThere() {
        var section = new ExtendedBlockStorage(0, true);
        section.func_150818_a(1, 2, 3, Blocks.stone);
        section.setBlockMSBArray(null);
        section.func_150818_a(1, 2, 3, Blocks.dirt);
        section.setBlockMSBArray(new NibbleArray(4096, 4));
        assertSame(Blocks.dirt, section.getBlockByExtId(1, 2, 3));
    }

    @Test void theWholeArraysCanBeSet() {
        var section = new ExtendedBlockStorage(0, true);
        byte[] ids = new byte[4096];
        ids[2 << 8 | 3 << 4 | 1] = (byte) Block.getIdFromBlock(Blocks.stone);
        section.setBlockLSBArray(ids);
        assertSame(Blocks.stone, section.getBlockByExtId(1, 2, 3));
        var metadata = new NibbleArray(4096, 4);
        metadata.set(1, 2, 3, 7);
        section.setBlockMetadataArray(metadata);
        assertEquals(7, section.getExtBlockMetadata(1, 2, 3));
        assertEquals(0, section.createBlockMSBArray().get(1, 2, 3));
    }

    private static final class Spawn extends World {
        WorldInfo info;

        Spawn() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override public ChunkCoordinates getSpawnPoint() {
            return new ChunkCoordinates(100, 64, 100);
        }

        @Override public WorldInfo getWorldInfo() {
            return info;
        }

        @Override public int getTopSolidOrLiquidBlock(int x, int z) {
            return 70;
        }

        @Override public Block getTopBlock(int x, int z) {
            return x == 1 ? Blocks.grass : Blocks.dirt;
        }
    }

    private static WorldProvider in(int gameType) throws ReflectiveOperationException {
        var world = Allocated.of(Spawn.class);
        var saved = new NBTTagCompound();
        saved.setInteger("GameType", gameType);
        world.info = new WorldInfo(saved);
        world.rand = new Random(3);
        var provider = new WorldProvider();
        provider.worldObj = world;
        return provider;
    }

    /** An adventure world's players all start at the spawn point itself. */
    @Test void adventurePlayersAreNotSpread() throws Exception {
        var point = in(2).getRandomizedSpawnPoint();
        assertEquals(100, point.posX);
        assertEquals(64, point.posY);
        assertEquals(100, point.posZ);
    }

    /** Others are spread over twenty blocks by the world's own random numbers, and put on the ground. */
    @Test void survivalPlayersAreSpreadByTheWorldsRandomNumbers() throws Exception {
        var point = in(0).getRandomizedSpawnPoint();
        var random = new Random(3);
        assertEquals(100 + random.nextInt(20) - 10, point.posX);
        assertEquals(100 + random.nextInt(20) - 10, point.posZ);
        assertEquals(70, point.posY);
    }

    /** Only the game's own Nether and End have these lines, told by their class and not by a dimension number. */
    @Test void onlyTheNetherAndTheEndNameThemselves() {
        assertEquals("Leaving the End", new WorldProviderEnd().getDepartMessage());
        assertEquals("Leaving the Nether", new WorldProviderHell().getDepartMessage());
        for (int dimension : new int[] {1, -1}) {
            var own = new WorldProvider();
            own.dimensionId = dimension;
            assertNull(own.getDepartMessage());
            assertNull(own.getWelcomeMessage());
        }
    }

    @Test void aSpawnPlaceNeedsGrassOnTop() throws Exception {
        var provider = in(0);
        assertTrue(provider.canCoordinateBeSpawn(1, 0));
        assertFalse(provider.canCoordinateBeSpawn(2, 0));
    }
}
