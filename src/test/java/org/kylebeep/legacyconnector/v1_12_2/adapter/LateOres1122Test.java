package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.ReadChunk;
import org.kylebeep.legacyconnector.core.LateWrites;
import org.kylebeep.legacyconnector.core.LegacyTickTurns;
import testmod1122.LateOres1122;

/** A world is older than a mod that brings its ores into old land: it is told of a chunk when its data are read, and sets to work before the chunk is in the world. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LateOres1122Test {
    private static final int CX = ReadChunk.X, CZ = ReadChunk.Z, X = CX * 16 + 3, Z = CZ * 16 + 5;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    /** The provider asks where the world is saved. */
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path saves;
    private net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access;

    @org.junit.jupiter.api.AfterEach
    void close() throws Exception {
        access.close();
    }

    private final LateOres1122 mod = new LateOres1122();
    /** What the mod keeps with the chunk on the disk. */
    private final NBTTagCompound saved = new NBTTagCompound();
    private BlocksLevel level;
    private ReadChunk chunks;
    private World world;

    @BeforeEach
    void aWorld() throws Exception {
        level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(saves).createAccess("a");
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "storageSource", access);
        chunks = ReadChunk.of(level);
        world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }

    private void theModIsTold() {
        mod.read(world, CX, CZ, saved);
    }

    private void tick(Runnable what) {
        LegacyTickTurns.run(LateOres1122.class, what);
    }

    @Test
    void landOlderThanTheModGetsItsOres() throws Exception {
        var chunk = chunks.isRead();
        theModIsTold();
        tick(mod::tick);
        assertTrue(chunks.count(Blocks.COAL_ORE) > 0, "the note says done, and there is no ore");
        assertFalse(chunks.wouldBeSaved(), "a chunk that is only read is not saved");
        chunks.isNeeded();
        assertTrue(chunks.wouldBeSaved(), "the ores have to reach the disk with the note");
        assertTrue(chunk.isLightCorrect(), "ore in stone changes no light");
    }

    /** {@code markDirty} and {@code setModified} of a chunk that is only read yet, with no block set: the note has to reach the disk. */
    @Test
    void aChunkThatIsOnlyMarkedIsSaved() throws Exception {
        for (boolean dirty : new boolean[] {true, false}) {
            var chunk = chunks.isRead();
            assertFalse(LateWrites.unsaved(chunk));
            tick(() -> {
                var view = world.getChunkProvider().provideChunk(CX, CZ);
                if (dirty) view.markDirty();
                else view.setModified(true);
            });
            assertTrue(LateWrites.unsaved(chunk), "markDirty " + dirty);
        }
    }

    @Test
    void theyAreMadeOnce() throws Exception {
        chunks.isRead();
        theModIsTold();
        tick(mod::tick);
        int ores = chunks.count(Blocks.COAL_ORE);
        assertTrue(ores > 0);
        tick(mod::tick);
        chunks.isNeeded();
        tick(mod::tick);
        assertEquals(ores, chunks.count(Blocks.COAL_ORE));
        mod.save(saved);
        chunks.isRead(); // (this one stands for any land that has the note)
        theModIsTold();
        tick(mod::tick);
        assertEquals(0, chunks.count(Blocks.COAL_ORE));
    }

    @Test
    void aChunkThatIsLetGoFirstIsNotDone() throws Exception {
        chunks.isRead();
        theModIsTold();
        chunks.isGone();
        tick(mod::tick); // too late
        chunks.isRead();
        assertEquals(0, chunks.count(Blocks.COAL_ORE));
        theModIsTold(); // it was never saved, so its data have no note
        tick(mod::tick);
        assertTrue(chunks.count(Blocks.COAL_ORE) > 0);
    }

    @Test
    void oneSavedHalfFinishedStaysAsItIs() throws Exception {
        chunks.isReadHalfFinished();
        theModIsTold();
        tick(mod::tick);
        assertEquals(0, chunks.count(Blocks.COAL_ORE));
    }

    @Test
    void onlyATickCallbackSeesItAndWhoAsksIsToldNo() throws Exception {
        chunks.isRead();
        assertTrue(world.isAirBlock(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z)), "outside a tick callback");
        tick(() -> {
            assertFalse(world.isAirBlock(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z)));
            assertTrue(world.isSideSolid(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z), legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, false));
            assertTrue(world.isBlockNormalCube(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z), false));
            assertEquals(41, world.getHeight(X, Z));
            assertFalse(((ChunkProviderServer) world.getChunkProvider()).chunkExists(CX, CZ));
            assertFalse(world.isBlockLoaded(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z)));
            assertNull(world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z)));
        });
        assertTrue(world.isAirBlock(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z)), "after it");
    }

    @Test
    void aBlockOnTopRaisesTheHeightAndALampAsksForLight() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 41, Z), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2));
            assertFalse(world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 41, Z), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2), "it is there already");
            assertEquals(42, world.getHeight(X, Z));
        });
        tick(() -> assertTrue(world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z), legacyconnector.v1_12_2.net.minecraft.init.Blocks.GLOWSTONE.getDefaultState(), 2)));
        assertEquals(java.util.List.of(), chunks.lightAskedFor(), "another thread lights the chunk now");
        assertFalse(chunk.isLightCorrect(), "let go of now and saved, it has to be lit anew");
        chunks.isNeeded();
        assertEquals(java.util.List.of(new BlockPos(X, 41, Z), new BlockPos(X, 30, Z)), chunks.lightAskedFor());
        assertTrue(chunk.isLightCorrect());
    }

    @Test
    void theChunkObjectIsTheChunkThatWasRead() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> world.getChunkProvider().provideChunk(CX, CZ).setModified(true));
        chunks.isNeeded();
        assertTrue(chunks.wouldBeSaved());
        assertTrue(chunk.isUnsaved());
    }

    /** 1.12.2 had it in its table by then, and asks a mod's own chunk loader only for a chunk that is not there. */
    @Test
    void aModsOwnLoaderIsNotAskedForIt() throws Exception {
        var chunk = chunks.isRead();
        var storage = new testmod1122.Machine1122.Storage();
        var provider = new ChunkProviderServer((legacyconnector.v1_12_2.net.minecraft.world.WorldServer) world, storage, null);
        tick(() -> {
            provider.provideChunk(CX, CZ).setModified(true);
            assertTrue(provider.loadChunk(CX, CZ) != null);
        });
        assertEquals(java.util.List.of(), storage.asked);
        chunks.isNeeded();
        assertTrue(chunk.isUnsaved());
        chunks.isGone();
        tick(() -> org.junit.jupiter.api.Assertions.assertNull(provider.loadChunk(CX, CZ)));
        assertEquals(java.util.List.of("load " + CX + " " + CZ), storage.asked, "one that is not there");
    }

    /** What the tests below rest on: a question to the level about a chunk that is not ready fails, and does not answer. */
    @Test
    void theLevelItselfWouldWait() throws Exception {
        chunks.isRead();
        var at = new BlockPos(X, 30, Z);
        org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, () -> level.getBlockState(at));
        org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, () -> level.getBlockEntity(at));
        org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, () -> level.removeBlockEntity(at));
    }

    @Test
    void aFurnaceItLightsDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE.getDefaultState(), 2));
            var burning = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            burning.setInteger("BurnTime", 100);
            world.getTileEntity(at).readFromNBT(burning);
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.getBlockState(new BlockPos(X, 30, Z)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT));
    }

    @Test
    void theMetadataOfABlockEntityDoesNotWait() throws Exception {
        chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE.getDefaultState(), 2));
            world.getTileEntity(at).getBlockMetadata();
        });
    }

    @Test
    void aHeadItTurnsIntoAnotherDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.SKULL.getStateFromMeta(1), 2));
            ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull) world.getTileEntity(at)).setType(1);
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.getBlockState(new BlockPos(X, 30, Z)).is(Blocks.WITHER_SKELETON_SKULL));
    }

    @Test
    void theOtherHalfOfAChestIsLookedForWithoutWaiting() throws Exception {
        chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST.getDefaultState(), 2));
            ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(at)).checkForAdjacentChests();
        });
    }

    @Test
    void aBlockEntityItTakesAwayDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE.getDefaultState(), 2));
            var first = chunk.getBlockEntities().get(new BlockPos(X, 30, Z));
            assertTrue(first != null);
            world.removeTileEntity(at);
            assertTrue(first.isRemoved() && chunk.getBlockEntities().isEmpty());
            assertTrue(world.getTileEntity(at) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace, "the old game made a new one for whoever asked");
        });
    }

    @Test
    void aBlockEntityItSetsDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE.getDefaultState(), 2));
            world.setTileEntity(at, new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace());
            assertEquals(1, chunk.getBlockEntities().size());
        });
    }

    @Test
    void aBlockEntityItSetsOnStoneDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> world.setTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 20, Z), new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace()));
        assertTrue(chunk.getBlockEntities().isEmpty());
    }

    @Test
    void aPotItPlantsDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWER_POT.getDefaultState(), 2));
            ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(at)).setItemStack(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.RED_FLOWER));
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.getBlockState(new BlockPos(X, 30, Z)).is(Blocks.POTTED_POPPY));
    }

    @Test
    void aBlockThatIsToldOfAChangeBesideItIsFoundWithoutWaiting() throws Exception {
        chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> world.observedNeighborChanged(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, at.up()));
    }

    @Test
    void aChestItFillsDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST.getDefaultState(), 2));
            ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(at)).setInventorySlotContents(0, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE));
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertFalse(((net.minecraft.world.level.block.entity.ChestBlockEntity) chunk.getBlockEntities().get(new BlockPos(X, 30, Z))).getItem(0).isEmpty());
        assertTrue(chunk.isUnsaved());
    }

    @Test
    void aBlockWithABlockEntityHasItAtOnce() throws Exception {
        var chunk = chunks.isRead();
        var at = new BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z), legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST.getDefaultState(), 2));
            var tile = world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z));
            assertTrue(tile instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest, "the generator fills it");
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertNull(world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z)), "outside a tick callback");
        var made = chunk.getBlockEntities().get(at);
        assertTrue(made instanceof net.minecraft.world.level.block.entity.ChestBlockEntity && made.getLevel() == level);
        chunks.isNeeded();
        assertTrue(chunks.wouldBeSaved());
        assertEquals(made, chunk.getBlockEntities().get(at));
    }

    @Test
    void anotherBlockInItsPlaceTakesItAway() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z), legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST.getDefaultState(), 2));
            assertTrue(world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2));
            assertNull(world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 30, Z)));
        });
        assertTrue(chunk.getBlockEntities().isEmpty());
    }

    @Test
    void aBlockOfTheDiskThatHasOneTakesTheUsualWay() throws Exception {
        var chunk = chunks.isRead();
        var at = new BlockPos(X, 30, Z);
        chunk.getSection(chunk.getSectionIndex(30)).setBlockState(X & 15, 30 & 15, Z & 15, Blocks.CHEST.defaultBlockState());
        tick(() -> {
            assertNull(LateWrites.chunk(level, at, Blocks.COAL_ORE.defaultBlockState()));
            assertTrue(LateWrites.chunk(level, at.above(), Blocks.COAL_ORE.defaultBlockState()) != null);
        });
        assertNull(LateWrites.chunk(level, at.above(), Blocks.COAL_ORE.defaultBlockState()));
    }
}
