package org.kylebeep.legacyconnector;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.DebugLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * A server level of which every chunk is still being made: the game has asked for it, and whoever wants it waits, without a limit as the game's server
 * thread does, for a worker that first has {@link #work} to do.
 */
public final class ChunkInTheMaking extends ServerChunkCache {
    public BlocksLevel level;
    /** What the worker does before the chunk is there: it lays out the structures of the chunk. */
    public Runnable work;
    public volatile int waits;
    /** The tile entities of the chunks that are ready. */
    public final java.util.Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.entity.BlockEntity> tiles = null;
    private Finished finished;
    private final java.util.Set<Long> ready = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private ChunkGenerator generator;
    private RandomState random;

    private ChunkInTheMaking() {
        super(null, null, null, null, null, null, 0, 0, false, null, null, null);
    }

    /** All the land is of {@code biome}. */
    public static ChunkInTheMaking of(ResourceKey<Biome> biome) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        var chunks = Allocated.of(ChunkInTheMaking.class);
        chunks.level = level;
        Allocated.set(chunks, ChunkInTheMaking.class, "ready", java.util.concurrent.ConcurrentHashMap.newKeySet());
        chunks.finished = Allocated.of(Finished.class);
        Allocated.set(chunks, ChunkInTheMaking.class, "tiles", new java.util.concurrent.ConcurrentHashMap<>());
        chunks.finished.tiles = chunks.tiles;
        Holder<Biome> land = named(biome);
        chunks.finished.biome = land;
        chunks.generator = Allocated.of(DebugLevelSource.class);
        BiomeSource source = new FixedBiomeSource(land);
        Allocated.set(chunks.generator, ChunkGenerator.class, "biomeSource", source);
        chunks.random = Allocated.of(RandomState.class);
        Allocated.set(level, BlocksLevel.class, "chunks", chunks);
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "chunkSource", chunks);
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.OVERWORLD);
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        var running = MinecraftServer.class.getDeclaredField("running");
        running.setAccessible(true);
        running.setBoolean(level.getServer(), true);
        return chunks;
    }

    private static Holder<Biome> named(ResourceKey<Biome> key) throws ReflectiveOperationException {
        var biomes = new net.minecraft.core.MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        return biomes.register(key, Allocated.of(Biome.class), net.minecraft.core.RegistrationInfo.BUILT_IN);
    }

    /** Runs {@code search} as the server thread; an error of its own is thrown here, one that is not over in ten seconds is an error too. */
    public void onServerThread(Runnable search) throws Exception {
        var failure = new AtomicReference<Throwable>();
        var server = new Thread(() -> {
            try {
                search.run();
            } catch (Throwable t) {
                failure.set(t);
            }
        }, "test server thread");
        server.setDaemon(true); // a dead lock fails the test, not the run
        Allocated.set(level.getServer(), MinecraftServer.class, "serverThread", server);
        Allocated.set(level, net.minecraft.world.level.Level.class, "thread", server); // another thread gets no block entity, and never waits for one
        server.start();
        server.join(10_000);
        if (server.isAlive()) {
            var at = new AssertionError("the server thread stands still");
            at.setStackTrace(server.getStackTrace());
            throw at;
        }
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
        if (getChunkNow(x, z) != null) return finished;
        waits++;
        var made = new CountDownLatch(1);
        var worker = new Thread(() -> {
            work.run();
            done(x, z);
            made.countDown();
        }, "test worker");
        worker.setDaemon(true);
        worker.start();
        // as the game's wait, which ChunkWaitLendsModLocksMixin hands to the mods' turns
        org.kylebeep.legacyconnector.core.LegacyModLocks.lending(() -> made.getCount() == 0, through -> {
            while (!through.getAsBoolean()) java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
        });
        return finished;
    }

    /** This chunk is ready. */
    public void done(int x, int z) {
        ready.add(net.minecraft.world.level.ChunkPos.asLong(x, z));
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return true;
    }

    @Override
    public LevelChunk getChunkNow(int x, int z) {
        return ready.contains(net.minecraft.world.level.ChunkPos.asLong(x, z)) ? finished : null;
    }

    @Override
    public ChunkHolder getVisibleChunkIfPresent(long pos) {
        return null;
    }

    @Override
    public ChunkGenerator getGenerator() {
        return generator;
    }

    @Override
    public RandomState randomState() {
        return random;
    }

    private static final class Finished extends LevelChunk {
        private Holder<Biome> biome;
        private java.util.Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.entity.BlockEntity> tiles;

        private Finished() {
            super(null, null);
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            return 99;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos, EntityCreationType type) {
            return tiles.get(pos);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z) {
            return biome;
        }

        @Override
        public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos) {
            return (pos.getY() < 100 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState();
        }
    }
}
