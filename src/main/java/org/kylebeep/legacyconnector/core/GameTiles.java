package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * The block entities in the loaded chunks of a level, for the old games' {@code World.loadedTileEntityList}: that held the tile entity of every chest,
 * furnace and spawner beside the mods' own. Nothing is kept of them while no mod reads such a list; then its level's chunks are walked. An instance
 * remembers for a while which of them a version has no tile entity for (each shim has one): to find that out another mod is asked what its block offers.
 */
public final class GameTiles {
    private static final AtomicInteger CHANGES = new AtomicInteger();

    /** A chunk was given a block entity or lost one. */
    public static void changed() {
        CHANGES.incrementAndGet();
    }

    /** Another number after every change. Chunks that come and go count as well only by what is put into them: a list is good for its tick. */
    public static int changes() {
        return CHANGES.get();
    }

    /** Those of every loaded chunk, as they are now: what is done with them may put others there. On the level's own thread. */
    public static List<BlockEntity> in(Level level) {
        List<BlockEntity> out = new ArrayList<>();
        ChunkWalk.forEach(level, chunk -> out.addAll(chunk.getBlockEntities().values()));
        return out;
    }

    /** The same of the chunks in the rectangle (inclusive corners). */
    public static List<BlockEntity> in(Level level, int minX, int minZ, int maxX, int maxZ) {
        if (minX > maxX || minZ > maxZ) return List.of();
        List<BlockEntity> out = new ArrayList<>();
        if ((maxX - (long) minX + 1) * (maxZ - (long) minZ + 1) > 1024) {
            ChunkWalk.forEach(level, chunk -> {
                var at = chunk.getPos();
                if (at.x >= minX && at.x <= maxX && at.z >= minZ && at.z <= maxZ) out.addAll(chunk.getBlockEntities().values());
            });
            return out;
        }
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                // never waits for a chunk
                var there = level instanceof ServerLevel server ? server.getChunkSource().getChunkNow(x, z) : level.getChunk(x, z, ChunkStatus.FULL, false);
                if (there instanceof LevelChunk chunk) out.addAll(chunk.getBlockEntities().values());
            }
        }
        return out;
    }

    private static final int TICKS = 100;
    private final Map<BlockEntity, Long> without = new MapMaker().weakKeys().makeMap();

    /** Whether the version had no tile entity for it a moment ago. */
    public boolean skips(BlockEntity be) {
        Long until = without.get(be);
        if (until == null) return false;
        if (be.getLevel() != null && be.getLevel().getGameTime() < until) return true;
        without.remove(be);
        return false;
    }

    /** The version has no tile entity for it. */
    public void note(BlockEntity be) {
        if (be.getLevel() != null) without.put(be, be.getLevel().getGameTime() + TICKS);
    }
}
