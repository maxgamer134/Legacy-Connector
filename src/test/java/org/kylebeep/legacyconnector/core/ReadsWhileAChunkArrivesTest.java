package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/**
 * An old mod is told that a chunk has arrived and looks at the chunk beside it, which arrives only when the mod is done. {@link ChunkInTheMaking} lets a
 * question for it stand still, as the game did; ten seconds of that fail the test.
 */
class ReadsWhileAChunkArrivesTest {
    /** The last block of chunk 4, 5 towards the east, and the one beside it in the chunk that is not there. */
    private static final BlockPos EDGE = new BlockPos(79, 120, 88), BESIDE = EDGE.east();

    private ChunkInTheMaking chunks;
    private BlocksLevel level;
    private final Map<BlockPos, BlockState> land = new HashMap<>();
    private final CountDownLatch handlersDone = new CountDownLatch(1);

    private static final class Land extends LevelChunk {
        private Map<BlockPos, BlockState> blocks;
        private ChunkStatus status;

        private Land() {
            super(null, (ChunkPos) null);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            return 77;
        }

        @Override
        public ChunkStatus getPersistedStatus() {
            return status;
        }
    }

    private static final class Unfinished extends ChunkHolder {
        private Land land;

        private Unfinished() {
            super(null, 0, null, null, null, null);
        }

        @Override
        public ChunkAccess getChunkIfPresent(ChunkStatus wanted) {
            return null;
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus wanted) {
            return null;
        }

        @Override
        public ChunkAccess getLatestChunk() {
            return land;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void world() throws Exception {
        chunks = ChunkInTheMaking.of(Biomes.PLAINS).ofItsChunks();
        level = chunks.level;
        chunks.done(4, 5);
        chunks.work = () -> {
            try {
                handlersDone.await(); // the next chunk's turn
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        };
        beside(ChunkStatus.LIGHT);
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        biomes.register(Biomes.PLAINS, Allocated.of(Biome.class), RegistrationInfo.BUILT_IN);
        var all = new ArrayList<Registry<?>>();
        level.withWorldData().registryAccess().registries().forEach(known -> all.add(known.value()));
        all.add(biomes);
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(all));
    }

    private void beside(ChunkStatus status) throws Exception {
        var holder = Allocated.of(Unfinished.class);
        holder.land = Allocated.of(Land.class);
        holder.land.blocks = land;
        holder.land.status = status;
        chunks.unfinished.put(ChunkPos.asLong(5, 5), holder);
    }

    /** What a handler that is told of chunk 4, 5 gets for its question. */
    private <T> T told(Supplier<T> question) throws Exception {
        var answer = new ArrayList<T>();
        chunks.onServerThread(() -> {
            try {
                NeighbourUpdates.arriving(level, () -> answer.add(question.get()));
            } finally {
                handlersDone.countDown();
            }
        });
        assertEquals(0, chunks.waits);
        return answer.getFirst();
    }

    private legacyconnector.v1_7_10.net.minecraft.world.World of1710() {
        return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
    }

    private legacyconnector.v1_12_2.net.minecraft.world.World of1122() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos old(BlockPos pos) {
        return new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ());
    }

    @Test
    void aTileEntityOf1710() throws Exception {
        land.put(BESIDE, Blocks.CHEST.defaultBlockState());
        assertNull(told(() -> of1710().getTileEntity(BESIDE.getX(), BESIDE.getY(), BESIDE.getZ())));
    }

    @Test
    void aTileEntityOf1122() throws Exception {
        land.put(BESIDE, Blocks.CHEST.defaultBlockState());
        assertNull(told(() -> of1122().getTileEntity(old(BESIDE))));
    }

    /** The power comes from the other chunk, whose land is there already. */
    @Test
    void redstonePowerIn1710() throws Exception {
        land.put(BESIDE, Blocks.REDSTONE_BLOCK.defaultBlockState());
        assertTrue(told(() -> of1710().isBlockIndirectlyGettingPowered(EDGE.getX(), EDGE.getY(), EDGE.getZ())));
    }

    @Test
    void redstonePowerIn1122() throws Exception {
        land.put(BESIDE, Blocks.REDSTONE_BLOCK.defaultBlockState());
        assertTrue(told(() -> of1122().isBlockPowered(old(EDGE))));
    }

    @Test
    void redstonePowerInBeta() throws Exception {
        land.put(BESIDE, Blocks.REDSTONE_BLOCK.defaultBlockState());
        assertTrue(told(() -> legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$wrap(level).isEmittingRedstonePower(EDGE.getX(), EDGE.getY(), EDGE.getZ())));
    }

    @Test
    void withoutPowerThereIsNone() throws Exception {
        assertFalse(told(() -> of1710().isBlockIndirectlyGettingPowered(EDGE.getX(), EDGE.getY(), EDGE.getZ())));
    }

    /** The game's own questions, of which the old worlds ask many. */
    @Test
    void blocksAndHeights() throws Exception {
        land.put(BESIDE, Blocks.GLASS.defaultBlockState());
        land.put(BESIDE.above(), Blocks.CHEST.defaultBlockState());
        told(() -> {
            assertEquals(Blocks.GLASS.defaultBlockState(), level.getBlockState(BESIDE));
            assertTrue(level.getBlockState(BESIDE.above()).isAir(), "its block entity cannot be given");
            assertNull(level.getBlockEntity(BESIDE.above()));
            assertEquals(77, level.getChunk(5, 5).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 8));
            assertTrue(level.getBlockState(BESIDE.east(16)).isAir(), "of chunk 6, 5 the game has nothing yet");
            return true;
        });
    }

    /** Worker threads still write to a chunk before it has its light. */
    @Test
    void landThatIsNotDoneIsNotRead() throws Exception {
        beside(ChunkStatus.CARVERS);
        land.put(BESIDE, Blocks.GLASS.defaultBlockState());
        assertTrue(told(() -> level.getBlockState(BESIDE)).isAir());
    }

    /** What is written there is read back, and waits for the chunk. */
    @Test
    void aWriteWaits() throws Exception {
        var glass = Blocks.GLASS.defaultBlockState();
        land.put(BESIDE, Blocks.STONE.defaultBlockState());
        told(() -> {
            var chunk = level.getChunk(5, 5);
            assertEquals(Blocks.STONE.defaultBlockState(), chunk.setBlockState(BESIDE, glass, false));
            assertNull(chunk.setBlockState(BESIDE, glass, false), "nothing changes");
            assertEquals(glass, level.getBlockState(BESIDE));
            return true;
        });
        assertEquals(glass, DeferredGenWrites.pendingState(level, BESIDE));
        assertEquals(Blocks.STONE.defaultBlockState(), land.get(BESIDE));
    }

    /** A chest is shown as air, and land the game has nothing of too: air that is written there is a change all the same. */
    @Test
    void aBlockThatIsNotShownCanBeCleared() throws Exception {
        var air = Blocks.AIR.defaultBlockState();
        land.put(BESIDE, Blocks.CHEST.defaultBlockState());
        told(() -> {
            var chunk = level.getChunk(5, 5);
            assertEquals(Blocks.CHEST.defaultBlockState(), chunk.setBlockState(BESIDE, air, false));
            assertNull(chunk.setBlockState(BESIDE, air, false), "nothing changes");
            assertEquals(air, level.getChunk(6, 5).setBlockState(BESIDE.east(16), air, false));
            return true;
        });
        assertEquals(air, DeferredGenWrites.pendingState(level, BESIDE));
        assertEquals(air, DeferredGenWrites.pendingState(level, BESIDE.east(16)));
    }

    /** A chunk the game has dropped and not saved yet, or only does not hand out any more, is whole: asked for it comes back at once. */
    @Test
    void aDroppedChunkIsNotWaitedForEither() throws Exception {
        var left = BlocksLevel.of(Map.of()).withServer();
        var leaving = org.kylebeep.legacyconnector.LeavingChunk.of(left);
        int x = org.kylebeep.legacyconnector.LeavingChunk.X, z = org.kylebeep.legacyconnector.LeavingChunk.Z;
        leaving.isOnItsWay();
        NeighbourUpdates.arriving(left, () -> assertFalse(ArrivingChunks.never(left, x, z)));
        leaving.isDropped();
        NeighbourUpdates.arriving(left, () -> assertFalse(ArrivingChunks.never(left, x, z)));
        leaving.isGone();
        NeighbourUpdates.arriving(left, () -> assertTrue(ArrivingChunks.never(left, x, z)));
    }

    /** Only where the wait would not end: not for a chunk that is there, not after the handlers, and not in a level that tells nobody anything. */
    @Test
    void otherwiseTheGameAnswers() throws Exception {
        told(() -> {
            assertFalse(ArrivingChunks.never(level, 4, 5));
            assertTrue(ArrivingChunks.never(level, 5, 5));
            return true;
        });
        chunks.onServerThread(() -> {
            assertFalse(ArrivingChunks.never(level, 5, 5));
            assertNull(ArrivingChunks.instead(level, 5, 5));
        });
        var other = ChunkInTheMaking.of(Biomes.PLAINS);
        other.onServerThread(() -> NeighbourUpdates.arriving(other.level, () -> {
            assertTrue(ArrivingChunks.never(other.level, 5, 5));
            assertFalse(ArrivingChunks.never(level, 5, 5));
        }));
    }

    /** A handler loads land of another dimension, which arrives in between: the first level's next chunk still has to wait for both. */
    @Test
    void oneDimensionInsideTheOther() throws Exception {
        var other = ChunkInTheMaking.of(Biomes.PLAINS);
        chunks.onServerThread(() -> {
            var self = Thread.currentThread();
            try {
                Allocated.set(other.level.getServer(), net.minecraft.server.MinecraftServer.class, "serverThread", self);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            NeighbourUpdates.arriving(level, () -> {
                NeighbourUpdates.arriving(other.level, () -> assertTrue(ArrivingChunks.never(level, 5, 5)));
                assertTrue(ArrivingChunks.never(level, 5, 5));
                assertFalse(ArrivingChunks.never(other.level, 5, 5));
            });
        });
    }
}
