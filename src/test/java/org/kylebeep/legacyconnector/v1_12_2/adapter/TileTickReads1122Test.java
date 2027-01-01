package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.core.LegacyChunkLoading;
import testmod1122.EdgeReader1122;

/** What a 1.12.2 tile entity reads in a chunk that is not ready: in its own tick it waits as in the old game, anywhere else it does not. */
class TileTickReads1122Test {
    /** The host stands in chunk 0, 0, at its east edge. */
    private static final BlockPos AT = new BlockPos(15, 64, 5);

    private ServerLevel level;
    private Chunks chunks;
    private World world;
    private EdgeReader1122 tile;
    private Legacy1122BlockEntity host;

    @BeforeAll
    static void bootstrap() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** A chunk cache whose chunks are stone, and come only when somebody waits for them. */
    private static class Chunks extends ServerChunkCache {
        Set<Long> ready, asked, tickets;
        int waits;
        Runnable meanwhile;

        private Chunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public ChunkHolder getVisibleChunkIfPresent(long pos) {
            return null;
        }

        @Override
        public boolean hasChunk(int x, int z) {
            return asked.contains(ChunkPos.asLong(x, z)) || ready.contains(ChunkPos.asLong(x, z));
        }

        @Override
        public LevelChunk getChunkNow(int x, int z) {
            try {
                return ready.contains(ChunkPos.asLong(x, z)) ? Allocated.of(Stone.class) : null;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
            if (load && ready.add(ChunkPos.asLong(x, z))) {
                waits++;
                if (meanwhile != null) meanwhile.run();
            }
            return getChunkNow(x, z);
        }

        @Override
        public <T> void addRegionTicket(TicketType<T> type, ChunkPos pos, int distance, T value, boolean forceTicks) {
            tickets.add(pos.toLong());
        }
    }

    private static class NamedLevel extends ServerLevel {
        net.minecraft.resources.ResourceKey<Level> name;
        BlockPos spawn;

        @Override
        public net.minecraft.resources.ResourceKey<Level> dimension() {
            return name;
        }

        @Override
        public BlockPos getSharedSpawnPos() {
            return spawn;
        }

        private NamedLevel() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }
    }

    private static class Stone extends LevelChunk {
        @Override
        public java.util.Map<BlockPos, BlockEntity> getBlockEntities() {
            return java.util.Map.of();
        }

        private Stone() {
            super(null, null);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        }

        @Override
        public int getHeight(net.minecraft.world.level.levelgen.Heightmap.Types type, int x, int z) {
            return 69;
        }
    }

    @BeforeEach
    void aServerWithOneReadyChunk() throws Exception {
        MinecraftServer server = Allocated.of(DedicatedServer.class);
        Allocated.set(server, MinecraftServer.class, "serverThread", Thread.currentThread());
        running(server, true);
        NamedLevel made = Allocated.of(NamedLevel.class);
        level = made;
        made.name = Level.OVERWORLD;
        made.spawn = new BlockPos(5000, 70, 5000);
        chunks = Allocated.of(Chunks.class);
        chunks.ready = new HashSet<>(Set.of(ChunkPos.asLong(0, 0)));
        chunks.asked = new HashSet<>();
        chunks.tickets = new HashSet<>();
        Allocated.set(level, ServerLevel.class, "server", server);
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);
        Allocated.set(level, ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        Allocated.set(level, Level.class, "dimensionTypeRegistration", Holder.direct(new DimensionType(OptionalLong.empty(), true, false, false, true, 1.0, true, false, -64, 384,
                384, net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD, net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0.0F,
                new DimensionType.MonsterSettings(false, true, ConstantInt.of(0), 0))));
        world = new World(level) {};
        tile = new EdgeReader1122();
        tile.setWorld(world);
        host = Allocated.of(Legacy1122BlockEntity.class);
        Allocated.set(host, BlockEntity.class, "worldPosition", AT);
        Allocated.set(host, BlockEntity.class, "level", level);
        Allocated.set(host, BlockEntity.class, "blockState", net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState());
        Allocated.set(host, Legacy1122BlockEntity.class, "legacy", tile);
        reads(16, 64, 5);
    }

    private static void running(MinecraftServer server, boolean on) throws Exception {
        var f = MinecraftServer.class.getDeclaredField("running");
        f.setAccessible(true);
        f.setBoolean(server, on);
    }

    private legacyconnector.v1_12_2.net.minecraft.block.Block block(int x, int y, int z) {
        return world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z)).getBlock();
    }

    private void reads(int x, int y, int z) {
        tile.at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
    }

    @Test
    void theBlockNextDoorIsWaitedFor() {
        host.tick();
        assertSame(Blocks.STONE, tile.inTick);
        assertEquals(1, chunks.waits);
        host.tick();
        assertEquals(1, chunks.waits, "it is ready now");
        assertSame(Blocks.AIR, block(40, 64, 5), "the wait ends with the tick");
    }

    @Test
    void aChunkNobodyAskedForStaysAir() {
        reads(40, 64, 5);
        host.tick();
        assertSame(Blocks.AIR, tile.inTick);
        assertEquals(0, chunks.waits);
        assertTrue(world.isAirBlock(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(40, 64, 5)));
    }

    @Test
    void aChunkTheGameAskedForIsWaitedFor() {
        reads(40, 64, 5);
        chunks.asked.add(ChunkPos.asLong(2, 0));
        host.tick();
        assertSame(Blocks.STONE, tile.inTick);
    }

    /** BuildCraft's quarry forces its area and looks at it in the same tick: the game does not know the ticket yet. */
    @Test
    void aChunkForcedInThisTickIsWaitedFor() {
        reads(100, 64, 5);
        tile.first = () -> LegacyChunkLoading.force(level, new UUID(1, 2), 6, 0, true);
        host.tick();
        assertEquals(Set.of(ChunkPos.asLong(6, 0)), chunks.tickets);
        assertFalse(chunks.asked.contains(ChunkPos.asLong(6, 0)));
        assertSame(Blocks.STONE, tile.inTick);
        assertEquals(1, chunks.waits);
    }

    /** A server that closes its worlds unloads every chunk; the old game dropped the worlds without a word to their tile entities. */
    @Test
    void theCloseOfAWorldIsNoUnload() throws Exception {
        running(level.getServer(), false);
        host.onChunkUnloaded();
        assertEquals(0, tile.unloads, "a quarry would give its ticket back before the tickets are saved");
        running(level.getServer(), true);
        host.onChunkUnloaded();
        assertEquals(1, tile.unloads);
    }

    @Test
    void unloadingNeverWaits() {
        chunks.asked.add(ChunkPos.asLong(1, 0));
        host.onChunkUnloaded();
        assertSame(Blocks.AIR, tile.atUnload);
        assertEquals(0, chunks.waits);
    }

    /** Its own chunk is found, as it is, instead of read from the file again. */
    @Test
    void aTileEntityThatGoesFindsItsChunk() throws Exception {
        LevelChunk going = Allocated.of(Stone.class);
        Allocated.set(going, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        var found = new Object[2];
        Allocated.set(host, Legacy1122BlockEntity.class, "legacy", new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity() {
            @Override
            public void onChunkUnload() {
                found[0] = org.kylebeep.legacyconnector.core.UnloadingChunk.at(level, ChunkPos.asLong(0, 0));
                found[1] = org.kylebeep.legacyconnector.core.UnloadingChunk.at(level, ChunkPos.asLong(1, 0));
            }
        });
        org.kylebeep.legacyconnector.core.UnloadingChunk.tiles(level, going, host::onChunkUnloaded);
        assertSame(going, found[0]);
        assertNull(found[1], "only the chunk that goes");
    }

    /** The save and exit hang of October: the neighbours of a tile entity that goes were waited for while the server stopped. */
    @Test
    void aTileTakenAwayInATickDoesNotWaitButTheTickStillDoes() throws Exception {
        var other = new EdgeReader1122();
        other.setWorld(world);
        other.at = tile.at;
        Legacy1122BlockEntity gone = Allocated.of(Legacy1122BlockEntity.class);
        Allocated.set(gone, BlockEntity.class, "worldPosition", AT.above());
        Allocated.set(gone, BlockEntity.class, "level", level);
        Allocated.set(gone, Legacy1122BlockEntity.class, "legacy", other);
        tile.first = gone::setRemoved;
        host.tick();
        assertSame(Blocks.AIR, other.atInvalidate);
        assertSame(Blocks.STONE, tile.inTick);
    }

    @Test
    void whatRunsWhileTheServerWaitsDoesNotWaitItself() {
        var seen = new Object[1];
        chunks.asked.add(ChunkPos.asLong(5, 5));
        chunks.meanwhile = () -> seen[0] = block(85, 64, 85);
        host.tick();
        assertSame(Blocks.AIR, seen[0]);
        assertEquals(1, chunks.waits);
        assertSame(Blocks.STONE, tile.inTick);
    }

    @Test
    void aWorldTickHandlerDoesNotWait() {
        chunks.asked.add(ChunkPos.asLong(1, 0));
        assertSame(Blocks.AIR, block(16, 64, 5));
        assertEquals(0, chunks.waits);
    }

    @Test
    void aStoppingServerDoesNotWait() throws Exception {
        running(level.getServer(), false);
        host.tick();
        assertSame(Blocks.AIR, tile.inTick);
        assertEquals(0, chunks.waits);
    }

    /** A quarry whose ticket holds only its own chunk: the game lets go of the one beside it after every read, which would then be read from the disk in every tick. */
    @Test
    void aChunkThatIsWaitedForAgainAndAgainIsKept() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertEquals(Set.of(), chunks.tickets);
            chunks.ready.remove(ChunkPos.asLong(1, 0));
            host.tick();
            assertSame(Blocks.STONE, tile.inTick);
            Allocated.set(level.getServer(), MinecraftServer.class, "tickCount", i + 1);
        }
        assertEquals(3, chunks.waits);
        assertEquals(Set.of(ChunkPos.asLong(1, 0)), chunks.tickets);
    }

    /** isBlockLoaded only looked in the old game, too. */
    @Test
    void lookingDoesNotLoad() {
        var there = new boolean[2];
        tile.first = () -> {
            there[0] = world.isBlockLoaded(tile.at);
            there[1] = world.isAreaLoaded(tile.at, 4);
            assertEquals(0, chunks.waits);
        };
        host.tick();
        assertFalse(there[0] || there[1]);
        assertSame(Blocks.STONE, tile.inTick);
    }

    @Test
    void aTickThatFailsEndsTheWaitingToo() {
        tile.first = () -> {
            throw new IllegalStateException("the mod's own fault");
        };
        host.tick();
        assertSame(Blocks.AIR, block(16, 64, 5));
    }

    /** World.getHeight answered 0 for a chunk that was not loaded, and loaded none; one the game has asked for was there. */
    @Test
    void aHeightLoadsNoChunkNobodyAskedFor() {
        chunks.asked.add(ChunkPos.asLong(2, 0));
        int[] heights = new int[3];
        tile.first = () -> {
            heights[0] = world.getHeight(40, 5);
            heights[1] = world.getHeight(16, 5);
            heights[2] = world.getHeight(500, 5);
            assertEquals(1, chunks.waits);
        };
        host.tick();
        assertEquals(70, heights[0], "asked for");
        assertEquals(0, heights[1], "beside the tile entity, but nobody had loaded it");
        assertEquals(0, heights[2]);
    }

    /** Forge's isSideSolid took the chunk: a pipe at the edge that asks for the wall beside it. */
    @Test
    void theSideOfABlockNextDoorIsWaitedFor() {
        var solid = new boolean[1];
        tile.first = () -> solid[0] = world.isSideSolid(tile.at, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.WEST, false);
        host.tick();
        assertTrue(solid[0]);
        assertEquals(1, chunks.waits);
    }

    /** A machine that reads in its tick while another thread does: only the server thread waits. */
    @Test
    void anotherThreadDoesNotWaitMeanwhile() throws Exception {
        var seen = new Object[1];
        tile.first = () -> {
            var reader = new Thread(() -> seen[0] = block(16, 64, 5));
            reader.start();
            try {
                reader.join(20_000);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            assertEquals(0, chunks.waits);
        };
        host.tick();
        assertSame(Blocks.AIR, seen[0]);
        assertSame(Blocks.STONE, tile.inTick);
    }

    /** Mods that are told of a chunk inside the tick (the tick loaded it) wait for nothing: the next chunk arrives when they are done. */
    @Test
    void whoIsToldOfAnArrivingChunkDoesNotWait() {
        var seen = new Object[1];
        tile.first = () -> org.kylebeep.legacyconnector.core.NeighbourUpdates.arriving(level, () -> seen[0] = block(16, 64, 5));
        host.tick();
        assertSame(Blocks.AIR, seen[0]);
        assertEquals(1, chunks.waits, "the tick's own read");
        assertSame(Blocks.STONE, tile.inTick);
    }
}
