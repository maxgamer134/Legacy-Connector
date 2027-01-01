package org.embeddedt.embeddium.api.render.texture;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Stand-in for Embeddium's class of this name (1.0.15): static there, an instance in Sodium. */
public class SpriteUtil {
    public static int marked;

    public static void markSpriteActive(TextureAtlasSprite sprite) {
        marked++;
    }
}
