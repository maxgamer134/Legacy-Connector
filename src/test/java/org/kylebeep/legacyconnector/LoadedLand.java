package org.kylebeep.legacyconnector;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** A level of {@link BlocksLevel#withServer} whose one chunk is a loaded one, so it is met in a walk over the loaded chunks. */
public final class LoadedLand {
    private LoadedLand() {}

    public static LevelChunk of(BlocksLevel level, BlockEntity... tiles) throws ReflectiveOperationException {
        Allocated.set(level, net.minecraft.world.level.Level.class, "thread", Thread.currentThread());
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        LevelChunk chunk = level.getChunkSource().getChunkNow(0, 0);
        var holder = Allocated.of(ChunkHolder.class);
        Allocated.set(holder, ChunkHolder.class, "tickingChunkFuture", CompletableFuture.completedFuture(ChunkResult.of(chunk)));
        var holders = new Long2ObjectLinkedOpenHashMap<ChunkHolder>();
        holders.put(0L, holder);
        var map = Allocated.of(ChunkMap.class);
        Allocated.set(map, ChunkMap.class, "visibleChunkMap", holders);
        Allocated.set(level.getChunkSource(), ServerChunkCache.class, "chunkMap", map);
        for (BlockEntity tile : tiles) put(level, tile);
        return chunk;
    }

    public static void put(BlocksLevel level, BlockEntity tile) {
        tile.setLevel(level);
        level.getChunkSource().getChunkNow(0, 0).getBlockEntities().put(tile.getBlockPos(), tile);
        org.kylebeep.legacyconnector.core.GameTiles.changed(); // the mixin that says so is not applied here
    }
}
