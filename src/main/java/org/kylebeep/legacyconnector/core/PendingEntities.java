package org.kylebeep.legacyconnector.core;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** In the old games a chunk's entities came with the chunk; now they are read a few ticks later. Old code that acts on "nobody is there" waits for them. */
public final class PendingEntities {
    private PendingEntities() {}

    /** Whether a loaded chunk around the block position still waits for its entities. A chunk that is not loaded had none in the old games either. */
    public static boolean around(ServerLevel level, int x, int z, int radius) {
        for (int cx = SectionPos.blockToSectionCoord(x - radius); cx <= SectionPos.blockToSectionCoord(x + radius); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(z - radius); cz <= SectionPos.blockToSectionCoord(z + radius); cz++) {
                if (level.hasChunk(cx, cz) && !level.areEntitiesLoaded(ChunkPos.pack(cx, cz))) return true;
            }
        }
        return false;
    }
}
