package org.kylebeep.legacyconnector.core;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.mixin.PlayerDisplayNameAccess;

/** The parts of a player's name, which the modern game only gives as one. */
public final class PlayerNames {
    private PlayerNames() {}

    /** The name in a profile, never null: a player drawn without a profile, or with one that has no name, is called "". Old mods compare and measure the name unasked. */
    public static String of(GameProfile profile) {
        String name = profile == null ? null : profile.getName();
        return name == null ? "" : name;
    }

    /** The profile of a player known only by name, as an offline server makes it; no name counts as the empty one, which a profile accepts. */
    public static GameProfile offline(String name) {
        String known = name == null ? "" : name;
        return new GameProfile(UUIDUtil.createOfflinePlayerUUID(known), known);
    }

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
