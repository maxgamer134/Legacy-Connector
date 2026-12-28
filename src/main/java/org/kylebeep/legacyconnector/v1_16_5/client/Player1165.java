package org.kylebeep.legacyconnector.v1_16_5.client;

import com.google.common.collect.MapMaker;
import com.google.common.hash.Hashing;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.Input;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringUtil;

/**
 * The client player's members 1.16.5 mods use that changed (forward stage A1 rows of {@code forward/1.16.5/mc-calls.tsv}, section "client
 * player"): the movement input's tick, the skin location of a name and the skin textures of a tab list entry (capes a mod gives players).
 */
public final class Player1165 {
    private Player1165() {}

    // ------------------------------------------------------------------ Input.tick(sneaking)

    /**
     * {@code input.tick(sneaking)}: 1.19 passed the sneak speed in (an attribute since 1.21); 1.16's keyboard input slowed a sneaking player to 0.3,
     * the attribute's default.
     */
    public static void inputTick(Input input, boolean sneaking) {
        input.tick(sneaking, 0.3F);
    }

    // ------------------------------------------------------------------ AbstractClientPlayer.getSkinLocation(name)

    /** {@code AbstractClientPlayer.getSkinLocation(name)}: where 1.16 stored the downloaded skin of a player name (gone in 1.20.2: same formula). */
    public static Identifier getSkinLocation(String name) {
        return Identifier.withDefaultNamespace("skins/" + Hashing.sha1().hashUnencodedChars(StringUtil.stripColor(name)));
    }

    // ------------------------------------------------------------------ PlayerInfo.textureLocations

    private static final Map<PlayerInfo, EnumMap<MinecraftProfileTexture.Type, Identifier>> OVERRIDES = new MapMaker().weakKeys().makeMap();
    private static volatile Field skinLookup;

    /**
     * {@code playerInfo.textureLocations}: the entry's skin, cape and elytra textures by type. 1.20.2 made them one {@link PlayerSkin} behind a
     * supplier. The map answers the current textures; a texture put into it (a mod giving a player its cape) replaces that one from then on, as a
     * write into 1.16's map did.
     */
    public static Map<MinecraftProfileTexture.Type, Identifier> textureLocations(PlayerInfo info) {
        return new Textures(info);
    }

    private static final class Textures extends AbstractMap<MinecraftProfileTexture.Type, Identifier> {
        private final PlayerInfo info;

        Textures(PlayerInfo info) {
            this.info = info;
        }

        private EnumMap<MinecraftProfileTexture.Type, Identifier> current() {
            EnumMap<MinecraftProfileTexture.Type, Identifier> out = new EnumMap<>(MinecraftProfileTexture.Type.class);
            PlayerSkin skin = info.getSkin();
            if (skin.body().texturePath() != null) out.put(MinecraftProfileTexture.Type.SKIN, skin.body().texturePath());
            if (skin.capeTexture() != null) out.put(MinecraftProfileTexture.Type.CAPE, skin.capeTexture());
            if (skin.elytraTexture() != null) out.put(MinecraftProfileTexture.Type.ELYTRA, skin.elytraTexture());
            return out;
        }

        @Override
        public Set<Entry<MinecraftProfileTexture.Type, Identifier>> entrySet() {
            return current().entrySet();
        }

        @Override
        public Identifier get(Object key) {
            return current().get(key);
        }

        @Override
        public Identifier put(MinecraftProfileTexture.Type type, Identifier texture) {
            Identifier old = get(type);
            override(info, type, texture);
            return old;
        }
    }

    @SuppressWarnings("unchecked")
    private static void override(PlayerInfo info, MinecraftProfileTexture.Type type, Identifier texture) {
        if (info == null || type == null) return;
        EnumMap<MinecraftProfileTexture.Type, Identifier> own = OVERRIDES.get(info);
        if (own == null) {
            try {
                Field f = skinLookup;
                if (f == null) {
                    f = PlayerInfo.class.getDeclaredField("skinLookup");
                    f.setAccessible(true);
                    skinLookup = f;
                }
                Supplier<PlayerSkin> original = (Supplier<PlayerSkin>) f.get(info);
                EnumMap<MinecraftProfileTexture.Type, Identifier> map = new EnumMap<>(MinecraftProfileTexture.Type.class);
                f.set(info, (Supplier<PlayerSkin>) () -> withOverrides(original.get(), map));
                OVERRIDES.put(info, map);
                own = map;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return; // the entry keeps its own textures
            }
        }
        synchronized (own) {
            own.put(type, texture);
        }
    }

    static PlayerSkin withOverrides(PlayerSkin skin, EnumMap<MinecraftProfileTexture.Type, Identifier> own) {
        synchronized (own) {
            if (own.isEmpty()) return skin;
            return new PlayerSkin(own.getOrDefault(MinecraftProfileTexture.Type.SKIN, skin.body().texturePath()), skin.textureUrl(),
                    own.getOrDefault(MinecraftProfileTexture.Type.CAPE, skin.capeTexture()),
                    own.getOrDefault(MinecraftProfileTexture.Type.ELYTRA, skin.elytraTexture()), skin.model(), skin.secure());
        }
    }
}
