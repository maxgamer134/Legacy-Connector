package legacyconnector.v1_20_1.net.minecraftforge.event.entity.player;

import java.io.File;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Forge 1.20.1's {@code PlayerEvent.LoadFromFile}. Forge posted it for every player its storage was asked for, also one without a file (read in 1.16.5 and
 * 1.20.1, {@code PlayerDataStorage.load}); NeoForge posts its own only for one who has a file, and its mods rely on that. So the old mods have this one.
 */
public class PlayerEvent$LoadFromFile extends PlayerEvent {
    private final File playerDirectory;
    private final String playerUUID;

    public PlayerEvent$LoadFromFile(Player player, File originDirectory, String playerUUID) {
        super(player);
        this.playerDirectory = originDirectory;
        this.playerUUID = playerUUID;
    }

    /** The recommended file for a mod's own data. */
    public File getPlayerFile(String suffix) {
        if ("dat".equals(suffix)) throw new IllegalArgumentException("The suffix 'dat' is reserved");
        return new File(this.getPlayerDirectory(), this.getPlayerUUID() + "." + suffix);
    }

    public File getPlayerDirectory() {
        return playerDirectory;
    }

    public String getPlayerUUID() {
        return playerUUID;
    }
}
