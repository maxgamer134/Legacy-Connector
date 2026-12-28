package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * {@code TextureAtlasSprite.InterpolationData} of 1.17 to 1.19.2 (an inner class of the sprite; 1.19.3's in {@code SpriteContents} is final and takes other
 * arguments): the blended frame an animation with {@code "interpolate": true} uploaded between two frames, one image per mip level. A mod's sprite class
 * extends it for its own frame layout ({@code OldSprite1192Pass}). The methods are 1.18.2's and 1.19.2's (the same bodies); a mip level smaller than one
 * pixel keeps one pixel, where the old constructor asked for an empty image.
 */
public class LegacyInterpolationData1192 implements AutoCloseable {
    private final TextureAtlasSprite sprite;
    public final NativeImage[] activeFrame;

    /** 1.19.2's {@code sprite.new InterpolationData(info, mipLevel)}. */
    public LegacyInterpolationData1192(TextureAtlasSprite sprite, LegacySpriteInfo1192 info, int mipLevel) {
        this.sprite = sprite;
        this.activeFrame = new NativeImage[mipLevel + 1];
        for (int i = 0; i < activeFrame.length; i++) {
            activeFrame[i] = new NativeImage(Math.max(1, info.width >> i), Math.max(1, info.height >> i), false);
        }
    }

    protected void uploadInterpolatedFrame(SpriteContents.AnimatedTexture animation) {
        int frame = LegacyAnimatedTexture1192.frame(animation);
        SpriteContents.FrameInfo info = animation.frames.get(frame);
        double ratio = 1.0 - LegacyAnimatedTexture1192.subFrame(animation) / (double) info.time;
        int current = info.index;
        int next = animation.frames.get((frame + 1) % animation.frames.size()).index;
        if (current == next) return;
        for (int level = 0; level < activeFrame.length; level++) {
            int width = sprite.contents().width() >> level;
            int height = sprite.contents().height() >> level;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int a = getPixel(animation, current, level, x, y);
                    int b = getPixel(animation, next, level, x, y);
                    int blue = mix(ratio, a >> 16 & 255, b >> 16 & 255);
                    int green = mix(ratio, a >> 8 & 255, b >> 8 & 255);
                    int red = mix(ratio, a & 255, b & 255);
                    activeFrame[level].setPixelABGR(x, y, a & 0xFF000000 | blue << 16 | green << 8 | red);
                }
            }
        }
        if (sprite instanceof LegacyAtlasSprite1192 legacy) legacy.upload(0, 0, activeFrame);
        else sprite.contents().upload(sprite.getX(), sprite.getY(), 0, 0, activeFrame);
    }

    /** The pixel of that frame of the sprite's image at that mip level. */
    protected int getPixel(SpriteContents.AnimatedTexture animation, int frame, int level, int x, int y) {
        int column = 0, row = frame;
        if (animation instanceof LegacyAnimatedTexture1192 own) {
            column = own.getFrameX(frame);
            row = own.getFrameY(frame);
        }
        return LegacyAtlasSprite1192.mainImage(sprite)[level].getPixelABGR(x + (column * sprite.contents().width() >> level),
                y + (row * sprite.contents().height() >> level));
    }

    protected int mix(double ratio, int a, int b) {
        return (int) (ratio * a + (1.0 - ratio) * b);
    }

    @Override
    public void close() {
        for (NativeImage image : activeFrame) if (image != null) image.close();
    }
}
