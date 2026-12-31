package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProgressListener;

/** One world saved because a mod asks for it, as the old game's {@code WorldServer.saveAllChunks} did. */
public final class LevelSaves {
    private LevelSaves() {}

    /**
     * Saves the level and the world's own file: the old game wrote level.dat (rules, border, time, the host's player) with each world, 1.21.1 only when
     * the whole server is saved. Nothing is saved or said while saving is switched off ("save-off").
     *
     * @param everything also the chunks today's save passes over ({@link UnchangedChunkSaves#beforeFullSave})
     */
    public static void save(ServerLevel level, ProgressListener progress, boolean flush, boolean everything) {
        if (level.noSave) return;
        if (everything) UnchangedChunkSaves.beforeFullSave(level);
        level.save(progress, flush, false);
        var server = level.getServer();
        if (server == null) return;
        var data = server.getWorldData();
        data.overworldData().setWorldBorder(server.overworld().getWorldBorder().createSettings());
        data.setCustomBossEvents(server.getCustomBossEvents().save(server.registryAccess()));
        RuntimeLevels.storage(server).saveDataTag(server.registryAccess(), data, server.getPlayerList().getSingleplayerData());
    }
}
