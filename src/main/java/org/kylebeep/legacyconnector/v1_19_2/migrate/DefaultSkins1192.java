package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.UUID;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;

/**
 * The two default skins of Minecraft 1.16 to 1.19.2 ({@code DefaultPlayerSkin.STEVE_SKIN_LOCATION}, {@code ALEX_SKIN_LOCATION}, {@code isAlexDefault};
 * {@code forward/1.19.2}). 1.19.3 added seven more and moved the textures; Steve and Alex are the wide Steve and the slim Alex of the new set.
 */
public final class DefaultSkins1192 {
    private DefaultSkins1192() {}

    private static final Identifier STEVE = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final Identifier ALEX = Identifier.withDefaultNamespace("textures/entity/player/slim/alex.png");

    /** {@code DefaultPlayerSkin.STEVE_SKIN_LOCATION}. */
    public static Identifier steve() {
        return STEVE;
    }

    /** {@code DefaultPlayerSkin.ALEX_SKIN_LOCATION}. */
    public static Identifier alex() {
        return ALEX;
    }

    /** {@code DefaultPlayerSkin.isAlexDefault(uuid)}: whether the player of this id gets a slim default skin (the model the game draws for it). */
    public static boolean isAlexDefault(UUID uuid) {
        return DefaultPlayerSkin.get(uuid).model() == PlayerSkin.Model.SLIM;
    }
}
