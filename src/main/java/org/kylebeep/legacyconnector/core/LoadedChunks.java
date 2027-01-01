package org.kylebeep.legacyconnector.core;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Whether a chunk that an old mod keeps a view of is still in its world: what the flag on 1.7.10's and 1.12.2's own chunk objects said. */
public final class LoadedChunks {
    private LoadedChunks() {}

    /** Client levels that ended, marked after the old mods heard of it; weak, so a level is not kept. */
    private static final Set<Level> ENDED = Collections.newSetFromMap(new WeakHashMap<>());

    /** A client level was unloaded: none of its chunks counts as loaded any more. */
    public static void ended(Level level) {
        synchronized (ENDED) {
            ENDED.add(level);
        }
    }

    public static boolean loaded(Level level, ChunkAccess access) {
        if (access == null) return false;
        ChunkPos pos = access.getPos();
        if (level != null && level.isClientSide()) {
            synchronized (ENDED) {
                if (ENDED.contains(level)) return false;
            }
            // Client cache slots can be replaced without a Forge ChunkEvent.Unload.
            return level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.EMPTY, false) == access;
        }
        ChunkAccess chunk = access instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : access;
        // the server marks a chunk unloaded before its unload event and save: mods free what they keep per chunk then
        if (chunk instanceof LevelChunk full && full.loaded) return true;
        // Mods ask late (the Betweenlands at the end of the tick) or when the chunk is saved, and drop what they keep for the chunk on "no". By then the
        // game may have read the chunk again, and one that is still generated, or not needed by a player yet, was loaded to the old games too.
        return level instanceof ServerLevel server && inMemory(server, pos.x, pos.z);
    }

    /** Whether the game keeps this chunk, at whatever stage, and is not about to drop it. */
    private static boolean inMemory(ServerLevel level, int x, int z) {
        var holder = level.getChunkSource().getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
        return holder != null && ChunkLevel.isLoaded(holder.getTicketLevel());
    }

    /**
     * The block entity at the position when its chunk is there; the chunk is neither loaded nor waited for. The clients of 1.7.10 and 1.12.2 left a tile
     * entity's packet alone when they did not have its chunk. The server asks for them here, for players in other dimensions too.
     */
    public static net.minecraft.world.level.block.entity.BlockEntity blockEntity(Level level, net.minecraft.core.BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null ? null : level.getBlockEntity(pos);
    }
}
