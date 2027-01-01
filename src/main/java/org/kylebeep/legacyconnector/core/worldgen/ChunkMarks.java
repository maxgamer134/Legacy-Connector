package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * What the layer notes about a chunk while it generates, kept on the chunk itself ({@code mixin.ChunkAccessMarksMixin}). A chunk's status says the same only some
 * time after. These were weak sets of chunks before: ZGC frees nothing that is only weakly held before a full collection, so every generated chunk stayed in memory
 * until then, and one lock was taken for each question.
 */
public interface ChunkMarks {
    boolean legacyconnector$decorated();

    void legacyconnector$setDecorated();

    boolean legacyconnector$populated();

    void legacyconnector$setPopulated();

    boolean legacyconnector$populating();

    void legacyconnector$setPopulating(boolean now);

    /** Whether this run of the game placed the chunk's features. */
    static boolean decorated(ChunkAccess chunk) {
        return chunk instanceof ChunkMarks marks && marks.legacyconnector$decorated();
    }

    static void setDecorated(ChunkAccess chunk) {
        ((ChunkMarks) chunk).legacyconnector$setDecorated();
    }

    /** Whether this run of the game populated the chunk in the old games' order ({@link PopulationOrder}). */
    static boolean populated(ChunkAccess chunk) {
        return chunk instanceof ChunkMarks marks && marks.legacyconnector$populated();
    }

    static void setPopulated(ChunkAccess chunk) {
        ((ChunkMarks) chunk).legacyconnector$setPopulated();
    }

    /** Whether the generators that waited for the chunk ({@link LatePopulation}) are about to run or at work. */
    static boolean populating(ChunkAccess chunk) {
        return chunk instanceof ChunkMarks marks && marks.legacyconnector$populating();
    }

    static void setPopulating(ChunkAccess chunk, boolean now) {
        ((ChunkMarks) chunk).legacyconnector$setPopulating(now);
    }
}
