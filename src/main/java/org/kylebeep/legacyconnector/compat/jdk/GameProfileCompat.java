package org.kylebeep.legacyconnector.compat.jdk;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.Util;

/**
 * Arguments of legacy {@code new GameProfile(id, name)}: authlib 1.5 (Minecraft 1.7.10) accepted a null id or name,
 * which mods used for fake players. A missing id becomes the offline-mode id of the name (stable across restarts),
 * a missing name an empty one.
 */
public final class GameProfileCompat {
    private GameProfileCompat() {}

    public static UUID id(UUID id, String name) {
        if (id != null) return id;
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + (name == null ? "" : name)).getBytes(StandardCharsets.UTF_8));
    }

    public static String name(String name) {
        return name == null ? "" : name;
    }

    /** A profile the old game itself made with a name and no id (login packet, a head's owner): the game's nil id stands for "none", see {@link #getId}. */
    public static GameProfile named(String name) {
        return new GameProfile(Util.NIL_UUID, name(name));
    }

    /**
     * {@code profile.getId()} in a legacy mod: null for a profile without an id, as the old authlib answered. Only the game's own nil id object says so
     * ({@link #named}, a head's owner known by name); a mod's {@code new UUID(0, 0)} is an id like any other.
     */
    public static UUID getId(GameProfile profile) {
        UUID id = profile.getId();
        return id == Util.NIL_UUID ? null : id;
    }
}
