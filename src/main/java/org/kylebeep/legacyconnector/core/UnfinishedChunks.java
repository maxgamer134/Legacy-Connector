package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.event.level.ChunkDataEvent;

/**
 * The game saves a chunk before all its generation steps are done. Up to 1.12.2 a chunk was in the world as soon as its land was made and was decorated when
 * its neighbours were there; both kinds were saved and read with the two data events, no matter whether they were decorated. So a chunk goes to the mods from
 * the step on that ends its land.
 *
 * <p>What went out at the save comes back at the read, and only that ({@link #told}): a save made by an earlier build, or before the mod was there, holds
 * chunks the mods never saw. Without a note of its own a mod decorates a chunk later, and the steps that follow would do it as well.
 */
public final class UnfinishedChunks {
    private static final String TOLD = "legacyconnector:unfinished_";

    private static final java.util.List<java.util.function.BiConsumer<ServerLevel, ChunkAccess>> LEFT = new java.util.concurrent.CopyOnWriteArrayList<>();

    private UnfinishedChunks() {}

    /** {@code tell} hears of every chunk the game lets go of, on the server thread: of one that was in the world after its unload event. */
    public static void whenLeft(java.util.function.BiConsumer<ServerLevel, ChunkAccess> tell) {
        LEFT.add(tell);
    }

    /**
     * The game lets go of a chunk. Up to 1.12.2 every chunk had its unload event then, decorated or not; the game posts one only for a chunk that was in the
     * world. An unfinished chunk has its level as the measure of its height.
     */
    public static void left(ChunkAccess chunk) {
        beforeSave(chunk);
        var level = chunk instanceof LevelChunk whole ? whole.getLevel() : chunk.levelHeightAccessor;
        if (level instanceof ServerLevel server) for (var tell : LEFT) tell.accept(server, chunk);
    }

    /** The game is about to save a chunk it lets go of. Up to 1.12.2 it did so with every chunk, whether it was changed or not. */
    public static void beforeSave(ChunkAccess chunk) {
        UnchangedChunkSaves.leaving(chunk);
    }

    /** Whether the old games had this chunk already. The generator of a 1.7.10 or 1.12.2 mod makes the caves with the land, the game's in a step of their own. */
    public static boolean made(ChunkAccess chunk, boolean modsLand) {
        return chunk instanceof LevelChunk || chunk.getPersistedStatus().isOrAfter(modsLand ? ChunkStatus.NOISE : ChunkStatus.CARVERS);
    }

    /** After the mods of this version put their data into the saving event of the chunk. */
    public static void told(ChunkDataEvent.Save e, String version) {
        if (!(e.getChunk() instanceof LevelChunk)) e.getData().putBoolean(TOLD + version, true);
    }

    /** Whether the mods of this version were given the chunk when it was saved. */
    public static boolean wasTold(ChunkDataEvent.Load e, String version) {
        return e.getData().getBoolean(TOLD + version);
    }

    /** Whether somebody wrote into the saved chunk what the game does not. */
    public static boolean hasMore(ChunkDataEvent.Load e) {
        for (String key : e.getData().getAllKeys()) if (!OldChunkFormat.TODAYS.contains(key) && !key.startsWith("legacyconnector:")) return true;
        return false;
    }

    /**
     * The level of a chunk that was read from the disk. The event itself knows it for a finished chunk only: it asks the chunk, and an unfinished one has no level.
     * {@code ChunkSerializer.read} makes that one with the level as its measure of height.
     */
    public static Level level(ChunkDataEvent.Load e) {
        if (e.getLevel() instanceof Level level) return level;
        return e.getChunk().levelHeightAccessor instanceof ServerLevel level ? level : null;
    }
}
