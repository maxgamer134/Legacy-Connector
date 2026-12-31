package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * What a legacy populator (1.7.10 and 1.12.2 families) reads past the chunks its generation region covers. The old game generated the chunk a read touched; a modern region
 * holds only half-made chunks out there, which read as air. Generators decide by what they read: Roguelike Dungeons places a room only when
 * its shell is solid and writes many walls only where there is no air, so far rooms and whole floors were left out (#124). In order: a block
 * the layer still has to place there, the block of a chunk that is fully loaded, the block of a chunk another worker has already filled
 * with terrain (status NOISE or later), else the terrain the chunk generator will produce there (its base column: rock, water and air,
 * without surface rules and carvers).
 *
 * <p>Base columns are the expensive part (a full noise evaluation per column: a quarter of the generation time of a pack whose CoFH
 * features test far blocks), so they are shared by all generation threads of a level in a lock-free direct-mapped table; a column is
 * immutable once made, so two threads computing the same one only waste the second copy. One column stands for its 4x4 noise cell (the
 * noise is interpolated across a cell; not in a dimension a legacy generator makes): some generators read before every write, so a dungeon chunk took minutes column by column.
 */
public final class GenerationFarReads {
    /** Column slots per level (a power of two): 16384 noise cells, a 512x512 area. */
    private static final int SLOTS = 1 << 14;

    /**
     * A column: {@code top} the height above which the generator's terrain is air ({@link Integer#MIN_VALUE} when unknown), {@code column}
     * the whole column once a read below the top needed it.
     */
    private record Column(long key, int top, NoiseColumn column) {}

    /** Per level; weak so a stopped server's levels are not kept. */
    private static final Map<ServerLevel, AtomicReferenceArray<Column>> TABLES = new WeakHashMap<>();

    /** The table this thread used last (a thread generates one level at a time); the level weakly, pool threads outlive servers. */
    private static final ThreadLocal<Object[]> LAST = ThreadLocal.withInitial(() -> new Object[] {new java.lang.ref.WeakReference<>(null), null});

    /** The answer of a generator that cannot tell now: read as air this once and not kept. */
    public static final net.minecraft.world.level.NoiseColumn UNKNOWN = new net.minecraft.world.level.NoiseColumn(0, new BlockState[0]);

    private GenerationFarReads() {
    }

    @SuppressWarnings("unchecked")
    private static AtomicReferenceArray<Column> table(ServerLevel level) {
        Object[] last = LAST.get();
        if (((java.lang.ref.WeakReference<?>) last[0]).get() == level) return (AtomicReferenceArray<Column>) last[1];
        AtomicReferenceArray<Column> table;
        synchronized (TABLES) {
            table = TABLES.computeIfAbsent(level, l -> new AtomicReferenceArray<>(SLOTS));
        }
        last[0] = new java.lang.ref.WeakReference<>(level);
        last[1] = table;
        return table;
    }

    private static int slot(long key) {
        return (int) ((key * 0x9E3779B97F4A7C15L) >>> 50) & (SLOTS - 1);
    }

    /** Whether the generator's base height is its terrain's exact top (the game's noise generators; not a legacy provider's prediction). */
    private static boolean exactHeight(net.minecraft.world.level.chunk.ChunkGenerator generator, int x, int z) {
        if (generator.getClass() == net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class) return true;
        return generator instanceof org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyEndChunkGenerator
                && org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyEndChunkGenerator.exactBaseHeight(x, z);
    }

    public static BlockState state(WorldGenRegion region, BlockPos pos) {
        ServerLevel level = region.getLevel();
        if (level.isOutsideBuildHeight(pos.getY())) return Blocks.AIR.defaultBlockState();
        var land = region instanceof org.kylebeep.legacyconnector.core.worldgen.StructurePreviews.Land l ? l : null;
        if (land != null) land.goOn();
        BlockState pending = DeferredGenWrites.pendingState(level, pos);
        if (pending != null) return pending;
        if (land != null) return land.beyond(pos.getY()); // the world's own terrain has nothing to do with it, and is dear to work out
        try {
            var holder = org.kylebeep.legacyconnector.core.ReadyChunks.holder(level, pos.getX() >> 4, pos.getZ() >> 4);
            if (holder != null) {
                var chunk = holder.getChunkIfPresent(ChunkStatus.FULL);
                if (chunk != null) return chunk.getBlockState(pos);
                // a chunk past NOISE holds the real terrain (and, past SURFACE, its top blocks); reading it costs nothing
                ChunkAccess proto = holder.getChunkIfPresentUnchecked(ChunkStatus.NOISE);
                if (proto != null && proto.getPersistedStatus().isOrAfter(ChunkStatus.NOISE)) return proto.getBlockState(pos);
            }
            AtomicReferenceArray<Column> table = table(level);
            var generator = level.getChunkSource().getGenerator();
            // one column per 4x4 noise cell, taken at the cell's centre; a legacy generator makes the whole chunk at once, so each column is its own:
            // the same block as the chunk will have, whether it is there yet or not
            boolean own = generator instanceof org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122
                    || generator instanceof org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator;
            int cellX = own ? pos.getX() : (pos.getX() & ~3) + 2, cellZ = own ? pos.getZ() : (pos.getZ() & ~3) + 2;
            long key = ((long) cellX << 32) | (cellZ & 0xFFFFFFFFL);
            int slot = slot(key);
            Column column = table.get(slot);
            if (column == null || column.key != key) {
                // the height first: a noise generator finds it from the top down and stops at the first solid cell, where the full column
                // evaluates every cell; most far reads look at the sky (Natura's clouds over the End's islands: seconds per chunk)
                int top = exactHeight(generator, cellX, cellZ)
                        ? generator.getBaseHeight(cellX, cellZ, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                                level, level.getChunkSource().randomState())
                        : Integer.MIN_VALUE;
                column = new Column(key, top, null);
                table.set(slot, column);
            }
            if (column.top != Integer.MIN_VALUE && pos.getY() >= column.top) return Blocks.AIR.defaultBlockState();
            if (column.column == null) {
                var made = generator.getBaseColumn(cellX, cellZ, level, level.getChunkSource().randomState());
                if (made == UNKNOWN) return Blocks.AIR.defaultBlockState();
                column = new Column(key, column.top, made);
                table.set(slot, column);
            }
            BlockState state = column.column.getBlock(pos.getY());
            return state == null ? Blocks.AIR.defaultBlockState() : state;
        } catch (RuntimeException e) {
            // a chunk generator that cannot predict a column
            return Blocks.AIR.defaultBlockState();
        }
    }
}
