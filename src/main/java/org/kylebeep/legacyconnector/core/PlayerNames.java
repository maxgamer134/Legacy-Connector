package org.kylebeep.legacyconnector.core;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.mixin.PlayerDisplayNameAccess;

/** The parts of a player's name, which the modern game only gives as one. */
public final class PlayerNames {
    private PlayerNames() {}

    /** The name as NameFormat handlers left it: without the team's parts, the prefixes and the suffixes. */
    public static Component shown(Player player) {
        if (!((Object) player instanceof PlayerDisplayNameAccess access)) return player.getName();
        if (access.legacyconnector$displayname() == null) player.refreshDisplayName();
        Component name = access.legacyconnector$displayname();
        return name == null ? player.getName() : name;
    }

    /** The prefixes and suffixes mods put around the name (Forge 1.12 and newer), as one old string with the name. */
    public static String around(Player player, String name) {
        StringBuilder out = new StringBuilder();
        for (Component prefix : player.getPrefixes()) out.append(LegacyText.of(prefix));
        out.append(name);
        for (Component suffix : player.getSuffixes()) out.append(LegacyText.of(suffix));
        return out.toString();
    }
}
