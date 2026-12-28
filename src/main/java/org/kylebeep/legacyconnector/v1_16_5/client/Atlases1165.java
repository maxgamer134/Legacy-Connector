package org.kylebeep.legacyconnector.v1_16_5.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.Identifier;

/**
 * A 1.16 mod's own texture atlas (session mc1165-render, round 10): it stitched its sprites itself with 1.16's stitcher and atlas API
 * ({@code Stitcher.registerSprite(info)}, {@code gatherSprites(loader)}, {@code MissingTextureSprite.newInstance(...)}, {@code new SheetData(...)},
 * {@code AtlasTexture.reload(sheetData)}). 1.19.3 moved stitching to {@link SpriteLoader}; the members here do the 1.16 steps with the current
 * stitcher and atlas: the info is a stitcher entry, the sheet data is the loader's preparations, and reloading the atlas uploads them.
 */
public final class Atlases1165 {
    private Atlases1165() {}

    /** 1.16's {@code Stitcher.registerSprite(info)}: the info is the stitcher's entry. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerSprite(Stitcher stitcher, SpriteInfo1165 info) {
        stitcher.registerSprite(info);
    }

    /** 1.16's {@code Stitcher.gatherSprites(loader)}: each placed info with the size the stitcher reached and its place. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void gatherSprites(Stitcher stitcher, SpriteLoader1165 loader) {
        int width = stitcher.getWidth();
        int height = stitcher.getHeight();
        stitcher.gatherSprites((entry, x, y) -> loader.load((SpriteInfo1165) entry, width, height, x, y));
    }

    /** 1.16's {@code MissingTextureSprite.getSpriteInfo()}: one info for the missing sprite (mods compare it by identity). */
    private static final SpriteInfo1165 MISSING_INFO = new SpriteInfo1165(MissingTextureAtlasSprite.getLocation(), 16, 16, AnimationMetadataSection.EMPTY);

    public static SpriteInfo1165 missingInfo() {
        return MISSING_INFO;
    }

    /** 1.16's {@code MissingTextureSprite.newInstance(atlas, mipLevels, atlasWidth, atlasHeight, x, y)}: the missing sprite placed in that atlas. */
    public static TextureAtlasSprite missingSprite(TextureAtlas atlas, int mipLevels, int atlasWidth, int atlasHeight, int x, int y) {
        SpriteContents contents = MissingTextureAtlasSprite.create();
        if (mipLevels > 0) contents.increaseMipLevel(mipLevels);
        return new TextureAtlasSprite(atlas.location(), contents, atlasWidth, atlasHeight, x, y) {};
    }

    /** 1.16's sheet data held the stitched sprites as a list; the preparations keep them by name. */
    public static Map<Identifier, TextureAtlasSprite> regions(List<TextureAtlasSprite> sprites) {
        Map<Identifier, TextureAtlasSprite> regions = new LinkedHashMap<>();
        for (TextureAtlasSprite sprite : sprites) regions.put(sprite.contents().name(), sprite);
        return regions;
    }

    /** ... and name the missing sprite among them (1.16 stitched it with the rest). */
    public static TextureAtlasSprite missingOf(List<TextureAtlasSprite> sprites) {
        for (TextureAtlasSprite sprite : sprites) if (MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name())) return sprite;
        return sprites.isEmpty() ? null : sprites.get(0);
    }

    /** ... whose images are read already (1.16 read them while stitching). */
    public static CompletableFuture<Void> ready() {
        return CompletableFuture.completedFuture(null);
    }

    /** 1.16's {@code AtlasTexture.reload(sheetData)}: the atlas takes the stitched sprites and uploads them. */
    public static void reload(TextureAtlas atlas, SpriteLoader.Preparations preparations) {
        atlas.upload(preparations);
    }

    /**
     * Forge 36's {@code TextureAtlasSprite.getDependencies()}: the textures a custom sprite needs loaded first. Forge 36's default was none; a sprite class
     * that declares it is asked.
     */
    @SuppressWarnings("unchecked")
    public static Collection<Identifier> getDependencies(TextureAtlasSprite sprite) {
        MethodHandle own = OWN_DEPENDENCIES.get(sprite.getClass());
        if (own == null) return List.of();
        try {
            return (Collection<Identifier>) own.invoke(sprite);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** {@code super.getDependencies()}: Forge 36's default, none. */
    public static Collection<Identifier> baseGetDependencies(TextureAtlasSprite sprite) {
        return List.of();
    }

    private static final ClassValue<MethodHandle> OWN_DEPENDENCIES = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(Class<?> c) {
            for (Class<?> k = c; k != null && k != TextureAtlasSprite.class && k != Object.class; k = k.getSuperclass()) {
                try {
                    Method m = k.getDeclaredMethod("getDependencies");
                    if (Modifier.isStatic(m.getModifiers()) || !Collection.class.isAssignableFrom(m.getReturnType())) continue;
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
    };
}
