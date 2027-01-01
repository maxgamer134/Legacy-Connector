package org.kylebeep.legacyconnector.v1_20_1;

import java.io.File;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.PlayerEvent$LoadFromFile;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Forge's {@code PlayerEvent.LoadFromFile} for mods up to 1.20.1: every player, once, after the player's own file was read (or was found missing). */
public final class PlayerFileEvents1201 {
    private PlayerFileEvents1201() {}

    static void onLoad(PlayerEvent.LoadFromFile e) {
        loadFromFile(e.getEntity(), e.getPlayerDirectory(), e.getPlayerUUID());
    }

    /** Also called for a player without a file, for whom NeoForge posts nothing. */
    public static void loadFromFile(Player player, File directory, String uuid) {
        NeoForge.EVENT_BUS.post(new PlayerEvent$LoadFromFile(player, directory, uuid));
    }
}
