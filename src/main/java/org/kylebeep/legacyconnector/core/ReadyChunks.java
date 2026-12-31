package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * The chunk of a server level that is fully loaded right now, read without waiting and from any thread. Legacy world views read blocks
 * only from such chunks (an unready chunk would make the server thread wait on generation, see the 1.7.10 {@code World.mcc$chunkReady}).
 *
 * <p>Holders are looked up through the chunk cache ({@code ServerChunkCache.getVisibleChunkIfPresent}, made public by the access
 * transformer), never the chunk map directly: mods that store chunks elsewhere hook the cache. Sable / Create Aeronautics keep a ship's
 * blocks in plot chunks of their own, ~20 million blocks out, which the chunk map never holds, so every legacy read on a ship answered
 * air (RotaryCraft's placer took the clicked ship block for a replaceable one and put the machine in its place). A holder without a full
 * chunk is then asked of {@code getChunkNow}, which such mods hook too and which never waits (off the server thread it answers null for
 * the level's own chunks).
 */
public final class ReadyChunks {
    private ReadyChunks() {}

    /** The chunk's holder (its loading state) as the chunk cache answers it, or null when the chunk is not loaded at all. */
    public static ChunkHolder holder(ServerLevel level, int cx, int cz) {
        return level.getChunkSource().getVisibleChunkIfPresent(ChunkPos.asLong(cx, cz));
    }

    /**
     * Whether the game holds anything of the chunk: finished, in the making, read from its save only as far as new land beside it needs, or dropped and not
     * saved yet. The old games had a chunk in their table from the moment it was read or made until the step that saved it, so what a mod keeps for a chunk
     * belongs to it all that time and is saved with it. Not whether the chunk can be read, which {@link #ready} says. Dropped chunks are the server thread's own.
     */
    public static boolean inMemory(ServerLevel level, int cx, int cz) {
        if (holder(level, cx, cz) != null) return true;
        return level.getServer().isSameThread() && level.getChunkSource().chunkMap instanceof org.kylebeep.legacyconnector.mixin.ChunkMapDroppedChunksAccess map
                && map.legacyconnector$droppedChunks().containsKey(ChunkPos.asLong(cx, cz));
    }

    public static LevelChunk now(ServerLevel level, int cx, int cz) {
        var holder = holder(level, cx, cz);
        if (holder != null && holder.getChunkIfPresent(ChunkStatus.FULL) instanceof LevelChunk chunk) return chunk;
        try {
            return level.getChunkSource().getChunkNow(cx, cz);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static boolean ready(ServerLevel level, int cx, int cz) {
        return now(level, cx, cz) != null;
    }
}
