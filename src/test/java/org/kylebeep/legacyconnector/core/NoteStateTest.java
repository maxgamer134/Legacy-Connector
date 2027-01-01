package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What a mod writes into the tile entity of the game's note block is there the next time it asks, and the block plays it. */
class NoteStateTest {
    private static final BlockPos AT = new BlockPos(8, 64, 8);
    private BlocksLevel level;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void empty() throws Exception {
        level = BlocksLevel.of(Map.of(AT, Blocks.NOTE_BLOCK.defaultBlockState())).writable().withServer();
    }

    private int note() {
        return level.getBlockState(AT).getValue(NoteBlock.NOTE);
    }

    @Test
    void theNoteStays1710() {
        class Tile extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote {
            Tile() {
                super(level, AT);
            }
        }
        var first = new Tile();
        var second = new Tile();
        Tile.mcc$set$note(first, (byte) 12);
        assertEquals(12, note());
        assertEquals(12, Tile.mcc$get$note(second), "each view shows the same block");
        second.changePitch();
        assertEquals(13, Tile.mcc$get$note(first));
        assertFalse(Tile.mcc$get$previousRedstoneState(first));
        Tile.mcc$set$previousRedstoneState(first, true);
        assertTrue(level.getBlockState(AT).getValue(NoteBlock.POWERED));
        Tile.mcc$set$note(first, (byte) 24);
        second.changePitch();
        assertEquals(0, note());
    }

    @Test
    void aTileOfAModsOwnKeepsItsNote1710() {
        var own = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote();
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$set$note(own, (byte) 7);
        assertEquals(7, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$get$note(own));
        assertEquals(0, note());
    }

    @Test
    void aPlantPutIntoTheGamesPotIsThere1122() {
        level.put(AT, Blocks.FLOWER_POT.defaultBlockState());
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(pos);
        var red = legacyconnector.v1_12_2.net.minecraft.init.Blocks.RED_FLOWER;
        tile.setItemStack(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(red, 1, 0));
        assertEquals(Blocks.POTTED_POPPY, level.getBlockState(AT).getBlock());
        tile.setItemStack(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(red, 1, 1));
        assertEquals(Blocks.POTTED_BLUE_ORCHID, level.getBlockState(AT).getBlock());
        tile.setItemStack(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        assertEquals(Blocks.FLOWER_POT, level.getBlockState(AT).getBlock());
    }

    @Test
    void theNoteStays1122() {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(pos);
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(tile, (byte) 9);
        assertEquals(9, note());
        var again = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(pos);
        assertEquals(9, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$get$note(again));
    }

    private static final BlockPos THERE = new BlockPos(8, 66, 8);

    private int noteThere() {
        return level.getBlockState(THERE).getValue(NoteBlock.NOTE);
    }

    /** A frame or a carrier takes the tile along: the block goes, stands elsewhere again and gets the tile it had. */
    @Test
    void aMovedTileBringsItsNote1122() {
        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 9).setValue(NoteBlock.POWERED, true));
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8));
        level.put(AT, Blocks.AIR.defaultBlockState());
        level.put(THERE, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 3));
        world.setTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 66, 8), tile);
        assertEquals(9, noteThere());
        assertTrue(level.getBlockState(THERE).getValue(NoteBlock.POWERED));
        assertEquals(9, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$get$note(tile));
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(tile, (byte) 12);
        assertEquals(12, noteThere(), "the tile is the new block's");
    }

    /** The mod names the place itself, before it hands the tile over. */
    @Test
    void aTileThatIsToldItsPlaceFirst1122() {
        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 9));
        level.put(THERE, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 3));
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var there = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 66, 8);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8));
        tile.setPos(there);
        assertEquals(9, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$get$note(tile));
        assertEquals(3, noteThere(), "naming a place writes nothing");
        world.setTileEntity(there, tile);
        assertEquals(9, noteThere());
        assertEquals(9, note());
    }

    /** Taken to another world, at the same coordinates. */
    @Test
    void aTileTakenToAnotherWorldBringsItsNote1122() throws Exception {
        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 9));
        var there = BlocksLevel.of(Map.of(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 3))).writable().withServer();
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) new legacyconnector.v1_12_2.net.minecraft.world.World(level) {}.getTileEntity(pos);
        new legacyconnector.v1_12_2.net.minecraft.world.World(there) {}.setTileEntity(pos, tile);
        assertEquals(9, there.getBlockState(AT).getValue(NoteBlock.NOTE));
        assertEquals(9, note());
    }

    // ---- a world a generator was handed and a mod kept: the region is done, the live world is what stands there

    private static final BlockPos POT = new BlockPos(9, 64, 8);

    /** A finished region that had other blocks there, over the live world. */
    private org.kylebeep.legacyconnector.GenRegionForTests kept() throws Exception {
        running(true);
        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 5));
        level.put(POT, Blocks.POTTED_POPPY.defaultBlockState());
        var region = org.kylebeep.legacyconnector.GenRegionForTests.readable();
        region.blocks = new java.util.HashMap<>(Map.of(AT, Blocks.STONE.defaultBlockState(), POT, Blocks.STONE.defaultBlockState()));
        return region.over(level);
    }

    private void onlyTheLiveWorldChanged(org.kylebeep.legacyconnector.GenRegionForTests region, int note, net.minecraft.world.level.block.Block pot) {
        assertEquals(note, note());
        assertEquals(pot, level.getBlockState(POT).getBlock());
        assertEquals(Map.of(AT, Blocks.STONE.defaultBlockState(), POT, Blocks.STONE.defaultBlockState()), region.blocks);
    }

    private void running(boolean yes) throws Exception {
        org.kylebeep.legacyconnector.Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", yes);
    }

    /** The world itself, not a region: another thread, and the time the server saves and stops in, get the same answer. */
    @Test
    void theLiveWorldFromAnotherThreadAndWhileTheServerStops() throws Exception {
        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, 5));
        var old = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var newer = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8);
        java.util.concurrent.Callable<java.util.List<Integer>> notes = () -> java.util.List.of(
                (int) legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$get$note((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote) old.getTileEntity(8, 64, 8)),
                (int) legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$get$note((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) newer.getTileEntity(at)));
        for (boolean yes : new boolean[] {true, false}) {
            running(yes);
            assertEquals(java.util.List.of(5, 5), notes.call(), "running " + yes);
            assertEquals(java.util.List.of(5, 5), onAModsThread(notes), "on another thread, running " + yes);
        }
    }

    private static <T> T onAModsThread(java.util.concurrent.Callable<T> call) throws Exception {
        try (var thread = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            return thread.submit(call).get();
        }
    }

    /** What other threads handed to the server's. */
    private void serverTurn() throws Exception {
        var tasks = net.minecraft.util.thread.BlockableEventLoop.class.getDeclaredField("pendingRunnables");
        tasks.setAccessible(true);
        for (Object task; (task = ((java.util.Queue<?>) tasks.get(level.getServer())).poll()) != null;) ((Runnable) task).run();
    }

    @Test
    void throughAKeptRegionBlockAndTileAgree1710() throws Exception {
        var region = kept();
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        assertEquals(legacyconnector.v1_7_10.net.minecraft.init.Blocks.noteblock, world.getBlock(8, 64, 8));
        var tile = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(8, 64, 8);
        var pot = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(9, 64, 8);
        assertEquals(5, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$get$note(tile));
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$set$note(tile, (byte) 7);
        pot.func_145964_a(null, 0);
        onlyTheLiveWorldChanged(region, 7, Blocks.FLOWER_POT);
    }

    @Test
    void throughAKeptRegionBlockAndTileAgree1122() throws Exception {
        var region = kept();
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8);
        assertEquals(legacyconnector.v1_12_2.net.minecraft.init.Blocks.NOTEBLOCK, world.getBlockState(at).getBlock());
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(at);
        var pot = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(9, 64, 8));
        assertEquals(5, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$get$note(tile));
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(tile, (byte) 7);
        pot.setItemStack(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        onlyTheLiveWorldChanged(region, 7, Blocks.FLOWER_POT);
    }

    /** The mod's own thread neither waits for the server nor changes the world itself: the server does. */
    @Test
    void onAModsOwnThreadTheServerWrites1710() throws Exception {
        var region = kept();
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        assertEquals(5, onAModsThread(() -> {
            var tile = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(8, 64, 8);
            byte seen = legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$get$note(tile);
            legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote.mcc$set$note(tile, (byte) 7);
            ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(9, 64, 8)).func_145964_a(null, 0);
            return (int) seen;
        }));
        onlyTheLiveWorldChanged(region, 5, Blocks.POTTED_POPPY);
        serverTurn();
        onlyTheLiveWorldChanged(region, 7, Blocks.FLOWER_POT);
    }

    @Test
    void onAModsOwnThreadTheServerWrites1122() throws Exception {
        var region = kept();
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
        var potAt = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(9, 64, 8);
        assertEquals(5, onAModsThread(() -> {
            var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8));
            byte seen = legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$get$note(tile);
            legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(tile, (byte) 7);
            ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(potAt)).setItemStack(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
            world.getTileEntity(potAt); // asked again before the server's turn: what was set is not lost
            return (int) seen;
        }));
        onlyTheLiveWorldChanged(region, 5, Blocks.POTTED_POPPY);
        serverTurn();
        onlyTheLiveWorldChanged(region, 7, Blocks.FLOWER_POT);
    }

    /** The chunk was unloaded before the server's turn: whoever asks for it to be loaded fails here. */
    private static final class Gone extends net.minecraft.server.level.ServerChunkCache {
        private Gone() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public net.minecraft.server.level.ChunkHolder getVisibleChunkIfPresent(long pos) {
            return null;
        }

        @Override
        public net.minecraft.world.level.chunk.LevelChunk getChunkNow(int x, int z) {
            return null;
        }

        @Override
        public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus status, boolean load) {
            throw new AssertionError("the chunk is asked for");
        }
    }

    private void sets(int... notes) throws Exception {
        onAModsThread(() -> {
            for (int note : notes) NoteState.setNote(level, AT, (byte) note);
            return null;
        });
    }

    @Test
    void theServerWritesInTheOrderOfTheModsThread() throws Exception {
        sets(7, 3, 9);
        assertEquals(0, note());
        serverTurn();
        assertEquals(9, note());
    }

    @Test
    void aChunkThatIsGoneByThenIsNotLoaded() throws Exception {
        sets(7);
        var there = level.getChunkSource();
        org.kylebeep.legacyconnector.Allocated.set(level, BlocksLevel.class, "chunks", org.kylebeep.legacyconnector.Allocated.of(Gone.class));
        serverTurn();
        org.kylebeep.legacyconnector.Allocated.set(level, BlocksLevel.class, "chunks", there); // the test itself reads the block of a chunk
        assertEquals(0, note());
    }

    @Test
    void aStoppedServerWritesNothingAndKeepsNothing() throws Exception {
        org.kylebeep.legacyconnector.Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "stopped", true);
        sets(7);
        serverTurn();
        assertEquals(0, note());
    }
}
