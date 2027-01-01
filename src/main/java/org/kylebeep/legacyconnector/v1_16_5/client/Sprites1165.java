package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.AbstractList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.ResourceMetadata;

/**
 * 1.16's own sprites (session mc1165-render, round 10): a 1.16 mod extends {@code TextureAtlasSprite} with the constructor
 * {@code (atlas, info, mipLevels, atlasWidth, atlasHeight, x, y, image)} and animates it by overriding {@code cycleFrames()} (and
 * {@code isAnimation()}), which 1.16's atlas called every tick for each animated sprite. 1.19.3 split the sprite into {@link SpriteContents} (the image,
 * its mip levels and animation) and the placed sprite, and an atlas ticks the {@code Ticker} each sprite makes. Here the old constructor makes the
 * contents from the {@link SpriteInfo1165} and the image, the old {@code info} field reads back from the contents, and a sprite class that still
 * overrides {@code cycleFrames()} is ticked through it ({@link #legacyTicker}, asked by the sprite's {@code createTicker}).
 */
public final class Sprites1165 {
    private Sprites1165() {}

    /** 1.16's sprite constructor took the atlas; 1.19.3's takes its location. */
    public static ResourceLocation atlasLocation(TextureAtlas atlas) {
        return atlas.location();
    }

    /**
     * The contents a 1.16 sprite was built from: the info's name and frame size, the image (all frames, as 1.16's), its animation section, and
     * {@code mipLevels} mip levels made from the image as 1.16's constructor did.
     */
    public static SpriteContents contents(SpriteInfo1165 info, int mipLevels, NativeImage image) {
        SpriteContents contents = new SpriteContents(info.name(), new FrameSize(info.width(), info.height()), image, metadata(info.metadata()));
        if (mipLevels > 0) contents.increaseMipLevel(mipLevels);
        return contents;
    }

    /** 1.16's {@code TextureAtlasSprite.info}: the sprite's name, frame size and animation section. */
    public static SpriteInfo1165 info(TextureAtlasSprite sprite) {
        SpriteContents contents = sprite.contents();
        AnimationMetadataSection animation = contents.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
        return new SpriteInfo1165(contents.name(), contents.width(), contents.height(), animation);
    }

    /** Resource metadata that holds only the animation section ({@link ResourceMetadata#EMPTY} for a still sprite). */
    static ResourceMetadata metadata(AnimationMetadataSection animation) {
        if (animation == null || animation == AnimationMetadataSection.EMPTY) return ResourceMetadata.EMPTY;
        return new ResourceMetadata() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Optional<T> getSection(MetadataSectionSerializer<T> serializer) {
                return serializer == AnimationMetadataSection.SERIALIZER ? Optional.of((T) animation) : Optional.empty();
            }
        };
    }

    // ---- the frame state a 1.16 sprite class kept in its super class

    /** 1.16's {@code TextureAtlasSprite.subFrame}: the tick within the current frame, which 1.16 sprite classes count for their own animation. */
    private static final java.util.Map<TextureAtlasSprite, int[]> SUB_FRAMES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static int subFrame(TextureAtlasSprite sprite) {
        int[] value = SUB_FRAMES.get(sprite);
        return value == null ? 0 : value[0];
    }

    public static void setSubFrame(TextureAtlasSprite sprite, int subFrame) {
        SUB_FRAMES.computeIfAbsent(sprite, s -> new int[1])[0] = subFrame;
    }

    /** 1.16's {@code TextureAtlasSprite.frame}: the index of the current frame in the animation, which 1.16 sprite classes count for their own animation. */
    private static final java.util.Map<TextureAtlasSprite, int[]> FRAMES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static int frame(TextureAtlasSprite sprite) {
        int[] value = FRAMES.get(sprite);
        return value == null ? 0 : value[0];
    }

    public static void setFrame(TextureAtlasSprite sprite, int frame) {
        FRAMES.computeIfAbsent(sprite, s -> new int[1])[0] = frame;
    }

    /** A sprite's 1.16 {@code interpolationData} (a field on the sprite, {@code LegacySpriteState1165Mixin}): the blend a 1.16 sprite class keeps. */
    public interface State {
        InterpolationData1165 legacyconnector$interpolationData();

        void legacyconnector$setInterpolationData(InterpolationData1165 data);
    }

    /** 1.16's {@code TextureAtlasSprite.interpolationData}. */
    public static InterpolationData1165 interpolationData(TextureAtlasSprite sprite) {
        return ((State) sprite).legacyconnector$interpolationData();
    }

    /** A write of 1.16's {@code interpolationData}; the images of the one it replaces are closed, as 1.16 closed them with the sprite. */
    public static void setInterpolationData(TextureAtlasSprite sprite, InterpolationData1165 data) {
        InterpolationData1165 before = interpolationData(sprite);
        ((State) sprite).legacyconnector$setInterpolationData(data);
        if (before != null && before != data) before.close();
    }

    /** The atlas is cleared (its sprites closed, 1.16: {@code sprite.close()} closed the blend too): the sprites' blend images are closed. */
    public static void closeInterpolationData(java.util.Collection<TextureAtlasSprite> sprites) {
        for (TextureAtlasSprite sprite : sprites) {
            if (sprite instanceof State) setInterpolationData(sprite, null);
        }
    }

    /** 1.16's {@code TextureAtlasSprite.upload(frameX, frameY, images)}: the frame at that place of the images, uploaded to the sprite's place. */
    public static void upload(TextureAtlasSprite sprite, int frameX, int frameY, NativeImage[] images) {
        sprite.contents().upload(sprite.getX(), sprite.getY(), frameX, frameY, images);
    }

    // ---- animation of a 1.16 sprite class

    /** A 1.16 sprite class's own animation: its {@code cycleFrames()} and (when it declares one) {@code isAnimation()}, or null. */
    record OwnAnimation(MethodHandle cycleFrames, MethodHandle isAnimation) {}

    private static final ClassValue<OwnAnimation> OWN = new ClassValue<>() {
        @Override
        protected OwnAnimation computeValue(Class<?> c) {
            MethodHandle cycle = declared(c, "cycleFrames", void.class);
            return cycle == null ? null : new OwnAnimation(cycle, declared(c, "isAnimation", boolean.class));
        }
    };

    /** The instance method {@code name()} a class below {@link TextureAtlasSprite} declares with that return type, or null. */
    private static MethodHandle declared(Class<?> c, String name, Class<?> returns) {
        for (Class<?> k = c; k != null && k != TextureAtlasSprite.class && k != Object.class; k = k.getSuperclass()) {
            try {
                Method m = k.getDeclaredMethod(name);
                if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() != returns) continue;
                m.setAccessible(true);
                return MethodHandles.lookup().unreflect(m);
            } catch (NoSuchMethodException ignored) {
                // not on this class
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * The ticker of a sprite: a 1.16 sprite class that overrides {@code cycleFrames()} is ticked through it while it says it animates (1.16's atlas asked
     * {@code isAnimation()}, by default whether the sprite had animation frames); every other sprite keeps the game's ticker.
     */
    public static TextureAtlasSprite.Ticker legacyTicker(TextureAtlasSprite sprite, TextureAtlasSprite.Ticker vanilla) {
        OwnAnimation own = OWN.get(sprite.getClass());
        if (own == null) return vanilla;
        boolean animates = own.isAnimation() != null ? (boolean) invoke(own.isAnimation(), sprite) : vanilla != null;
        return animates ? new LegacyTicker(sprite, own.cycleFrames(), vanilla) : vanilla;
    }

    /** A ticker that runs a 1.16 sprite's {@code cycleFrames()} (the atlas is bound, as 1.16's atlas did before calling it). */
    public record LegacyTicker(TextureAtlasSprite sprite, MethodHandle cycleFrames, TextureAtlasSprite.Ticker vanilla) implements TextureAtlasSprite.Ticker {
        @Override
        public void tickAndUpload() {
            invoke(cycleFrames, sprite);
        }

        @Override
        public void close() {
            if (vanilla != null) vanilla.close();
        }
    }

    /** The frames of an animation as its file lists them: index in the image and ticks shown. */
    private static List<int[]> frames(AnimationMetadataSection animation) {
        List<int[]> frames = new java.util.ArrayList<>();
        animation.forEachFrame((index, time) -> frames.add(new int[] {index, time}));
        return frames;
    }

    /** 1.16's {@code AnimationMetadataSection.getFrameCount()}. */
    public static int frameCount(AnimationMetadataSection animation) {
        return frames(animation).size();
    }

    /** 1.16's {@code AnimationMetadataSection.getFrameIndex(frame)}. */
    public static int frameIndex(AnimationMetadataSection animation, int frame) {
        return frames(animation).get(frame)[0];
    }

    /** 1.16's {@code AnimationMetadataSection.getFrameTime(frame)}: the frame's own time, else the animation's. */
    public static int frameTime(AnimationMetadataSection animation, int frame) {
        return frames(animation).get(frame)[1];
    }

    private static final ClassValue<Optional<MethodHandle>> OWN_IS_ANIMATION = new ClassValue<>() {
        @Override
        protected Optional<MethodHandle> computeValue(Class<?> c) {
            return Optional.ofNullable(declared(c, "isAnimation", boolean.class));
        }
    };

    /** 1.16's {@code sprite.isAnimation()}: the sprite's own override, else {@link #hasFrames}. */
    public static boolean isAnimation(TextureAtlasSprite sprite) {
        Optional<MethodHandle> own = OWN_IS_ANIMATION.get(sprite.getClass());
        return own.isPresent() ? (boolean) invoke(own.get(), sprite) : hasFrames(sprite);
    }

    /** 1.16's own answer to {@code isAnimation()}: more than one frame. */
    public static boolean hasFrames(TextureAtlasSprite sprite) {
        return InterpolationData1165.Frames.of(sprite.contents()).count() > 1;
    }

    /** 1.16's {@code sprite.cycleFrames()}: the sprite's own override, else {@link #nextTick}. */
    public static void cycleFrames(TextureAtlasSprite sprite) {
        OwnAnimation own = OWN.get(sprite.getClass());
        if (own != null) invoke(own.cycleFrames(), sprite);
        else nextTick(sprite);
    }

    /** 1.16's own {@code cycleFrames()}: one tick; the next frame is uploaded when the current one has run, a blend of the two before that. */
    public static void nextTick(TextureAtlasSprite sprite) {
        net.minecraft.client.renderer.texture.SpriteContents contents = sprite.contents();
        InterpolationData1165.Frames frames = InterpolationData1165.Frames.of(contents);
        int frame = frame(sprite), ticks = subFrame(sprite) + 1;
        setSubFrame(sprite, ticks);
        if (ticks >= frames.time(frame)) {
            int next = (frame + 1) % frames.count(), before = frames.index(frame), now = frames.index(next);
            setFrame(sprite, next);
            setSubFrame(sprite, 0);
            if (before != now && now >= 0 && now < frames.unique(contents)) {
                int perRow = Math.max(1, contents.getOriginalImage().getWidth() / contents.width());
                upload(sprite, now % perRow * contents.width(), now / perRow * contents.height(), contents.byMipLevel);
            }
        } else if (contents.metadata().getSection(AnimationMetadataSection.SERIALIZER).map(AnimationMetadataSection::isInterpolatedFrames).orElse(false)) {
            // 1.16 made the blend with the sprite; here a sprite that is stepped by hand gets it on its first step
            if (interpolationData(sprite) == null) setInterpolationData(sprite, new InterpolationData1165(sprite, info(sprite), contents.byMipLevel.length - 1));
            InterpolationData1165 blend = interpolationData(sprite);
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) blend.uploadInterpolatedFrame();
            else com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(blend::uploadInterpolatedFrame);
        }
    }

    /**
     * 1.16's {@code AtlasTexture.animatedTextures} (the sprites it ticked; 1.19.3: their tickers): a view a mod adds its own sprite to, which the atlas
     * then ticks through {@link #legacyTicker} (a sprite that does not animate by itself gets a ticker that cycles it anyway: the mod asked for it).
     */
    public static List<TextureAtlasSprite> animatedTextures(TextureAtlas atlas) {
        List<TextureAtlasSprite.Ticker> tickers = atlas.animatedTextures;
        return new AbstractList<>() {
            @Override
            public TextureAtlasSprite get(int index) {
                return tickers.get(index) instanceof LegacyTicker t ? t.sprite() : null;
            }

            @Override
            public int size() {
                return tickers.size();
            }

            @Override
            public void add(int index, TextureAtlasSprite sprite) {
                tickers.add(index, tickerOf(sprite));
            }

            @Override
            public TextureAtlasSprite set(int index, TextureAtlasSprite sprite) {
                TextureAtlasSprite before = get(index);
                tickers.set(index, tickerOf(sprite));
                return before;
            }

            @Override
            public TextureAtlasSprite remove(int index) {
                TextureAtlasSprite before = get(index);
                tickers.remove(index);
                return before;
            }
        };
    }

    private static TextureAtlasSprite.Ticker tickerOf(TextureAtlasSprite sprite) {
        OwnAnimation own = OWN.get(sprite.getClass());
        if (own != null) return new LegacyTicker(sprite, own.cycleFrames(), null);
        TextureAtlasSprite.Ticker ticker = sprite.createTicker();
        return ticker != null ? ticker : new TextureAtlasSprite.Ticker() {
            @Override
            public void tickAndUpload() {}

            @Override
            public void close() {}
        };
    }

    private static Object invoke(MethodHandle handle, Object receiver) {
        try {
            return handle.invoke(receiver);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /**
     * 1.16's {@code MipmapGenerator.generateMipLevels(image, mipLevels)}: the image and its smaller levels. 1.19.3 takes the levels made so far (the
     * image alone here) and returns the same array of {@code mipLevels + 1} images.
     */
    public static NativeImage[] generateMipLevels(NativeImage image, int mipLevels) {
        return MipmapGenerator.generateMipLevels(new NativeImage[] {image}, mipLevels);
    }

    /** 1.16's {@code ItemModelGenerator.processFrames(tint, layer, sprite)}: 1.19.3 reads the frames from the sprite's contents. */
    public static List<BlockElement> processFrames(ItemModelGenerator generator, int tintIndex, String layer, TextureAtlasSprite sprite) {
        return generator.processFrames(tintIndex, layer, sprite.contents());
    }
}
