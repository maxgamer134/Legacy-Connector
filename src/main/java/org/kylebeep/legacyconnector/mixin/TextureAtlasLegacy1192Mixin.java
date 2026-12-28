package org.kylebeep.legacyconnector.mixin;

import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_16_5.client.SpriteInfo1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.PngInfo1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Atlases1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAtlasPoints1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySpriteInfo1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.TextureResources1192;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Puts back two points of Minecraft 1.19.2's atlas loading (mixin-targets.tsv E rows) for legacy mixins into them; 1.19.3 moved the loading into
 * {@code SpriteLoader}, which calls them through {@link LegacyAtlasPoints1192} when a legacy mixin applied to the atlas
 * ({@code LegacyMixinPlugin.LEGACY_TEXTURE_ATLAS}; {@code SpriteLoaderLegacy1201Mixin}).
 * <ul>
 * <li>{@code lambda$getBasicSpriteInfos$2(name, resourceManager, queue)}: 1.19.2 read one texture's PNG header and animation section and queued its
 * {@code TextureAtlasSprite.Info} (the frame size). The copy has 1.19.2's locals in their order (file, resource, PNG info, animation, frame size, info)
 * and reads the resource the 1.21.1 atlas source found; the loader uses the queued info's frame size.</li>
 * <li>{@code getLoadedSprites(resourceManager, stitcher, mipLevel)}: its result was the atlas's stitched sprites; it answers the 1.21.1 ones, and the
 * loader keeps any sprite a mixin put in their place.</li>
 * <li>{@code getBasicSpriteInfos(resourceManager, names)}, 1.19.2's loop over the per-texture step, and {@code getResourceLocation(name)}, a texture's
 * file: a library's variant for a performance mod's atlas code injects at the loop's return and reads each texture's metadata through the file lookup
 * (Fusion's for ModernFix). The loader reaches the per-texture step through the loop, one texture at a time, with the atlas load's resource manager
 * answering the texture's 1.19.2 file with the resource the 1.21.1 source found ({@code TextureResources1192}: a sprite name need not be a file now);
 * the calls are serialized per atlas (mixins keep what they gather in plain maps of the atlas).</li>
 * <li>{@code lambda$getLoadedSprites$4(mipLevel, queue, futures, resourceManager, info, atlasWidth, atlasHeight, x, y)}, 1.18.2's and 1.19.2's step for
 * each stitched sprite, called from {@code getLoadedSprites} with the info the per-texture step queued. A mod's texture type queues infos of its own
 * class instead of the texture's, one for each sprite it makes of the texture; they are stitched in the texture's place, and a sprite the mod queues in
 * this step takes the place of the one the loader made. 1.18.2 read the PNG header with the resource itself in hand, before 1.19's {@code Optional}:
 * both points are in the copy of the per-texture step.</li>
 * </ul>
 * The same two points in 1.16.5's shape (1.16 mods' mixins; the queue is a {@code ConcurrentLinkedQueue}, the info 1.16's {@link SpriteInfo1165}):
 * <ul>
 * <li>{@code lambda$getBasicSpriteInfos$2(name, resourceManager, queue)}: 1.16's locals (file, resource) where 1.16 read the PNG header. The info a
 * mixin queued in place of the atlas's (a mod's own texture type, its frame size) is kept for the stitched-sprite step.</li>
 * <li>{@code lambda$getLoadedSprites$4(mipLevel, queue, futures, resourceManager, info, atlasWidth, atlasHeight, x, y)}: 1.16 loaded each stitched
 * sprite here. The 1.21.1 loader already made it; the copy is called with the info kept for that texture and the sprite's place, and a sprite a
 * mixin queued there (after the futures it added are done) takes the place of the one the loader made.</li>
 * </ul>
 */
@Mixin(value = TextureAtlas.class, priority = 100)
public abstract class TextureAtlasLegacy1192Mixin implements LegacyAtlasPoints1192 {
    @Unique
    private static final Logger LC$LOGGER = LogUtils.getLogger();
    /** The resource the 1.21.1 atlas source found for the texture being read on this thread. */
    @Unique
    private static final ThreadLocal<Resource> LC$RESOURCE = new ThreadLocal<>();

    @Unique
    private List<TextureAtlasSprite> lc$stitched;

    /** The 1.16 infos the 1.16 per-texture step queued during this load, by their names, for the 1.16 stitched-sprite step. */
    @Unique
    private final Map<Identifier, SpriteInfo1165> lc$infos1165 = new ConcurrentHashMap<>();
    /** 1.18.2's and 1.19.2's, for their stitched-sprite step. */
    @Unique
    private final Map<Identifier, LegacySpriteInfo1192> lc$infos1192 = new ConcurrentHashMap<>();
    /** The infos queued for a texture when they are not just the texture's own (the atlas stitches them in its place, {@link #legacyconnector$entries}). */
    @Unique
    private final Map<Identifier, List<Stitcher.Entry>> lc$queued = new ConcurrentHashMap<>();
    /** The resource manager this load reads from, for the stitched-sprite steps. */
    @Unique
    private ResourceManager lc$resources;
    /** The size of the atlas being filled. */
    @Unique
    private int lc$width;
    @Unique
    private int lc$height;
    /** Set by the bodies of the stitched-sprite steps: no mixin cancelled them. */
    @Unique
    private boolean lc$stepRan;
    /** The PNG header 1.18.2's place in the per-texture step read, for the rest of the step (the calls are serialized). */
    @Unique
    private PngInfo1165 lc$header;

    @Override
    @Nullable
    public LegacySpriteInfo1192 legacyconnector$spriteInfo(Identifier name, Resource resource, @Nullable ResourceManager resourceManager) {
        Collection<LegacySpriteInfo1192> infos;
        ConcurrentLinkedQueue<SpriteInfo1165> queue1165 = new ConcurrentLinkedQueue<>();
        LC$RESOURCE.set(resource);
        try {
            // the texture's 1.19.2 file is the resource the 1.21.1 atlas source found (its sprite name need not be a file now)
            ResourceManager resources = new TextureResources1192(resourceManager, getResourceLocation(name), resource);
            synchronized (this) {
                infos = getBasicSpriteInfos(resources, Set.of(name));
                lambda$getBasicSpriteInfos$2(name, resources, queue1165);
            }
        } finally {
            LC$RESOURCE.remove();
        }
        if (resourceManager != null) lc$resources = resourceManager;
        // what the 1.19.2 step queued: the texture's own info, or what a mod's handler put there instead (infos of a class of its own or of other names,
        // 1.16 infos, a modern SpriteContents)
        LegacySpriteInfo1192 info = null;
        List<Stitcher.Entry> queued = new java.util.ArrayList<>();
        boolean pieces = false;
        for (Object each : infos == null ? List.of() : (Collection<?>) infos) {
            if (each instanceof LegacySpriteInfo1192 own) {
                lc$infos1192.put(own.name(), own);
                queued.add(own);
                if (own.getClass() != LegacySpriteInfo1192.class || !own.name().equals(name)) pieces = true;
                else if (info == null) info = own;
            } else if (each instanceof SpriteInfo1165 piece) {
                queued.add(piece);
                pieces = true;
            } else if (each instanceof net.minecraft.client.renderer.texture.SpriteContents contents) {
                if (info == null) info = new LegacySpriteInfo1192(name, contents.width(), contents.height(), null);
            }
        }
        List<SpriteInfo1165> queued1165 = new java.util.ArrayList<>(queue1165);
        if (pieces) {
            // the 1.16 step queued the texture's own info beside them, which the pieces replace
            queued1165.clear();
            for (Stitcher.Entry each : queued) if (each instanceof SpriteInfo1165 piece) queued1165.add(piece);
        }
        for (SpriteInfo1165 each : queued1165) lc$infos1165.put(each.name(), each);
        if (pieces) {
            // stitched in the texture's place; -1: the texture itself is only read, whole
            lc$queued.put(name, queued);
            return info != null ? info : new LegacySpriteInfo1192(name, -1, -1, null);
        }
        if (queued1165.size() != 1 || !queued1165.get(0).name().equals(name)) {
            // a mixin queued its own pieces instead of the texture (or nothing): stitched in its place; the texture itself loads as it is
            lc$queued.put(name, List.copyOf(queued1165));
            return info;
        }
        if (info == null) return null;
        SpriteInfo1165 info1165 = queued1165.get(0);
        // each copy computed the texture's own frame size; one a mixin changed differs from it
        if (info1165.width() != info.width || info1165.height() != info.height) {
            info.width = info1165.width();
            info.height = info1165.height();
        }
        return info;
    }

    @Override
    public List<net.minecraft.client.renderer.texture.SpriteContents> legacyconnector$entries(List<net.minecraft.client.renderer.texture.SpriteContents> contents) {
        if (lc$queued.isEmpty()) return contents;
        List<net.minecraft.client.renderer.texture.SpriteContents> out = new java.util.ArrayList<>(contents.size());
        for (net.minecraft.client.renderer.texture.SpriteContents each : contents) {
            List<Stitcher.Entry> pieces = lc$queued.remove(each.name());
            if (pieces == null) {
                out.add(each);
                continue;
            }
            boolean kept = false;
            for (Stitcher.Entry piece : pieces) {
                // the texture's own info among them: the texture
                if (!kept && piece.getClass() == LegacySpriteInfo1192.class && piece.name().equals(each.name())) {
                    kept = true;
                    out.add(each);
                } else {
                    out.add(lc$placeholder(piece));
                }
            }
            if (!kept) each.close();
        }
        return out;
    }

    /** An entry of an info's size, blank: the stitched-sprite step puts the mod's sprite in its place. */
    @Unique
    private static net.minecraft.client.renderer.texture.SpriteContents lc$placeholder(Stitcher.Entry info) {
        return new net.minecraft.client.renderer.texture.SpriteContents(info.name(), new FrameSize(info.width(), info.height()),
                new com.mojang.blaze3d.platform.NativeImage(info.width(), info.height(), true), net.minecraft.server.packs.resources.ResourceMetadata.EMPTY);
    }

    @Override
    public List<TextureAtlasSprite> legacyconnector$loadedSprites(List<TextureAtlasSprite> stitched, Stitcher<?> stitcher, int width, int height, int mipLevel) {
        lc$stitched = stitched;
        lc$width = width;
        lc$height = height;
        try {
            return getLoadedSprites(lc$resources, stitcher, mipLevel);
        } finally {
            lc$stitched = null;
            lc$resources = null;
            lc$infos1165.clear();
            lc$infos1192.clear();
            lc$queued.clear();
        }
    }

    /**
     * The stitched-sprite steps for each sprite whose info was kept, into one queue as the old atlas collected them (a mod may queue the sprites of
     * several places from one call, once all of them are placed); after the futures the calls added are done, each queued sprite takes the place of the
     * sprite of the same name. A sprite whose step a mixin cancelled without queueing one was not in the atlas: the missing sprite answers for it.
     */
    @Unique
    private void lc$loadSprites(List<TextureAtlasSprite> sprites, ResourceManager resourceManager, int mipLevel) {
        ConcurrentLinkedQueue<TextureAtlasSprite> queue = new ConcurrentLinkedQueue<>();
        List<CompletableFuture<?>> futures = new java.util.ArrayList<>();
        Map<Identifier, Integer> places = new java.util.HashMap<>();
        java.util.Set<Identifier> dropped = new java.util.HashSet<>();
        TextureAtlasSprite missing = null;
        for (int i = 0; i < sprites.size(); i++) {
            TextureAtlasSprite sprite = sprites.get(i);
            if (sprite == null) continue;
            Identifier name = sprite.contents().name();
            boolean isMissing = name.equals(MissingTextureAtlasSprite.getLocation());
            if (isMissing) missing = sprite;
            places.put(name, i);
            SpriteInfo1165 info1165 = lc$infos1165.get(name);
            LegacySpriteInfo1192 info1192 = isMissing ? Atlases1192.missingInfo() : lc$infos1192.get(name);
            boolean kept = true;
            if (info1165 != null) {
                lc$stepRan = false;
                lambda$getLoadedSprites$4(mipLevel, queue, futures, resourceManager, info1165, lc$width, lc$height, sprite.getX(), sprite.getY());
                kept = lc$stepRan;
            }
            if (info1192 != null) {
                lc$stepRan = false;
                lambda$getLoadedSprites$4(mipLevel, (Queue<TextureAtlasSprite>) queue, futures, resourceManager, info1192, lc$width, lc$height, sprite.getX(), sprite.getY());
                kept &= lc$stepRan;
            }
            if (!kept) dropped.add(name);
        }
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        for (TextureAtlasSprite own : queue) {
            Integer place = places.get(own.contents().name());
            if (place == null) continue;
            sprites.set(place, own);
            dropped.remove(own.contents().name());
        }
        if (missing != null) for (Identifier name : dropped) sprites.set(places.get(name), missing);
    }

    /** 1.16.5 {@code getBasicSpriteInfos}' per-texture step: see the class comment (locals: file, resource, as 1.16's at the PNG header). */
    private void lambda$getBasicSpriteInfos$2(Identifier name, ResourceManager resourceManager, ConcurrentLinkedQueue<SpriteInfo1165> queue) {
        Identifier file = name.withPath(path -> "textures/" + path + ".png");
        Resource resource = lc$resource(resourceManager, file).orElse(null);
        if (resource == null) {
            LC$LOGGER.error("Using missing texture, unable to load {}", file);
            return;
        }
        PngInfo1165 pnginfo;
        try (InputStream inputstream = resource.open()) {
            pnginfo = new PngInfo1165(resource.toString(), inputstream);
        } catch (IOException ioexception) {
            LC$LOGGER.error("Using missing texture, unable to load {} : {}", file, ioexception);
            return;
        }
        AnimationMetadataSection animationmetadatasection = lc$animation(file, resource);
        if (animationmetadatasection == null) return;
        Pair<Integer, Integer> pair = lc$frameSize(animationmetadatasection, pnginfo.width, pnginfo.height);
        queue.add(new SpriteInfo1165(name, pair.getFirst(), pair.getSecond(), animationmetadatasection));
    }

    /** 1.16.5 {@code getLoadedSprites}' per-sprite step: 1.21.1's loader made the sprite already, so the copy itself adds nothing (see the class comment). */
    private void lambda$getLoadedSprites$4(int mipLevel, ConcurrentLinkedQueue<TextureAtlasSprite> queue, List<CompletableFuture<?>> futures,
            ResourceManager resourceManager, SpriteInfo1165 info, int atlasWidth, int atlasHeight, int x, int y) {
        lc$stepRan = true;
    }

    /** 1.18.2's and 1.19.2's, with their queue and info. */
    private void lambda$getLoadedSprites$4(int mipLevel, Queue<TextureAtlasSprite> queue, List<CompletableFuture<?>> futures,
            ResourceManager resourceManager, LegacySpriteInfo1192 info, int atlasWidth, int atlasHeight, int x, int y) {
        lc$stepRan = true;
    }

    /** 1.19.2 {@code getBasicSpriteInfos}: each texture's info through the per-texture step (see the class comment). */
    private Collection<LegacySpriteInfo1192> getBasicSpriteInfos(ResourceManager resourceManager, Set<Identifier> names) {
        Queue<LegacySpriteInfo1192> queue = new ConcurrentLinkedQueue<>();
        for (Identifier name : names) lambda$getBasicSpriteInfos$2(name, resourceManager, queue);
        return queue;
    }

    /** 1.19.2 {@code getResourceLocation}: the texture's file. */
    private Identifier getResourceLocation(Identifier name) {
        return name.withPath(path -> "textures/" + path + ".png");
    }

    /** 1.19.2 {@code getBasicSpriteInfos}' per-texture step: see the class comment. */
    private void lambda$getBasicSpriteInfos$2(Identifier name, ResourceManager resourceManager, Queue<LegacySpriteInfo1192> queue) {
        Identifier file = getResourceLocation(name);
        lc$header = null;
        {
            // 1.18.2's place: the header read with the resource in hand (locals: file, resource)
            Resource resource = lc$resource(resourceManager, file).orElse(null);
            if (resource != null) {
                try {
                    lc$header = new PngInfo1165(resource.toString(), lc$bytes(resource));
                } catch (IOException ioexception) {
                    LC$LOGGER.error("Using missing texture, unable to load {} : {}", file, ioexception);
                    return;
                }
            }
        }
        Optional<Resource> optional = lc$resource(resourceManager, file);
        if (optional.isEmpty()) {
            LC$LOGGER.error("Using missing texture, file {} not found", file);
            return;
        }
        Resource resource = optional.get();
        PngInfo1165 pnginfo = lc$header;
        if (pnginfo == null) return;
        AnimationMetadataSection animationmetadatasection = lc$animation(file, resource);
        if (animationmetadatasection == null) return;
        Pair<Integer, Integer> pair = lc$frameSize(animationmetadatasection, pnginfo.width, pnginfo.height);
        LegacySpriteInfo1192 info = new LegacySpriteInfo1192(name, pair.getFirst(), pair.getSecond(), animationmetadatasection);
        queue.add(info);
    }

    /** 1.19.2 {@code getLoadedSprites}: the atlas's stitched sprites (a list mixins may change). */
    private List<TextureAtlasSprite> getLoadedSprites(ResourceManager resourceManager, Stitcher<?> stitcher, int mipLevel) {
        List<TextureAtlasSprite> sprites = lc$stitched;
        lc$loadSprites(sprites, resourceManager, mipLevel);
        return sprites;
    }

    /** The start of the file, which holds the header, so that no stream stays open when a mixin leaves the step there. */
    @Unique
    private static InputStream lc$bytes(Resource resource) throws IOException {
        try (InputStream inputstream = resource.open()) {
            return new java.io.ByteArrayInputStream(inputstream.readNBytes(64));
        }
    }

    @Unique
    private static Optional<Resource> lc$resource(@Nullable ResourceManager resourceManager, Identifier file) {
        Resource found = LC$RESOURCE.get();
        if (found != null) return Optional.of(found);
        return resourceManager == null ? Optional.empty() : resourceManager.getResource(file);
    }

    @Unique
    @Nullable
    private static AnimationMetadataSection lc$animation(Identifier file, Resource resource) {
        try {
            return resource.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
        } catch (Exception exception) {
            LC$LOGGER.error("Unable to parse metadata from {} : {}", file, exception);
            return null;
        }
    }

    /** 1.19.2 {@code AnimationMetadataSection.getFrameSize(width, height)}: 1.19.3 answers a {@code FrameSize}. */
    @Unique
    private static Pair<Integer, Integer> lc$frameSize(AnimationMetadataSection section, int width, int height) {
        FrameSize size = section.calculateFrameSize(width, height);
        return Pair.of(size.width(), size.height());
    }
}
