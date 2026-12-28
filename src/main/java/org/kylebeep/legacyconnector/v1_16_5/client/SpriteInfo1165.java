package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.Identifier;

/**
 * 1.16's {@code TextureAtlasSprite.Info} (gone since 1.19.3, where {@code SpriteContents} took its place): a sprite's name, frame size and animation
 * section, as an atlas read them before stitching. 1.16 mods build one for their own sprites and atlases, read it from a sprite
 * ({@link Sprites1165#info}) and register it with a {@link Stitcher}, which takes it as an entry like 1.16's did.
 */
public class SpriteInfo1165 implements Stitcher.Entry {
    private final Identifier name;
    // 1.16's fields were private and final; mods that read them opened them with an access transformer ("public-f"), which
    // names vanilla's class and so cannot reach this stand-in: open as such a transformer leaves them
    public int width;
    public int height;
    public AnimationMetadataSection metadata;

    public SpriteInfo1165(Identifier name, int width, int height, AnimationMetadataSection metadata) {
        this.name = name;
        this.width = width;
        this.height = height;
        this.metadata = metadata == null ? AnimationMetadataSection.EMPTY : metadata;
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

    /** The animation section the sprite was read with ({@link AnimationMetadataSection#EMPTY} for a still one). */
    public AnimationMetadataSection metadata() {
        return metadata;
    }

    @Override
    public String toString() {
        return "SpriteInfo1165{" + name + ", " + width + "x" + height + "}";
    }
}
