package org.kylebeep.legacyconnector.core;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The land of a world whose server has stopped. Mods keep objects of a world past its end (a queue of cables to look at on the next server tick), and the
 * next world of the session asks the old one for a block. The old game read it from the level without waiting. The modern level hands the question to the
 * thread of its own server, which has ended: nobody answers, and the thread that asks, the server of the world now open, waits for ever.
 */
public final class StoppedWorldLand {
    private StoppedWorldLand() {}

    /** Whether nobody is left to answer for a level that belongs to {@code owner}. */
    public static boolean nobodyAnswers(Thread owner) {
        return owner != null && owner.getState() == Thread.State.TERMINATED;
    }

    /** What stands there now: nothing. Null when the caller takes no chunk for an answer. */
    public static LevelChunk at(Level level, int x, int z, boolean load) {
        if (!load) return null;
        return new EmptyLevelChunk(level, new ChunkPos(x, z), level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS));
    }
}
