package legacyconnector.v1_12_2.net.minecraft.world.storage;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/** The saved data of players ({@code playerdata/<uuid>.dat} of the world). */
public interface IPlayerFileData {
    void writePlayerData(EntityPlayer player);

    /** Loads the player's saved data into the player; the data, or null when there is none. */
    NBTTagCompound readPlayerData(EntityPlayer player);

    /** The ids (UUIDs) of the players with saved data. */
    String[] getAvailablePlayerDat();

    /** The running server's player data, read and written like the modern server does. */
    static IPlayerFileData mcc$server() {
        return PlayerFiles.INSTANCE;
    }

    final class PlayerFiles implements IPlayerFileData {
        static final PlayerFiles INSTANCE = new PlayerFiles();

        private PlayerFiles() {
        }

        private static java.io.File dir() {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            return server == null ? null : server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).toFile();
        }

        @Override
        public void writePlayerData(EntityPlayer player) {
            SaveHandler.mcc$write(player);
        }

        @Override
        public NBTTagCompound readPlayerData(EntityPlayer player) {
            return SaveHandler.mcc$read(player);
        }

        @Override
        public String[] getAvailablePlayerDat() {
            java.io.File dir = dir();
            String[] files = dir == null ? null : dir.list((d, name) -> name.endsWith(".dat"));
            if (files == null) return new String[0];
            for (int i = 0; i < files.length; i++) files[i] = files[i].substring(0, files[i].length() - 4);
            return files;
        }
    }
}
