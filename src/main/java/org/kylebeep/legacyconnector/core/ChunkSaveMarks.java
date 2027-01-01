package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Legacy "this chunk changed, save it" calls (1.12.2 {@code World.markChunkDirty}, 1.7.10 {@code markTileEntityChunkModified}). The old games
 * marked the chunk only when it was loaded and never loaded or waited for one. Modern {@code Level.blockEntityChanged} asks the server for the
 * chunk when a ticket holds it at full status, and on the server thread that waits until the chunk is generated: a mod marking a chunk that is
 * still queued (Thaumcraft 6's aura tick marks the chunks of its aura cells) stopped the server behind the whole generation queue until the
 * watchdog ended it. Here only a chunk that is already loaded is marked; a call from another thread is handed to the server thread.
 */
public final class ChunkSaveMarks {
    private ChunkSaveMarks() {}

    public static void markIfLoaded(Level level, BlockPos pos) {
        if (level == null || pos == null) return;
        if (level instanceof ServerLevel server && !server.getServer().isSameThread()) {
            BlockPos at = pos.immutable();
            server.getServer().execute(() -> mark(server, at));
            return;
        }
        mark(level, pos);
    }

    /**
     * After {@code Level.blockEntityChanged}, which passes over a chunk the game does not hand out any more. Old mods may still have a block entity of one that
     * is on its way out (a chest): when the game had already saved the chunk before they put something in, nothing told it to save it once more.
     */
    public static void changed(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return;
        LevelChunk chunk = ReadyChunks.kept(server, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk != null) chunk.setUnsaved(true);
    }

    /**
     * Whether {@code Level.blockEntityChanged} goes on to mark the chunk; {@code there} is the game's own answer. It is also yes for a chunk that is only
     * read yet: taking that one would load it and wait, and it is marked when the mod's callback is over ({@link LateWrites}).
     */
    public static boolean there(Level level, BlockPos pos, boolean there) {
        if (!there) changed(level, pos);
        return there && !LateWrites.changed(level, pos);
    }

    private static void mark(Level level, BlockPos pos) {
        if (LateWrites.changed(level, pos)) return; // only read yet: marked when the mod's callback is over
        // also one that is on its way out: it is saved when it goes, if it is marked
        LevelChunk chunk = level instanceof ServerLevel server ? ReadyChunks.whole(server, pos.getX() >> 4, pos.getZ() >> 4)
                : level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk != null) chunk.setUnsaved(true);
    }
}
