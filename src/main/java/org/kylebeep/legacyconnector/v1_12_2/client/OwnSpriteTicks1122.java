package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.resources.Identifier;

/**
 * Sprites of the block atlas whose class redraws them itself each tick ({@code TextureAtlasSprite.updateAnimation}): a finder that points somewhere, a
 * picture swapped while the game runs. The game plays a sprite's frames one after the other, so it leaves such a sprite alone and the class is asked
 * after the game's own animations, with the atlas bound, as 1.12.2 did.
 */
public final class OwnSpriteTicks1122 {
    private OwnSpriteTicks1122() {}

    private static final Set<Identifier> NAMES = ConcurrentHashMap.newKeySet();
    private static final ClassValue<Boolean> OWN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != TextureAtlasSprite.class; c = c.getSuperclass()) {
                try {
                    c.getDeclaredMethod("updateAnimation");
                    return true;
                } catch (NoSuchMethodException | LinkageError ignored) {
                    // not here
                }
            }
            return false;
        }
    };

    public static boolean own(TextureAtlasSprite sprite) {
        return OWN.get(sprite.getClass());
    }

    /** A sprite object was registered under its name, in place of any other. */
    public static void registered(TextureAtlasSprite sprite) {
        Identifier name = Sprites1122.modernName(sprite.getIconName());
        if (own(sprite)) NAMES.add(name);
        else NAMES.remove(name);
    }

    /** The sprites are registered anew for another atlas. */
    public static void clear() {
        NAMES.clear();
    }

    /** Whether the game must not animate this sprite of the block atlas. */
    public static boolean ownsTicks(Identifier atlas, Identifier sprite) {
        return !NAMES.isEmpty() && NAMES.contains(sprite) && net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(atlas);
    }

    /** After the game's own animations of an atlas; {@code mipLevel}: how many smaller pictures it holds of each sprite. */
    public static void tick(net.minecraft.client.renderer.texture.TextureAtlas atlas, int mipLevel) {
        if (NAMES.isEmpty() || !net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(atlas.location())) return;
        TextureMap map = TextureMap.mcc$blocks();
        map.mcc$ownMipmaps(mipLevel);
        map.updateAnimations();
    }
}
