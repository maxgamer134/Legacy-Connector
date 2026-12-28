package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;

/**
 * 1.16's {@code TextureAtlasSprite.InterpolationData} (an inner class of the sprite; 1.19.3 moved it into {@code SpriteContents} with another
 * constructor and upload): the blended frame an animation with {@code "interpolate": true} uploaded between two frames, one image per mip level.
 * 1.16 mods that draw their own animated sprites subclass it (Fusion's connected and random textures) and override {@link #uploadInterpolatedFrame}
 * and {@link #getPixel}, and keep it in the sprite's {@code interpolationData} field ({@link Sprites1165#interpolationData}).
 *
 * <p>The defaults are 1.16.5's: the frame shown now and the next one of the sprite's animation, each pixel's colour channels mixed by how far the
 * current frame has run ({@code 1 - subFrame / frameTime}), alpha from the current frame, uploaded to the sprite's place through its contents. The
 * frames are read from the sprite's contents (1.16: its {@code mainImage}); the frame and tick within it are the sprite's 1.16 {@code frame} and
 * {@code subFrame} ({@link Sprites1165#frame}, {@link Sprites1165#subFrame}).
 */
public class InterpolationData1165 implements AutoCloseable {
    /** The sprite this belongs to (1.16: the outer instance). */
    protected final TextureAtlasSprite sprite;
    /** 1.16's {@code activeFrame}: the blended frame, one image per mip level, at frame size. */
    public final NativeImage[] activeFrame;

    /** 1.16's {@code new InterpolationData(info, mipLevels)} of the sprite (the outer instance first, as the inner class took it). */
    public InterpolationData1165(TextureAtlasSprite sprite, SpriteInfo1165 info, int mipLevels) {
        this.sprite = sprite;
        this.activeFrame = new NativeImage[mipLevels + 1];
        for (int level = 0; level < activeFrame.length; level++) {
            activeFrame[level] = new NativeImage(Math.max(1, info.width() >> level), Math.max(1, info.height() >> level), false);
        }
    }

    /** 1.16's {@code uploadInterpolatedFrame()}: the current frame mixed with the next, uploaded to the sprite's place. */
    public void uploadInterpolatedFrame() {
        if (blend()) Sprites1165.upload(sprite, 0, 0, activeFrame);
    }

    /** The blend into {@link #activeFrame}; false when the current and next frame are the same (1.16 uploaded nothing then). */
    boolean blend() {
        SpriteContents contents = sprite.contents();
        Frames frames = Frames.of(contents);
        if (frames.count() == 0) return false;
        int frame = Sprites1165.frame(sprite);
        int frameTime = Math.max(1, frames.time(frame));
        double ratio = 1.0D - (double) Sprites1165.subFrame(sprite) / (double) frameTime;
        int current = frames.index(frame);
        int next = frames.index((frame + 1) % frames.count());
        if (current == next || next < 0 || next >= frames.unique(contents)) return false;
        for (int level = 0; level < activeFrame.length; level++) {
            int width = contents.width() >> level;
            int height = contents.height() >> level;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int a = getPixel(current, level, x, y);
                    int b = getPixel(next, level, x, y);
                    int red = mix(ratio, a >> 16 & 255, b >> 16 & 255);
                    int green = mix(ratio, a >> 8 & 255, b >> 8 & 255);
                    int blue = mix(ratio, a & 255, b & 255);
                    activeFrame[level].setPixelABGR(x, y, a & 0xFF000000 | red << 16 | green << 8 | blue);
                }
            }
        }
        return true;
    }

    /** 1.16's {@code getPixel(frameIndex, mipLevel, x, y)}: the pixel of that frame of the sprite's image at that mip level. */
    protected int getPixel(int frameIndex, int mipLevel, int x, int y) {
        SpriteContents contents = sprite.contents();
        int perRow = Math.max(1, contents.getOriginalImage().getWidth() / contents.width());
        int frameX = frameIndex % perRow * contents.width();
        int frameY = frameIndex / perRow * contents.height();
        return contents.byMipLevel[mipLevel].getPixelABGR(x + (frameX >> mipLevel), y + (frameY >> mipLevel));
    }

    /** 1.16's {@code mix(ratio, a, b)}. */
    protected int mix(double ratio, int a, int b) {
        return (int) (ratio * a + (1.0D - ratio) * b);
    }

    @Override
    public void close() {
        for (NativeImage image : activeFrame) {
            if (image != null) image.close();
        }
    }

    /** The animation's frames in order (index in the image, ticks shown), as 1.16's metadata answered them. */
    record Frames(List<int[]> list, int defaultTime) {
        static Frames of(SpriteContents contents) {
            AnimationMetadataSection animation = contents.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
            List<int[]> list = new ArrayList<>();
            animation.forEachFrame((index, time) -> list.add(new int[] {index, time}));
            if (list.isEmpty()) {
                int unique = unique(contents.getOriginalImage().getWidth(), contents.getOriginalImage().getHeight(), contents.width(), contents.height());
                for (int i = 0; i < unique; i++) list.add(new int[] {i, animation.defaultFrameTime()});
            }
            return new Frames(list, animation.defaultFrameTime());
        }

        static int unique(int imageWidth, int imageHeight, int width, int height) {
            return Math.max(1, imageWidth / Math.max(1, width)) * Math.max(1, imageHeight / Math.max(1, height));
        }

        int unique(SpriteContents contents) {
            return unique(contents.getOriginalImage().getWidth(), contents.getOriginalImage().getHeight(), contents.width(), contents.height());
        }

        int count() {
            return list.size();
        }

        int index(int frame) {
            return frame >= 0 && frame < list.size() ? list.get(frame)[0] : -1;
        }

        int time(int frame) {
            return frame >= 0 && frame < list.size() ? list.get(frame)[1] : defaultTime;
        }
    }
}
