package legacyconnector.v1_7_10.net.minecraft.world.storage;

import java.io.File;

public interface ISaveHandler {
    void checkSessionLock();

    void flush();

    /** The saved info of the world (level.dat); null for a world that was never saved, and for a mod's own handler that has none. */
    default WorldInfo loadWorldInfo() {
        return null;
    }

    File getWorldDirectory();

    /** Saves the world's level data (the save handler of a mod's own detached world stores nothing). */
    default void saveWorldInfo(WorldInfo info) {
    }

    /** Saves the level data with the single player's own; a handler that keeps no player saves the level data. */
    default void saveWorldInfoWithPlayer(WorldInfo info, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound player) {
        saveWorldInfo(info);
    }

    /** The chunk loader of a dimension's folder (the game's own handler: Anvil region files, which mods read to find that folder); none otherwise. */
    default legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.IChunkLoader getChunkLoader(legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider) {
        return null;
    }

    File getMapFileFromName(String name);

    String getWorldDirectoryName();

    /** The players' data store; a save handler without players (a mod's fake world) has none. */
    default IPlayerFileData getSaveHandler() {
        return null;
    }
}
