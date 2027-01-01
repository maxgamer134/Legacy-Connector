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
        return holder(level, cx, cz) != null || level.getServer().isSameThread() && dropped(level, cx, cz) != null;
    }

    /** The holder of a chunk the game has dropped and not saved yet. On the server thread. */
    private static ChunkHolder dropped(ServerLevel level, int cx, int cz) {
        return level.getChunkSource().chunkMap instanceof org.kylebeep.legacyconnector.mixin.ChunkMapDroppedChunksAccess map
                ? map.legacyconnector$droppedChunks().get(ChunkPos.asLong(cx, cz)) : null;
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

    /**
     * A chunk that is not ready any more and still whole in memory, else null. The game stops handing out a chunk as soon as nobody needs it fully loaded,
     * but keeps it as it is, beside a player's land for as long as the player stays there, and posts its unload event only when it lets go of it. Needed again
     * before that it goes on as the same chunk, with the same tile entities, and no load event. The old games had a chunk in their table from the one event
     * to the other, so for reads it is there. Nothing is loaded or waited for. Only on the server thread, which also lets go of chunks.
     */
    public static LevelChunk kept(ServerLevel level, int cx, int cz) {
        if (!level.getServer().isSameThread()) return null;
        var holder = holder(level, cx, cz);
        if (holder == null) holder = dropped(level, cx, cz); // it waits for its save there, and comes back as the same chunk when it is needed before that
        // (the game takes the mark off right before the unload event)
        return holder != null && holder.getLatestChunk() instanceof LevelChunk chunk && chunk.loaded ? chunk : null;
    }

    /**
     * A finished chunk of the disk whose data the mods have been told of and that is not in the world yet, else null. The old games put a chunk into the world
     * in the same call that read it. Only for the tick callbacks of old mods ({@link LegacyTickTurns}), whose late generators set to work on it without
     * asking whether it is loaded; the questions about that still say no. Its block entities are not made yet. One that was saved half finished is none.
     */
    public static LevelChunk told(ServerLevel level, int cx, int cz) {
        if (!LegacyTickTurns.running() || !level.getServer().isSameThread()) return null;
        var holder = holder(level, cx, cz);
        return holder != null && holder.getLatestChunk() instanceof net.minecraft.world.level.chunk.ImposterProtoChunk read ? read.getWrapped() : null;
    }

    /** What a read of blocks and heights finds in a chunk that is not ready: {@link #kept} or {@link #told}, else null. */
    public static LevelChunk atHand(ServerLevel level, int cx, int cz) {
        var chunk = kept(level, cx, cz);
        return chunk != null ? chunk : told(level, cx, cz);
    }

    /** The chunk where the old games had one to read: ready, or {@link #kept}. */
    public static LevelChunk whole(ServerLevel level, int cx, int cz) {
        var chunk = now(level, cx, cz);
        return chunk != null ? chunk : kept(level, cx, cz);
    }
}
