package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.textures.SpriteContentsConstructor;
import org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAtlasPoints1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAtlasSprite1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySpriteInfo1192;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.sugar.Local;

/**
 * Puts back 1.20.1's {@code SpriteLoader.loadSprite(location, resource)} (mixin-targets.tsv E row), the static method that read one texture of an
 * atlas, for legacy mixins into it (a mod that reads its own texture metadata after the frame size is computed and builds the sprite itself). 1.21.1
 * reads sprites in the lambda of {@code SpriteResourceLoader.create}, which has no stable name and other locals. The copy has 1.20.1's locals in
 * their order (animation section, image, frame size from {@code calculateFrameSize}); the metadata sections the atlas asks for and NeoForge's sprite
 * constructor come from the atlas load that runs it.
 * <p>
 * Atlases read sprites through the copy only when a legacy mod's mixin was applied to the sprite loader ({@link LegacyMixinPlugin#LEGACY_SPRITE_LOADER});
 * otherwise 1.21.1's loader runs unchanged.
 * <p>
 * When a legacy mixin applied to the atlas itself ({@link LegacyMixinPlugin#LEGACY_TEXTURE_ATLAS}), the loader also goes through 1.19.2's atlas points
 * that {@code TextureAtlasLegacy1192Mixin} puts back: each texture's frame size is the one 1.19.2's per-texture step queued (mixins there set a texture
 * type's frame layout), and the stitched sprites are what 1.19.2's {@code getLoadedSprites} answers (mixins there put their own sprite classes in the
 * list; such a sprite takes the place of the one it replaced, {@link LegacyAtlasSprite1192#adopt}).
 */
@Mixin(value = SpriteLoader.class, priority = 100)
public abstract class SpriteLoaderLegacy1201Mixin {
    @Unique
    private static final boolean LC$LEGACY = Boolean.getBoolean(LegacyMixinPlugin.LEGACY_SPRITE_LOADER);
    @Unique
    private static final Logger LC$LOGGER = LogUtils.getLogger();

    /** The atlas this loader stitches (1.19.2's points are on it), when it was made for one. */
    @Unique
    @Nullable
    private TextureAtlas lc$atlas;

    @Inject(method = "create(Lnet/minecraft/client/renderer/texture/TextureAtlas;)Lnet/minecraft/client/renderer/texture/SpriteLoader;", at = @At("RETURN"),
            require = 0)
    private static void lc$rememberAtlas(TextureAtlas atlas, CallbackInfoReturnable<SpriteLoader> cir) {
        if (Boolean.getBoolean(LegacyMixinPlugin.LEGACY_TEXTURE_ATLAS)) ((SpriteLoaderLegacy1201Mixin) (Object) cir.getReturnValue()).lc$atlas = atlas;
    }

    /** 1.19.2's atlas points, when a legacy mixin applied to the atlas this loader stitches. */
    @Unique
    @Nullable
    private LegacyAtlasPoints1192 lc$legacyAtlas() {
        return lc$atlas instanceof LegacyAtlasPoints1192 points ? points : null;
    }

    @Unique
    private static final java.util.concurrent.atomic.AtomicBoolean LC$FAILED_ATLAS_STEP = new java.util.concurrent.atomic.AtomicBoolean();

    /**
     * The sprite being read on this thread: {metadata the atlas asks for (ResourceMetadata), the constructor it was given, 1.19.2's atlas points or null,
     * the resource manager the atlas loads from}.
     */
    @Unique
    private static final ThreadLocal<Object[]> LC$SPRITE = new ThreadLocal<>();

    @WrapOperation(method = "loadAndStitch(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/resources/Identifier;ILjava/util/concurrent/Executor;Ljava/util/Collection;)Ljava/util/concurrent/CompletableFuture;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;create(Ljava/util/Collection;)Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;"),
            require = 0)
    private SpriteResourceLoader lc$legacyLoader(Collection<MetadataSectionSerializer<?>> sections, Operation<SpriteResourceLoader> original,
            @Local(argsOnly = true) ResourceManager resourceManager) {
        LegacyAtlasPoints1192 atlas = lc$legacyAtlas();
        if (!LC$LEGACY && atlas == null) return original.call(sections);
        return (location, resource, constructor) -> {
            ResourceMetadata metadata;
            try {
                metadata = resource.metadata().copySections(sections);
            } catch (Exception exception) {
                LC$LOGGER.error("Unable to parse metadata from {}", location, exception);
                return null;
            }
            Object[] outer = LC$SPRITE.get();
            LC$SPRITE.set(new Object[] {metadata, constructor, atlas, resourceManager});
            try {
                return loadSprite(location, resource);
            } finally {
                if (outer == null) LC$SPRITE.remove();
                else LC$SPRITE.set(outer);
            }
        };
    }

    /** 1.20.1 {@code loadSprite(location, resource)}: see the class comment. */
    @Nullable
    private static SpriteContents loadSprite(Identifier location, Resource resource) {
        AnimationMetadataSection animationmetadatasection = lc$animation(location, resource);
        if (animationmetadatasection == null) return null;
        NativeImage nativeimage = lc$image(location, resource);
        if (nativeimage == null) return null;
        FrameSize framesize = animationmetadatasection.calculateFrameSize(nativeimage.getWidth(), nativeimage.getHeight());
        framesize = lc$legacyFrameSize(location, resource, framesize, nativeimage);
        if (framesize == null) {
            nativeimage.close();
            return null;
        }
        if (Mth.isMultipleOf(nativeimage.getWidth(), framesize.width()) && Mth.isMultipleOf(nativeimage.getHeight(), framesize.height()))
            return lc$create(location, framesize, nativeimage);
        LC$LOGGER.error("Image {} size {},{} is not multiple of frame size {},{}", location, nativeimage.getWidth(), nativeimage.getHeight(),
                framesize.width(), framesize.height());
        nativeimage.close();
        return null;
    }

    /**
     * The frame size 1.19.2's per-texture step queued for the texture (legacy mixins there set a texture type's frame layout), when the atlas has
     * legacy mixins; null when 1.19.2 skipped the texture.
     */
    @Unique
    @Nullable
    private static FrameSize lc$legacyFrameSize(Identifier location, Resource resource, FrameSize framesize, NativeImage image) {
        Object[] sprite = LC$SPRITE.get();
        if (sprite == null || !(sprite[2] instanceof LegacyAtlasPoints1192 atlas)) return framesize;
        LegacySpriteInfo1192 info;
        try {
            info = atlas.legacyconnector$spriteInfo(location, resource, sprite.length > 3 ? (ResourceManager) sprite[3] : null);
        } catch (RuntimeException | LinkageError e) {
            // a legacy mixin on the atlas step failed: the texture keeps 1.21.1's frame size, and the reload goes on (it would roll back every pack)
            if (LC$FAILED_ATLAS_STEP.compareAndSet(false, true)) {
                LC$LOGGER.error("A legacy mixin on the atlas's per-texture step failed on {}; such textures keep their own frame size (logged once)", location, e);
            }
            return framesize;
        }
        // a size of -1: pieces a mod queued take the texture's place (LegacyAtlasPoints1192.legacyconnector$entries); its image, which may fit no frame size, is
        // read whole
        return info == null ? null : info.width <= 0 || info.height <= 0 ? new FrameSize(image.getWidth(), image.getHeight()) : new FrameSize(info.width, info.height);
    }

    /**
     * The stitched sprites, through 1.19.2's {@code getLoadedSprites} when the atlas has legacy mixins: a sprite a mixin put in another's place in the
     * list replaces it (under the replaced sprite's name).
     */
    @WrapOperation(method = "stitch(Ljava/util/List;ILjava/util/concurrent/Executor;)Lnet/minecraft/client/renderer/texture/SpriteLoader$Preparations;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/SpriteLoader;getStitchedSprites(Lnet/minecraft/client/renderer/texture/Stitcher;II)Ljava/util/Map;"),
            require = 0)
    private Map<Identifier, TextureAtlasSprite> lc$loadedSprites(SpriteLoader self, Stitcher<SpriteContents> stitcher, int width, int height,
            Operation<Map<Identifier, TextureAtlasSprite>> original, @Local(argsOnly = true) int mipLevel) {
        Map<Identifier, TextureAtlasSprite> stitched = original.call(self, stitcher, width, height);
        LegacyAtlasPoints1192 atlas = lc$legacyAtlas();
        if (atlas == null) return stitched;
        List<TextureAtlasSprite> before = new ArrayList<>(stitched.values());
        List<TextureAtlasSprite> after = atlas.legacyconnector$loadedSprites(new ArrayList<>(before), stitcher, width, height, mipLevel);
        if (after == null || after.size() != before.size()) return stitched;
        Map<Identifier, TextureAtlasSprite> out = new HashMap<>(stitched);
        for (int i = 0; i < before.size(); i++) {
            TextureAtlasSprite was = before.get(i), now = after.get(i);
            if (now == null || now == was) continue;
            if (now instanceof LegacyAtlasSprite1192 legacy) legacy.adopt(was);
            out.put(was.contents().name(), now);
            // a sprite with contents of its own (a 1.16 sprite class): the atlas keeps only the map's sprites' contents, so the replaced ones close here
            if (now.contents() != was.contents()) was.contents().close();
        }
        return out;
    }

    /** The entries the atlas stitches: 1.16's per-texture step may have queued pieces of a texture in its place ({@link LegacyAtlasPoints1192#legacyconnector$entries}). */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "stitch(Ljava/util/List;ILjava/util/concurrent/Executor;)Lnet/minecraft/client/renderer/texture/SpriteLoader$Preparations;",
            at = @At("HEAD"), argsOnly = true, require = 0)
    private List<SpriteContents> lc$legacyEntries(List<SpriteContents> contents) {
        LegacyAtlasPoints1192 atlas = lc$legacyAtlas();
        return atlas == null ? contents : atlas.legacyconnector$entries(contents);
    }

    /** The sprite's metadata: the sections the atlas asks for, or the animation section alone (a legacy call outside an atlas load). */
    @Unique
    private static ResourceMetadata lc$metadata(Resource resource) throws IOException {
        Object[] sprite = LC$SPRITE.get();
        return sprite != null ? (ResourceMetadata) sprite[0] : resource.metadata().copySections(SpriteLoader.DEFAULT_METADATA_SECTIONS);
    }

    @Unique
    @Nullable
    private static AnimationMetadataSection lc$animation(Identifier location, Resource resource) {
        try {
            return lc$metadata(resource).getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
        } catch (Exception exception) {
            LC$LOGGER.error("Unable to parse metadata from {}", location, exception);
            return null;
        }
    }

    @Unique
    @Nullable
    private static NativeImage lc$image(Identifier location, Resource resource) {
        try (InputStream inputstream = resource.open()) {
            return NativeImage.read(inputstream);
        } catch (IOException ioexception) {
            LC$LOGGER.error("Using missing texture, unable to load {}", location, ioexception);
            return null;
        }
    }

    /** The sprite, made by the atlas load's constructor (NeoForge's custom sprite contents), as 1.21.1 makes it. */
    @Unique
    @Nullable
    private static SpriteContents lc$create(Identifier location, FrameSize framesize, NativeImage nativeimage) {
        Object[] sprite = LC$SPRITE.get();
        try {
            ResourceMetadata metadata = sprite != null ? (ResourceMetadata) sprite[0] : ResourceMetadata.EMPTY;
            SpriteContentsConstructor constructor = sprite != null ? (SpriteContentsConstructor) sprite[1] : SpriteContents::new;
            return constructor.create(location, framesize, nativeimage, metadata);
        } catch (RuntimeException e) {
            nativeimage.close();
            throw e;
        }
    }
}
