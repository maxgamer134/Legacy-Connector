package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.Identifier;

/**
 * Minecraft 1.19.2's {@code TextureAtlasSprite.Info} (the name, frame size and animation of a texture an atlas loads), which 1.19.3 folded into
 * {@code SpriteContents}. A Forge 1.19.2 sprite loader is handed one and passes it to the sprite it builds ({@code LegacyAtlasSprite1192}). It is
 * a stitcher entry, as 1.19.2's info was what the stitcher placed: a mod that stitches its own atlas registers it ({@link Atlases1192}). Not final, as in
 * 1.18.2 and 1.19.2: mods extend it to carry what their sprites need through the stitching.
 */
public class LegacySpriteInfo1192 implements net.minecraft.client.renderer.texture.Stitcher.Entry {
    private final Identifier name;
    /** The frame size: 1.19.2's fields, which mods' mixins into the atlas loading set (a texture type's own frame layout). */
    public int width;
    public int height;

    public LegacySpriteInfo1192(Identifier name, int width, int height, AnimationMetadataSection metadata) {
        this.name = name;
        this.width = width;
        this.height = height;
    }

    @Override
    public Identifier name() {
        return name;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }
}
