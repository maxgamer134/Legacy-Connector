package legacyconnector.v1_12_2.net.minecraft.client.resources;

import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** The skins players without their own get: the game's default skin for the UUID (the same one the game draws). */
public class DefaultPlayerSkin {
    private static final ResourceLocation TEXTURE_STEVE = new ResourceLocation("textures/entity/steve.png");
    private static final ResourceLocation TEXTURE_ALEX = new ResourceLocation("textures/entity/alex.png");

    /** Whether the game's default skin for the UUID has slim arms (1.12.2 went by the UUID's hash; the game has more than two skins now). */
    private static boolean isSlimSkin(UUID id) {
        return net.minecraft.client.resources.DefaultPlayerSkin.get(id).model() == net.minecraft.world.entity.player.PlayerSkin.Model.SLIM;
    }

    private static ResourceLocation legacy(net.minecraft.resources.Identifier id) {
        return new ResourceLocation(id.getNamespace(), id.getPath());
    }

    public static ResourceLocation getDefaultSkinLegacy() {
        return TEXTURE_STEVE;
    }

    public static ResourceLocation getDefaultSkin(UUID id) {
        return legacy(net.minecraft.client.resources.DefaultPlayerSkin.get(id).body().texturePath());
    }

    /** "slim" or "default". */
    public static String getSkinType(UUID id) {
        return isSlimSkin(id) ? "slim" : "default";
    }
}
