package org.kylebeep.legacyconnector.fabric.v1_19_2;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

/** {@code ClientSpriteRegistryCallback.Registry}. */
public class LegacySpriteRegistry {
    private final Map<Identifier, TextureAtlasSprite> sprites;
    private final Consumer<Identifier> names;

    public LegacySpriteRegistry(Map<Identifier, TextureAtlasSprite> sprites, Consumer<Identifier> names) {
        this.sprites = sprites;
        this.names = names;
    }

    public void register(Identifier name) {
        names.accept(name);
    }

    /** A sprite object of the mod: 1.21.1's atlas makes its sprites itself, so the texture of that name is stitched in its place. */
    public void register(TextureAtlasSprite sprite) {
        sprites.put(sprite.contents().name(), sprite);
        names.accept(sprite.contents().name());
    }
}
