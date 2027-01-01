package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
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
import testmod1710.LateOres1710;

/** A world is older than a mod that brings its ores into old land: it is told of a chunk when its data are read, and sets to work before the chunk is in the world. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LateOres1710Test {
    private static final int CX = ReadChunk.X, CZ = ReadChunk.Z, X = CX * 16 + 3, Z = CZ * 16 + 5;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private final LateOres1710 mod = new LateOres1710();
    /** What the mod keeps with the chunk on the disk. */
    private final NBTTagCompound saved = new NBTTagCompound();
    private BlocksLevel level;
    private ReadChunk chunks;
    private World world;

    @BeforeEach
    void aWorld() throws Exception {
        level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        chunks = ReadChunk.of(level);
        world = World.mcc$wrap(level);
    }

    private void theModIsTold() {
        mod.read(world, CX, CZ, saved);
    }

    private void tick(Runnable what) {
        LegacyTickTurns.run(LateOres1710.class, what);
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
        assertTrue(world.isAirBlock(X, 30, Z), "outside a tick callback");
        tick(() -> {
            assertFalse(world.isAirBlock(X, 30, Z));
            assertEquals(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, world.getBlock(X, 30, Z));
            assertTrue(world.isSideSolid(X, 30, Z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP, false));
            assertTrue(world.isBlockNormalCubeDefault(X, 30, Z, false));
            assertEquals(41, world.getHeightValue(X, Z));
            assertFalse(world.getChunkProvider().chunkExists(CX, CZ));
            assertFalse(world.blockExists(X, 30, Z));
            assertNull(world.getTileEntity(X, 30, Z));
        });
        assertTrue(world.isAirBlock(X, 30, Z), "after it");
    }

    @Test
    void aBlockOnTopRaisesTheHeightAndALampAsksForLight() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlock(X, 41, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2));
            assertFalse(world.setBlock(X, 41, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2), "it is there already");
            assertEquals(42, world.getHeightValue(X, Z));
        });
        chunk.setUnsaved(false);
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.glowstone, 0, 2));
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertEquals(java.util.List.of(), chunks.lightAskedFor(), "another thread lights the chunk now");
        assertFalse(chunk.isLightCorrect(), "let go of now and saved, it has to be lit anew");
        chunks.isNeeded();
        assertEquals(java.util.List.of(new BlockPos(X, 41, Z), new BlockPos(X, 30, Z)), chunks.lightAskedFor());
        assertTrue(chunk.isLightCorrect());
        chunks.lightAskedFor().clear();
        LateWrites.entered(level, chunk);
        assertEquals(java.util.List.of(), chunks.lightAskedFor(), "once");
    }

    @Test
    void theTableOfTheSkyIsLeftToTheThreadThatLightsTheChunk() throws Exception {
        var chunk = chunks.isRead();
        chunk.initializeLightSources();
        assertEquals(41, chunk.getSkyLightSources().getLowestSourceY(X & 15, Z & 15));
        tick(() -> assertTrue(world.setBlock(X, 50, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2)));
        assertEquals(41, chunk.getSkyLightSources().getLowestSourceY(X & 15, Z & 15));
        chunks.isNeeded();
        assertEquals(51, chunk.getSkyLightSources().getLowestSourceY(X & 15, Z & 15));
    }

    /** C2ME saves on a thread of its own, and only what is marked: the game crashes when two threads claim a section. */
    @Test
    void aThreadThatSavesTheSectionIsNotInTheWay() throws Exception {
        var chunk = chunks.isRead();
        var blocks = chunk.getSection(chunk.getSectionIndex(30)).getStates();
        var held = new java.util.concurrent.CountDownLatch(1);
        var written = new java.util.concurrent.CountDownLatch(1);
        var wrong = new java.util.concurrent.atomic.AtomicReference<Object>();
        // a write that claims the section waits for this thread without an end: it lets go by itself then, and that is the fault
        var saves = new Thread(() -> {
            blocks.acquire();
            held.countDown();
            try {
                if (!written.await(10, java.util.concurrent.TimeUnit.SECONDS)) wrong.set("the write waited for the thread that saves");
            } catch (InterruptedException e) {
                wrong.set(e);
            } finally {
                blocks.release();
            }
        });
        saves.setUncaughtExceptionHandler((t, e) -> wrong.compareAndSet(null, e));
        saves.setDaemon(true);
        saves.start();
        assertTrue(held.await(10, java.util.concurrent.TimeUnit.SECONDS));
        try {
            tick(() -> {
                assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore, 0, 2));
                assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
            });
        } finally {
            written.countDown();
            saves.join(20_000);
        }
        assertFalse(saves.isAlive());
        assertNull(wrong.get());
        assertTrue(chunk.isUnsaved());
        assertEquals(1, chunks.count(Blocks.COAL_ORE));
    }

    /** Land that is made beside the chunk reads it, and its light step fills the table of the sky, while the mod works. */
    @Test
    void otherThreadsReadMeanwhile() throws Exception {
        var chunk = chunks.isRead();
        var stop = new java.util.concurrent.atomic.AtomicBoolean();
        var wrong = new java.util.concurrent.atomic.AtomicReference<Object>();
        var reader = new Thread(() -> {
            var known = java.util.Set.of(Blocks.STONE, Blocks.COAL_ORE, Blocks.GLOWSTONE, Blocks.AIR);
            while (!stop.get()) {
                for (BlockPos p : BlockPos.betweenClosed(CX * 16, 28, CZ * 16, CX * 16 + 15, 47, CZ * 16 + 15)) {
                    var block = chunk.getBlockState(p).getBlock();
                    if (!known.contains(block)) wrong.set(block);
                }
                chunk.initializeLightSources();
            }
        });
        reader.setUncaughtExceptionHandler((t, e) -> wrong.set(e));
        reader.setDaemon(true);
        reader.start();
        try {
            tick(() -> {
                for (int round = 0; round < 20; round++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                    world.setBlock(CX * 16 + x, 30, CZ * 16 + z, round % 2 == 0 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore
                            : legacyconnector.v1_7_10.net.minecraft.init.Blocks.glowstone, 0, 2);
                    world.setBlock(CX * 16 + x, 45, CZ * 16 + z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2);
                }
            });
        } finally {
            stop.set(true);
            reader.join(20_000);
        }
        assertFalse(reader.isAlive());
        assertNull(wrong.get());
        chunks.isNeeded();
        assertEquals(256, chunks.count(Blocks.GLOWSTONE));
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) assertEquals(46, chunk.getSkyLightSources().getLowestSourceY(x, z));
    }

    @Test
    void aCallbackThatThrowsIsOverToo() throws Exception {
        var chunk = chunks.isRead();
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> tick(() -> {
            world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore, 0, 2);
            throw new IllegalStateException("of the mod");
        }));
        assertTrue(chunk.isUnsaved());
        assertFalse(LegacyTickTurns.running());
        assertTrue(world.isAirBlock(X, 30, Z), "it is over");
    }

    @Test
    void aSearchThroughManyChunksReadsNothingFromTheDisk() throws Exception {
        chunks.isRead();
        tick(() -> {
            // (the chunk store of this test fails when it is made to load)
            for (int x = -40; x < 40; x++) for (int z = -40; z < 40; z++) if (x != CX || z != CZ) assertTrue(world.isAirBlock(x * 16, 30, z * 16));
        });
    }

    @Test
    void theChunkObjectIsTheChunkThatWasRead() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> world.getChunkProvider().provideChunk(CX, CZ).setChunkModified());
        chunks.isNeeded();
        assertTrue(chunks.wouldBeSaved());
        assertTrue(chunk.isUnsaved());
    }

    /** 1.7.10 had it in its table by then, and asks a mod's own chunk loader only for a chunk that is not there. */
    @Test
    void aModsOwnLoaderIsNotAskedForIt() throws Exception {
        var chunk = chunks.isRead();
        var storage = new testmod1710.Machine1710.Storage();
        var provider = new legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer((legacyconnector.v1_7_10.net.minecraft.world.WorldServer) world, storage, null);
        tick(() -> provider.provideChunk(CX, CZ).setChunkModified());
        assertEquals(java.util.List.of(), storage.asked);
        chunks.isNeeded();
        assertTrue(chunk.isUnsaved());
        chunks.isGone();
        tick(() -> provider.provideChunk(CX, CZ));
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
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace, 0, 2));
            var furnace = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace) world.getTileEntity(X, 30, Z);
            furnace.furnaceBurnTime = 100;
            furnace.mcc$flush();
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.getBlockState(new BlockPos(X, 30, Z)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT));
    }

    @Test
    void aHeadItTurnsIntoAnotherDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.skull, 1, 2));
            ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull) world.getTileEntity(X, 30, Z)).func_152107_a(1);
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.getBlockState(new BlockPos(X, 30, Z)).is(Blocks.WITHER_SKELETON_SKULL));
    }

    @Test
    void aBlockEntityItTakesAwayDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace, 0, 2));
            var first = chunk.getBlockEntities().get(new BlockPos(X, 30, Z));
            assertTrue(first != null);
            world.removeTileEntity(X, 30, Z);
            assertTrue(first.isRemoved() && chunk.getBlockEntities().isEmpty());
            assertTrue(world.getTileEntity(X, 30, Z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace, "the old game made a new one for whoever asked");
        });
    }

    @Test
    void aBlockEntityItSetsDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace, 0, 2));
            world.setTileEntity(X, 30, Z, new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace());
            assertEquals(1, chunk.getBlockEntities().size());
        });
    }

    @Test
    void aBlockEntityItSetsOnStoneDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> world.setTileEntity(X, 20, Z, new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace()));
        assertTrue(chunk.getBlockEntities().isEmpty());
    }

    @Test
    void aPotItPlantsDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.flower_pot, 0, 2));
            ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(X, 30, Z)).func_145964_a(legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_flower), 0);
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.getBlockState(new BlockPos(X, 30, Z)).is(Blocks.POTTED_POPPY));
    }

    @Test
    void theFrontOfAFurnaceBesideItIsFoundWithoutWaiting() throws Exception {
        chunks.isRead();
        tick(() -> {
            assertTrue(org.kylebeep.legacyconnector.core.LegacyFrontFacing.solidAt(level, new BlockPos(X, 30, Z)), "a furnace beside it turns away");
        });
    }

    @Test
    void theRedstonePowerIsAskedWithoutWaiting() throws Exception {
        chunks.isRead();
        tick(() -> assertEquals(0, world.getIndirectPowerLevelTo(X, 30, Z, 1)));
    }

    @Test
    void theRedstonePowerOnABlockIsAskedWithoutWaiting() throws Exception {
        chunks.isRead();
        tick(() -> assertEquals(0, world.getBlockPowerInput(X, 30, Z)));
    }

    @Test
    void aChestItFillsDoesNotWait() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.chest, 0, 2));
            ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(X, 30, Z)).setInventorySlotContents(0, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone));
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertFalse(((net.minecraft.world.level.block.entity.ChestBlockEntity) chunk.getBlockEntities().get(new BlockPos(X, 30, Z))).getItem(0).isEmpty());
        assertTrue(chunk.isUnsaved());
    }

    /** Filled again by a later tick, when the chunk has been saved in between. */
    @Test
    void aChangeOfABlockEntityMarksItsChunkWhenTheCallbackIsOver() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            level.blockEntityChanged(new BlockPos(X, 30, Z));
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.isUnsaved());
    }

    /** The blocks whose update waits for the chunk. */
    private java.util.Set<BlockPos> toldLater() throws Exception {
        var f = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.class.getDeclaredField("PENDING");
        f.setAccessible(true);
        var byChunk = (java.util.Map<?, ?>) ((java.util.Map<?, ?>) f.get(null)).get(level);
        var out = new java.util.HashSet<BlockPos>();
        if (byChunk == null) return out;
        for (var w : byChunk.values()) {
            var told = w.getClass().getDeclaredField("told");
            told.setAccessible(true);
            if (told.get(w) == null) continue;
            for (var t : ((java.util.Map<?, ?>) told.get(w)).keySet()) {
                var pos = t.getClass().getDeclaredField("pos");
                pos.setAccessible(true);
                out.add(BlockPos.of((long) pos.get(t)));
            }
        }
        return out;
    }

    /** The old games told a comparator at once; here it is told when the chunk is there. One beside the chest, one behind a stone, and one that has nothing to do with it. */
    @Test
    void theComparatorsAroundItAreToldLater() throws Exception {
        var chunk = chunks.isRead();
        var chest = new BlockPos(CX * 16 + 8, 30, CZ * 16 + 8);
        var comparator = Blocks.COMPARATOR.defaultBlockState();
        for (var at : java.util.List.of(chest.east(), chest.west(2), chest.south(3))) chunk.getSection(chunk.getSectionIndex(30)).setBlockState(at.getX() & 15, 30 & 15, at.getZ() & 15, comparator, false);
        tick(() -> level.updateNeighbourForOutputSignal(chest, Blocks.CHEST));
        assertEquals(java.util.Set.of(chest.east(), chest.west(2)), toldLater());
    }

    /** The mark of the inner callback is that of the outer one: only then the mod is done. */
    @Test
    void aCallbackInsideAnotherEndsWithIt() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            tick(() -> world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.chest, 0, 2));
            assertTrue(LegacyTickTurns.running());
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        assertTrue(chunk.isUnsaved());
    }

    /** It enters the world and the game lets go of it again, all inside the callback: whoever saves it then has to find it marked. */
    @Test
    void aChunkThatEntersAndLeavesInsideTheCallbackIsSavedWithTheBlockEntity() throws Exception {
        var chunk = chunks.isRead();
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.chest, 0, 2));
            ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(X, 30, Z)).setInventorySlotContents(0, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone));
            chunks.isNeeded();
            assertTrue(chunks.wouldBeSaved(), "it is let go of before the callback is over");
            chunks.isGone();
        });
        assertTrue(chunk.isUnsaved());
        assertFalse(((net.minecraft.world.level.block.entity.ChestBlockEntity) chunk.getBlockEntities().get(new BlockPos(X, 30, Z))).getItem(0).isEmpty());
    }

    /** Let go of before it was in the world, it is saved with what the mod made and with the chest the disk has. The mod's note may be somewhere else. */
    @Test
    void oneThatNeverEntersIsSavedToo() throws Exception {
        var chunk = chunks.isRead();
        var mine = new BlockPos(X, 30, Z);
        var disks = mine.east();
        var chest = Blocks.CHEST.defaultBlockState();
        chunk.getSection(chunk.getSectionIndex(30)).setBlockState(disks.getX() & 15, 30 & 15, disks.getZ() & 15, chest, false);
        org.kylebeep.legacyconnector.Allocated.set(chunk, net.minecraft.world.level.chunk.LevelChunk.class, "postLoad",
                (net.minecraft.world.level.chunk.LevelChunk.PostLoadProcessor) c -> c.setBlockEntity(new net.minecraft.world.level.block.entity.ChestBlockEntity(disks, chest)));
        org.junit.jupiter.api.Assertions.assertSame(chunks.seen(), org.kylebeep.legacyconnector.core.LateWrites.toSave(chunks.seen()), "nothing was put there");
        assertTrue(chunk.getBlockEntities().isEmpty());
        tick(() -> assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.chest, 0, 2)));
        LegacyTickTurns.drop(); // the server stops: it lets go of its chunks after that
        var saved = org.kylebeep.legacyconnector.core.LateWrites.toSave(chunks.seen());
        org.junit.jupiter.api.Assertions.assertSame(chunk, saved);
        assertTrue(saved.isUnsaved());
        assertFalse(saved.isLightCorrect(), "it is lit when it is read again");
        assertEquals(java.util.Set.of(mine, disks), chunk.getBlockEntities().keySet());
        org.junit.jupiter.api.Assertions.assertSame(chunks.seen(), org.kylebeep.legacyconnector.core.LateWrites.toSave(chunks.seen()), "once");
    }

    /** Without the block entities of the disk it must not be saved over them. */
    @Test
    void oneWhoseBlockEntitiesCannotBeReadStaysAsTheDiskHasIt() throws Exception {
        var chunk = chunks.isRead();
        org.kylebeep.legacyconnector.Allocated.set(chunk, net.minecraft.world.level.chunk.LevelChunk.class, "postLoad",
                (net.minecraft.world.level.chunk.LevelChunk.PostLoadProcessor) c -> { throw new IllegalStateException("of the test"); });
        tick(() -> assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore, 0, 2)));
        org.junit.jupiter.api.Assertions.assertSame(chunks.seen(), org.kylebeep.legacyconnector.core.LateWrites.toSave(chunks.seen()));
    }

    /** In the world the game saves it by itself. */
    @Test
    void oneThatEnteredIsLeftToTheGame() throws Exception {
        var chunk = chunks.isRead();
        var read = chunks.seen();
        tick(() -> assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore, 0, 2)));
        chunks.isNeeded();
        org.junit.jupiter.api.Assertions.assertSame(chunk, org.kylebeep.legacyconnector.core.LateWrites.toSave(chunk));
        org.junit.jupiter.api.Assertions.assertSame(read, org.kylebeep.legacyconnector.core.LateWrites.toSave(read));
    }

    @Test
    void aBlockWithABlockEntityHasItAtOnce() throws Exception {
        var chunk = chunks.isRead();
        var at = new BlockPos(X, 30, Z);
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.chest, 0, 2));
            var tile = world.getTileEntity(X, 30, Z);
            assertTrue(tile instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest, "the generator fills it");
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        // outside a tick callback the chunk is loaded for this question, as in the old game (the chunk store of this test fails when it is made to load)
        org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, () -> world.getTileEntity(X, 30, Z));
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
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.chest, 0, 2));
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2));
            assertNull(world.getTileEntity(X, 30, Z));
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

    /** Straight into the chunk's storage, block by block: also this is saved and lit when the mod is done and the chunk in the world. */
    @Test
    void oresWrittenIntoTheStorageWaitToo() throws Exception {
        var chunk = chunks.isRead();
        chunk.initializeLightSources();
        tick(() -> {
            var storage = world.getChunkProvider().provideChunk(CX, CZ).getBlockStorageArray()[1];
            storage.func_150818_a(X & 15, 30 & 15, Z & 15, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore);
            storage.func_150818_a(X & 15, 31 & 15, Z & 15, legacyconnector.v1_7_10.net.minecraft.init.Blocks.glowstone);
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        theyWaited(chunk);
    }

    @Test
    void aWholeSectionWaitsToo() throws Exception {
        var chunk = chunks.isRead();
        chunk.initializeLightSources();
        tick(() -> {
            org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites.writeSection(level, chunk, 16, i -> (i == ((30 & 15) << 8 | (Z & 15) << 4 | X & 15) ? Blocks.COAL_ORE
                    : i == ((31 & 15) << 8 | (Z & 15) << 4 | X & 15) ? Blocks.GLOWSTONE : Blocks.STONE).defaultBlockState());
            assertFalse(chunk.isUnsaved(), "half of what the mod makes could be saved");
        });
        theyWaited(chunk);
    }

    private void theyWaited(net.minecraft.world.level.chunk.LevelChunk chunk) throws Exception {
        assertTrue(chunk.isUnsaved());
        assertEquals(1, chunks.count(Blocks.COAL_ORE));
        assertEquals(1, chunks.count(Blocks.GLOWSTONE));
        org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites.flushLight(); // the end of the tick
        assertEquals(java.util.List.of(), chunks.lightAskedFor(), "another thread lights the chunk now");
        chunks.isNeeded();
        assertEquals(java.util.List.of(new BlockPos(X, 31, Z)), chunks.lightAskedFor());
    }

    @Test
    void metadataAndTheDeepFormOfAnOre() throws Exception {
        var chunk = chunks.isRead();
        LateWrites.put(level, chunk, new BlockPos(X, 20, Z), Blocks.DEEPSLATE.defaultBlockState());
        tick(() -> {
            assertTrue(world.setBlock(X, 30, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.wool, 0, 2));
            assertTrue(world.setBlockMetadataWithNotify(X, 30, Z, 14, 2));
            assertEquals(14, world.getBlockMetadata(X, 30, Z));
            assertTrue(world.setBlock(X, 20, Z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_ore, 0, 2));
        });
        assertEquals(Blocks.RED_WOOL.defaultBlockState(), chunk.getBlockState(new BlockPos(X, 30, Z)));
        assertEquals(Blocks.DEEPSLATE_COAL_ORE.defaultBlockState(), chunk.getBlockState(new BlockPos(X, 20, Z)));
    }
}
