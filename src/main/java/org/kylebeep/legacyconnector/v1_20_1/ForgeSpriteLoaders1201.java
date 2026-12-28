package org.kylebeep.legacyconnector.v1_20_1;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_20_1.net.minecraftforge.client.textures.ForgeTextureMetadata;
import legacyconnector.v1_20_1.net.minecraftforge.client.textures.ITextureAtlasSpriteLoader;
import legacyconnector.v1_20_1.net.minecraftforge.client.textures.TextureAtlasSpriteLoaderManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.client.textures.SpriteContentsConstructor;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAtlasSprite1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySpriteInfo1192;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.20.1's custom sprite loaders on NeoForge 1.21.1 (client only; hooked into {@code SpriteLoader} by {@code SpriteLoaderForgeLoader1201Mixin}).
 * Forge read the {@code forge} section of each texture's {@code .mcmeta} while an atlas loaded its sprites: a texture that names a registered loader got its
 * {@code SpriteContents} from {@code loader.loadContents(...)}, and when the atlas was stitched its sprite from {@code loader.makeSprite(...)}. Here the
 * atlas's resource loader is wrapped to do the first, and the stitched sprite map is passed through the second for the contents a legacy loader returned.
 * APPROXIMATION: Forge asked {@code makeSprite} of the loader named by the contents' own metadata; here it is the loader that made the contents (the same
 * loader whenever the mod passes the metadata it was given on, which is what loaders do). A loader that throws loses that texture (a plain sprite is loaded
 * instead) and is reported once.
 */
public final class ForgeSpriteLoaders1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SpriteLoaders");
    /** Contents made by a legacy loader, and that loader (identity keys: SpriteContents does not override equals). */
    private static final Map<SpriteContents, ITextureAtlasSpriteLoader> MADE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Integer> MIP = ThreadLocal.withInitial(() -> 0);
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    /** Contents of a Forge 1.19.2 loader's sprite, and that sprite (its {@code upload} writes the images). */
    private static final Map<SpriteContents, LegacyAtlasSprite1192> SPRITES_1192 = Collections.synchronizedMap(new WeakHashMap<>());

    private ForgeSpriteLoaders1201() {}

    /** The atlas's sprite resource loader, consulting legacy loaders for textures whose metadata names one; unchanged when no legacy loader exists. */
    public static SpriteResourceLoader wrap(SpriteResourceLoader base) {
        if (base == null || !TextureAtlasSpriteLoaderManager.mcc$any() && CLIENT_SETUP.isDone()) return base;
        return new SpriteResourceLoader() {
            @Override
            public SpriteContents loadSprite(Identifier location, Resource resource, SpriteContentsConstructor constructor) {
                ForgeTextureMetadata forge = forgeMetadata(location, resource);
                ITextureAtlasSpriteLoader loader = forge.getLoader();
                if (loader == null && !CLIENT_SETUP.isDone()) {
                    Identifier name = loaderName(resource);
                    if (name != null) {
                        // named a loader nobody has registered yet: Forge 36 mods register theirs in client setup, which 1.21.1 runs beside the
                        // first atlas load; asked at stitch, once setup is done (makeSprites)
                        return base.loadSprite(location, resource, (id, frameSize, image, metadata) -> {
                            SpriteContents contents = constructor.create(id, frameSize, image, metadata);
                            if (contents != null) LATE.put(contents, new Late(name, resource,
                                    metadata.getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY)));
                            return contents;
                        });
                    }
                }
                if (loader == null) return base.loadSprite(location, resource, constructor);
                return base.loadSprite(location, resource, (id, frameSize, image, metadata) -> {
                    AnimationMetadataSection animation = metadata.getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
                    SpriteContents made;
                    if (declares1165Load(loader)) {
                        // a Forge 36 loader builds the placed sprite: the texture is stitched as it is and the loader asked at stitch (makeSprites)
                        SpriteContents contents = constructor.create(id, frameSize, image, metadata);
                        if (contents != null) LOADERS_1165.put(contents, new Pending1165(loader, resource, animation));
                        return contents;
                    }
                    try {
                        LegacyAtlasSprite1192 sprite1192 = loadWith1192(loader, id, Minecraft.getInstance().getResourceManager(), resource, frameSize, image,
                                animation);
                        if (sprite1192 != null) {
                            SpriteContents contents = constructor.create(id, frameSize, image, metadata);
                            if (contents != null) SPRITES_1192.put(contents, sprite1192);
                            return contents;
                        }
                        made = loader.loadContents(id, resource, frameSize, image, animation, forge);
                    } catch (RuntimeException | LinkageError e) {
                        failed(id, loader, e);
                        return constructor.create(id, frameSize, image, metadata);
                    }
                    if (made != null) MADE.put(made, loader);
                    return made;
                });
            }
        };
    }

    /** Whether a mod's sprite loader made the sprite, or still has to: it knows the sprite by these contents and their size. */
    public static boolean hasLoader(SpriteContents contents) {
        return MADE.containsKey(contents) || SPRITES_1192.containsKey(contents) || LOADERS_1165.containsKey(contents) || LATE.containsKey(contents);
    }

    /**
     * Done once the mods' client setup ran (the mixin on NeoForge's {@code ClientModLoader}). Forge 36 mods register their sprite loaders there; 1.16
     * loaded every model before it stitched an atlas, so their textures found them, while 1.21.1 stitches beside the setup.
     */
    private static final java.util.concurrent.CompletableFuture<Void> CLIENT_SETUP = new java.util.concurrent.CompletableFuture<>();
    /** How long a stitch waits for the client setup before it gives up on a loader nobody registered. */
    private static final long SETUP_WAIT_SECONDS = 120;

    /** The mods' client setup ran: loaders registered from now on are known before textures load. */
    public static void clientSetupDone() {
        CLIENT_SETUP.complete(null);
    }

    /** A texture that named a loader nobody had registered while it loaded: the name, and what a Forge 36 {@code load} needs besides its place. */
    private record Late(Identifier name, Resource resource, AnimationMetadataSection animation) {}

    private static final Map<SpriteContents, Late> LATE = Collections.synchronizedMap(new WeakHashMap<>());

    private static Identifier loaderName(Resource resource) {
        try {
            return ForgeTextureMetadata.mcc$loaderName(resource);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The loader a late texture named, once the client setup is done (null when it never registered: the texture stays a plain sprite). */
    private static ITextureAtlasSpriteLoader lateLoader(Late late) {
        try {
            CLIENT_SETUP.get(SETUP_WAIT_SECONDS, java.util.concurrent.TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            if (FAILED.add("setup-wait")) LOG.warn("The client setup did not finish within {} s of an atlas stitch; textures naming a sprite loader not registered yet stay plain", SETUP_WAIT_SECONDS);
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.util.concurrent.ExecutionException e) {
            return null;
        }
        return TextureAtlasSpriteLoaderManager.get(late.name());
    }

    /** A Forge 36 loader and what its {@code load} needs besides the stitched place: the texture's resource and animation section. */
    private record Pending1165(ITextureAtlasSpriteLoader loader, Resource resource, AnimationMetadataSection animation) {}

    private static final Map<SpriteContents, Pending1165> LOADERS_1165 = Collections.synchronizedMap(new WeakHashMap<>());

    private static final ClassValue<Boolean> DECLARES_1165_LOAD = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("load", net.minecraft.client.renderer.texture.TextureAtlas.class, ResourceManager.class,
                        org.kylebeep.legacyconnector.v1_16_5.client.SpriteInfo1165.class, Resource.class, int.class, int.class, int.class, int.class,
                        int.class, NativeImage.class).getDeclaringClass() != ITextureAtlasSpriteLoader.class;
            } catch (NoSuchMethodException e) {
                return false;
            }
        }
    };

    /** Whether the loader is a Forge 36 one (it overrides 1.16's {@code load}); it implements none of the later methods. */
    static boolean declares1165Load(ITextureAtlasSpriteLoader loader) {
        return DECLARES_1165_LOAD.get(loader.getClass());
    }

    /**
     * Forge 36's step of the atlas (its {@code loadSprite}, per stitched texture with a loader): the loader builds the placed sprite from the 1.16 info,
     * the atlas size, the sprite's place, the mip levels and the texture's image, and that sprite takes the stitched one's place. The stitched contents
     * are closed unless the loader's sprite kept their image; a loader that answers null or throws leaves the texture as it is.
     */
    private static TextureAtlasSprite make1165(Identifier atlas, TextureAtlasSprite sprite, Pending1165 pending, int atlasWidth, int atlasHeight,
            int mip) {
        SpriteContents contents = sprite.contents();
        var info = new org.kylebeep.legacyconnector.v1_16_5.client.SpriteInfo1165(contents.name(), contents.width(), contents.height(),
                pending.animation());
        var textures = Minecraft.getInstance().getTextureManager().getTexture(atlas, null);
        TextureAtlasSprite made = pending.loader().load(textures instanceof net.minecraft.client.renderer.texture.TextureAtlas a ? a : null,
                Minecraft.getInstance().getResourceManager(), info, pending.resource(), atlasWidth, atlasHeight, sprite.getX(), sprite.getY(), mip,
                contents.getOriginalImage());
        if (made == null || made == sprite) return sprite;
        if (made.contents() != contents && made.contents().getOriginalImage() != contents.getOriginalImage()) contents.close();
        return made;
    }

    /**
     * A Forge 1.19.2 loader ({@code load(...)} built the sprite, a class of the mod on {@code LegacyAtlasSprite1192}): that sprite, or null for a 1.20.1
     * loader. The atlas, its size and the sprite's place in it are not known yet while sprites load: the loader gets no atlas, the frame size as the atlas
     * size and 0, 0 as the place (what a loader passes on to the sprite constructor, which keeps none of them). The texture's image stays the contents'
     * image; the sprite's {@code upload} writes it at each upload ({@link #uploading}).
     */
    static LegacyAtlasSprite1192 loadWith1192(ITextureAtlasSpriteLoader loader, Identifier id, ResourceManager resources, Resource resource,
            FrameSize frameSize, NativeImage image, AnimationMetadataSection animation) {
        LegacySpriteInfo1192 info = new LegacySpriteInfo1192(id, frameSize.width(), frameSize.height(), animation);
        TextureAtlasSprite sprite = loader.load(null, resources, info, resource, frameSize.width(), frameSize.height(), 0, 0, 0, image);
        return sprite instanceof LegacyAtlasSprite1192 old ? old : null;
    }

    /**
     * The contents are uploaded to the atlas (the first frame, or a frame change of the animation): a 1.19.2 sprite's {@code upload} writes the images
     * first, as 1.19.2 called it at each upload ({@code frameX, frameY}: the frame's place in the image, as 1.19.2 passed it). A sprite that throws is
     * reported once and not asked again.
     */
    public static void uploading(SpriteContents contents, int frameX, int frameY, NativeImage[] images) {
        if (SPRITES_1192.isEmpty()) return;
        LegacyAtlasSprite1192 sprite = SPRITES_1192.get(contents);
        if (sprite == null) return;
        try {
            sprite.uploadImages(frameX, frameY, images);
        } catch (RuntimeException | LinkageError e) {
            SPRITES_1192.remove(contents);
            String key = sprite.getClass().getName();
            if (FAILED.add(key)) {
                LOG.error("Legacy sprite {} failed to write {} (logged once; the texture stays as it was)", key, contents.name(), e);
                LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, contents.name().getNamespace(), "sprite " + key, e.toString());
            }
        }
    }

    private static ForgeTextureMetadata forgeMetadata(Identifier location, Resource resource) {
        try {
            return ForgeTextureMetadata.forResource(resource);
        } catch (IOException | RuntimeException e) {
            return ForgeTextureMetadata.EMPTY;   // the vanilla loader reports an unreadable metadata file itself
        }
    }

    /** The mip level of the atlas being stitched (SpriteLoader.stitch, same thread as the sprite map). */
    public static void stitching(int mipLevel) {
        MIP.set(mipLevel);
    }

    /** Replaces the sprites whose contents a legacy loader made by that loader's {@code makeSprite}. */
    public static void makeSprites(Identifier atlas, Map<Identifier, TextureAtlasSprite> sprites, int atlasWidth, int atlasHeight) {
        if (sprites == null || MADE.isEmpty() && LOADERS_1165.isEmpty() && LATE.isEmpty()) return;
        int mip = MIP.get();
        sprites.replaceAll((id, sprite) -> {
            Pending1165 pending = LOADERS_1165.remove(sprite.contents());
            Late late = pending == null ? LATE.remove(sprite.contents()) : null;
            if (late != null) {
                // only a Forge 36 loader builds the placed sprite at stitch; a later one made the contents while textures loaded, which are made now
                ITextureAtlasSpriteLoader loader = lateLoader(late);
                if (loader != null && declares1165Load(loader)) pending = new Pending1165(loader, late.resource(), late.animation());
            }
            if (pending != null) {
                try {
                    return make1165(atlas, sprite, pending, atlasWidth, atlasHeight, mip);
                } catch (RuntimeException | LinkageError e) {
                    failed(id, pending.loader(), e);
                    return sprite;
                }
            }
            ITextureAtlasSpriteLoader loader = MADE.get(sprite.contents());
            if (loader == null) return sprite;
            try {
                TextureAtlasSprite made = loader.makeSprite(atlas, sprite.contents(), atlasWidth, atlasHeight, sprite.getX(), sprite.getY(), mip);
                return made != null ? made : sprite;
            } catch (RuntimeException | LinkageError e) {
                failed(id, loader, e);
                return sprite;
            }
        });
    }

    private static void failed(Identifier id, ITextureAtlasSpriteLoader loader, Throwable e) {
        String key = loader.getClass().getName();
        if (!FAILED.add(key)) return;
        LOG.error("Legacy sprite loader {} failed on {} (logged once; the texture loads as a plain sprite)", key, id, e);
        LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, id.getNamespace(), "sprite loader " + key, e.toString());
    }
}
