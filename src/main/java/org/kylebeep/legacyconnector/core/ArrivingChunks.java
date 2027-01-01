package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/**
 * What an old mod reads beside a chunk while it is told that the chunk has arrived (Forge's ChunkEvent.Load).
 *
 * <p>The old games' {@code provideChunk} read or made the chunk beside it on the spot, and the mod got its blocks. Today the chunks of a level arrive one
 * after the other, and the next one only when the handlers of this one are done: whoever waits for it in a handler waits for ever, and the world never
 * opened. So nobody waits there. The question is answered from what the game has of that chunk so far, which beside an arriving one is all of its land.
 */
public final class ArrivingChunks {
    private ArrivingChunks() {}

    /** The levels whose arriving chunk is being told of, the last one innermost: a handler can load land of another dimension, which arrives in between. */
    private static final List<ServerLevel> TELLING = new ArrayList<>();
    private static final Map<ServerLevel, Map<Long, LevelChunk>> VIEWS = new HashMap<>();

    /** Runs the handlers that are told of a chunk of {@code level}. On the server thread. */
    static void telling(ServerLevel level, Runnable handlers) {
        TELLING.add(level);
        try {
            handlers.run();
        } finally {
            TELLING.removeLast();
            if (!TELLING.contains(level)) VIEWS.remove(level);
        }
    }

    /** Whether the wait for this chunk would never end. A finished chunk that is not handed out any more, or dropped and not saved yet, comes back at once. */
    public static boolean never(ServerLevel level, int cx, int cz) {
        if (!level.getServer().isSameThread() || !TELLING.contains(level) || ReadyChunks.ready(level, cx, cz)) return false;
        if (ReadyChunks.kept(level, cx, cz) != null) return false;
        var holder = ReadyChunks.holder(level, cx, cz);
        return holder == null || holder.getChunkIfPresentUnchecked(ChunkStatus.FULL) == null;
    }

    /** What to answer with instead of waiting for the chunk, or null where the wait ends. */
    public static LevelChunk instead(ServerLevel level, int cx, int cz) {
        if (!never(level, cx, cz)) return null;
        return VIEWS.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(ChunkPos.asLong(cx, cz), at -> new View(level, cx, cz));
    }

    /**
     * The land of a chunk that is not there yet. What is written to it waits for the chunk. Its block entities are not made, so their blocks are not shown
     * either: a mod that finds its machine asks for the tile entity next, and does not expect to get none.
     */
    private static final class View extends EmptyLevelChunk {
        private final ServerLevel level;
        private final ChunkAccess land;

        private View(ServerLevel level, int cx, int cz) {
            super(level, new ChunkPos(cx, cz), null);
            this.level = level;
            var holder = ReadyChunks.holder(level, cx, cz);
            var latest = holder == null ? null : holder.getLatestChunk();
            // before that step worker threads still write to it
            land = latest != null && latest.getPersistedStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT) ? latest : null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            if (level.isOutsideBuildHeight(pos)) return Blocks.VOID_AIR.defaultBlockState();
            BlockState state = known(pos);
            return state == null || state.hasBlockEntity() ? Blocks.AIR.defaultBlockState() : state;
        }

        /** The block that waits for the place, else the one of the land; null where the game has none yet. */
        private BlockState known(BlockPos pos) {
            BlockState waiting = DeferredGenWrites.pendingState(level, pos);
            return waiting != null || land == null ? waiting : land.getBlockState(pos);
        }

        @Override
        public BlockState setBlockState(BlockPos pos, BlockState state, boolean isMoving) {
            if (level.isOutsideBuildHeight(pos)) return null;
            BlockState before = known(pos); // not what is shown: a chest that is cleared has to go
            if (before == state) return null;
            DeferredGenWrites.block(level, pos.immutable(), state);
            return before == null ? Blocks.AIR.defaultBlockState() : before;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getLightEmission(BlockPos pos) {
            return getBlockState(pos).getLightEmission(this, pos);
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            return land == null ? getMinBuildHeight() - 1 : land.getHeight(type, x, z);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z) {
            return land == null ? level.getUncachedNoiseBiome(x, y, z) : land.getNoiseBiome(x, y, z);
        }
    }
}
