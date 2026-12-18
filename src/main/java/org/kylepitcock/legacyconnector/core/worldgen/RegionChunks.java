package org.kylepitcock.legacyconnector.core.worldgen;

import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Whether a generation region can serve a chunk without throwing.
 *
 * <p>{@code WorldGenRegion.hasChunk} only checks the distance from the region's center. {@code getChunk} also needs the neighbour to have
 * reached the status the current step depends on, and when it has not, it builds a full crash report before it throws. A crash report reads
 * the machine's hardware (on Linux it starts {@code lspci} and {@code lshw}), which takes from a fraction of a second to several seconds. A
 * legacy generator that read such a neighbour on every attempt held the server thread for seconds at a time. This check matches the one
 * {@code getChunk} makes, so callers treat such a chunk as not loaded, the way legacy generators saw a chunk that did not exist yet.
 */
public final class RegionChunks {
    private RegionChunks() {}

    /** True when {@code level.getChunk(cx, cz)} returns a chunk instead of throwing; for a level that is not a generation region, its {@code hasChunk}. */
    public static boolean readable(net.minecraft.world.level.LevelReader level, int cx, int cz) {
        if (level == null) return false;
        if (!(level instanceof WorldGenRegion region)) return level.hasChunk(cx, cz);
        if (!region.hasChunk(cx, cz)) return false;
        try {
            int distance = region.getCenter().getChessboardDistance(cx, cz);
            var dependencies = region.generatingStep.directDependencies();
            if (distance >= dependencies.size()) return false;
            ChunkStatus required = dependencies.get(distance);
            if (required == null) return false;
            GenerationChunkHolder holder = region.cache.get(cx, cz);
            return holder != null && holder.getChunkIfPresentUnchecked(required) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
