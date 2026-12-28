package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationFrame;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * The 1.7.10 coremod place at the end of {@code TextureAtlasSprite.loadSprite} (a sprite's pixels and animation just loaded), keyed by the 1.7.10 method; no
 * mod is known here.
 *
 * <p>Where it runs: (a) the end of the shim's {@code loadSprite} itself (sprites a mod loads, its own atlases and custom loaders); (b) for the legacy icons of
 * the modern block atlas, whose pixels the game loads as {@code SpriteContents} (the shim's loadSprite never runs for them): {@code ClientSpriteAtlasHookMixin}
 * at the start of {@code TextureAtlas.upload} (render thread, once per atlas load, before the atlas makes its animation tickers) offers a legacy sprite view
 * per icon: its 1.7.10 name, size, frames and an animation section with 1.7.10's explicit frame list (strip index and time of each frame, as loadSprite
 * leaves it). An icon whose loadSprite place already ran (a) is not offered again; its animation before and after the hooks is compared instead.
 *
 * <p>What the hooks change is honoured where 1.21 can: a hook that replaced the animation section (or changed its frame list) drives the modern sprite's
 * animation from then on. {@code ClientSpriteTickerHookMixin} asks that legacy section each tick, with 1.7.10's {@code updateAnimation} steps (frame time of
 * the listed frame, next listed frame, upload when the strip index changes), and uploads that strip frame through the sprite's own upload
 * ({@code ClientSpriteContentsHookMixin}). A hook that removed the animation leaves the sprite on its first frame (1.7.10 animated only sprites with a
 * section). Other sprites keep vanilla's ticker (one field read per animated sprite per tick). A legacy section that throws hands the sprite back to vanilla.
 */
public final class CoremodSitesSprite {
    private CoremodSitesSprite() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods");

    private static final boolean CLIENT = net.neoforged.fml.loading.FMLEnvironment.getDist() != null && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient();

    /** TextureAtlasSprite.loadSprite(images, animation, anisotropic), last thing. Values: the sprite. */
    public static final Site SPRITE_LOADED = CoremodSites.site("sprite loaded", new Class<?>[] {TextureAtlasSprite.class},
            "net/minecraft/client/renderer/texture/TextureAtlasSprite.func_147964_a([Ljava/awt/image/BufferedImage;Lnet/minecraft/client/resources/data/AnimationMetadataSection;Z)V#tail");

    /** Registers the place (class initialisation). */
    public static void touch() {}

    /** The marker a sprite gets when a hook removed its animation: it stays on its first frame. */
    static final Object FROZEN = new Object();

    /** Pixels copied into a view's frames at most (larger animated textures are offered without frame data). */
    private static final int MAX_VIEW_PIXELS = 1 << 20;

    private static final AtomicInteger FAILURES = new AtomicInteger();

    /** (a) the shim's loadSprite, its end: true when hooks ran (the atlas then does not offer the sprite again). */
    public static boolean spriteLoaded(TextureAtlasSprite sprite) {
        if (!SPRITE_LOADED.listed() || !SPRITE_LOADED.active()) return false;
        SPRITE_LOADED.fire(sprite);
        return true;
    }

    /** {@code SpriteContents} with a legacy animation (ClientSpriteContentsHookMixin). */
    public interface Contents {
        /** The legacy animation section that drives this sprite, {@link #FROZEN}, or null (vanilla's animation). */
        Object legacyconnector$legacyAnimation();

        void legacyconnector$setLegacyAnimation(Object animation);

        /** Uploads the frame at pixel offset (frameX, frameY) of the sprite's image to atlas position (x, y), every mip level. */
        void legacyconnector$uploadFrame(int x, int y, int frameX, int frameY);
    }

    /** The modern animation ticker of a sprite (ClientSpriteTickerHookMixin). */
    public interface Ticker {
        void legacyconnector$setDriver(Driver driver);
    }

    // ---- (b) the modern block atlas

    /**
     * Start of {@code TextureAtlas.upload}: offers every legacy icon of the block atlas to the hooks and notes the animations they replaced on the sprites'
     * contents. Render thread.
     */
    public static void atlasUpload(net.minecraft.client.renderer.texture.TextureAtlas atlas, net.minecraft.client.renderer.texture.SpriteLoader.Preparations prep) {
        if (!CLIENT || !SPRITE_LOADED.listed() || atlas == null || prep == null) return;
        if (!net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(atlas.location()) || !SPRITE_LOADED.active()) return;
        Map<String, Map.Entry<String, TextureAtlasSprite>> icons = legacyIcons();
        if (icons.isEmpty()) return;
        int offered = 0, driven = 0;
        for (var entry : prep.regions().entrySet()) {
            var legacy = icons.get(entry.getKey().toString());
            if (legacy == null) continue;
            net.minecraft.client.renderer.texture.SpriteContents contents = entry.getValue().contents();
            try {
                Object result = offer(legacy.getKey(), legacy.getValue(), contents);
                if (result != null && contents instanceof Contents c) {
                    c.legacyconnector$setLegacyAnimation(result);
                    driven++;
                }
                offered++;
            } catch (RuntimeException | LinkageError e) {
                if (FAILURES.incrementAndGet() <= 8) LOG.warn("Sprite-load coremod place failed for {}: {}", legacy.getKey(), e.toString());
            }
        }
        if (driven > 0) LOG.info("Sprite-load coremod place: {} legacy icons offered, {} animations replaced by hooks", offered, driven);
    }

    /** The block and item icons the mods registered, by modern sprite id: (legacy name, sprite). */
    private static Map<String, Map.Entry<String, TextureAtlasSprite>> legacyIcons() {
        Map<String, Map.Entry<String, TextureAtlasSprite>> out = new HashMap<>();
        for (var map : new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap[] {
                org.kylebeep.legacyconnector.v1_7_10.Assets1710.blockAtlas(), org.kylebeep.legacyconnector.v1_7_10.Assets1710.itemAtlas()}) {
            if (map == null) continue;
            for (var e : map.mcc$sprites().entrySet()) {
                TextureAtlasSprite sprite = e.getValue();
                if (sprite == null || e.getKey() == null) continue;
                String id = sprite.mcc$modernName();
                if (id != null) out.putIfAbsent(id.indexOf(':') < 0 ? "minecraft:" + id : id, Map.entry(e.getKey(), sprite));
            }
        }
        return out;
    }

    /**
     * Runs the hooks for one icon; returns the animation that is to drive the modern sprite ({@link #FROZEN} when a hook removed it), or null when the hooks
     * left the animation as loaded.
     */
    private static Object offer(String legacyName, TextureAtlasSprite registered, net.minecraft.client.renderer.texture.SpriteContents contents) {
        if (registered.mcc$loadFired) {
            // the shim's loadSprite already ran the place for this sprite (a custom loader): its frames are the modern strip in order
            AnimationMetadataSection before = registered.mcc$loadedAnimation, after = registered.mcc$animation();
            return after == before ? null : after == null ? FROZEN : after;
        }
        int w = contents.width(), h = contents.height();
        com.mojang.blaze3d.platform.NativeImage image = contents.getOriginalImage();
        int columns = Math.max(1, image.getWidth() / Math.max(1, w)), frames = columns * Math.max(1, image.getHeight() / Math.max(1, h));
        AnimationMetadataSection loaded = legacyAnimation(contents, w, h, frames);
        int[] listed = frameList(loaded);
        TextureAtlasSprite view = TextureAtlasSprite.makeAtlasSprite(registered.mcc$modernName());
        view.mcc$legacyName = legacyName; // 1.7.10 reported the name the mod registered
        view.setIconWidth(w);
        view.setIconHeight(h);
        view.setFramesTextureData(frames(image, w, h, columns, loaded == null ? 1 : frames));
        view.mcc$setAnimation(loaded);
        SPRITE_LOADED.fire(view);
        AnimationMetadataSection after = view.mcc$animation();
        if (after == loaded && (after == null || java.util.Arrays.equals(listed, frameList(after)))) return null;
        registered.mcc$setAnimation(after); // the icon the mod holds reads what its hook set, as in 1.7.10
        if (after == null) return loaded == null ? null : FROZEN;
        return frames > 1 ? after : null; // one frame: nothing to animate (1.7.10 likewise)
    }

    /** 1.7.10's animation section of a loaded sprite: the modern section's frames as an explicit list (strip index, time), null without animation. */
    private static AnimationMetadataSection legacyAnimation(net.minecraft.client.renderer.texture.SpriteContents contents, int w, int h, int frames) {
        var section = contents.metadata().getSection(net.minecraft.client.resources.metadata.animation.AnimationMetadataSection.SERIALIZER).orElse(null);
        if (section == null) return null;
        int time = section.getDefaultFrameTime();
        List<AnimationFrame> list = new ArrayList<>();
        section.forEachFrame((index, frameTime) -> list.add(new AnimationFrame(index, frameTime)));
        if (list.isEmpty()) for (int i = 0; i < frames; i++) list.add(new AnimationFrame(i));
        return new AnimationMetadataSection(list, w, h, time);
    }

    /** (strip index, time) of each listed frame, to see whether a hook changed the list in place. */
    private static int[] frameList(AnimationMetadataSection section) {
        if (section == null) return null;
        int n = section.getFrameCount();
        int[] out = new int[n * 2 + 1];
        out[0] = section.getFrameTime();
        for (int i = 0; i < n; i++) {
            out[1 + 2 * i] = section.getFrameIndex(i);
            out[2 + 2 * i] = section.getFrameTimeSingle(i);
        }
        return out;
    }

    /** The strip frames as 1.7.10 kept them (one ARGB array per frame, level 0), empty when they are too large to copy. */
    private static List<int[][]> frames(com.mojang.blaze3d.platform.NativeImage image, int w, int h, int columns, int count) {
        List<int[][]> out = new ArrayList<>();
        if (w <= 0 || h <= 0 || (long) w * h * count > MAX_VIEW_PIXELS || image.format() != com.mojang.blaze3d.platform.NativeImage.Format.RGBA) return out;
        for (int f = 0; f < count; f++) {
            int ox = f % columns * w, oy = f / columns * h;
            int[] pixels = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int abgr = image.getPixelRGBA(ox + x, oy + y);
                    pixels[y * w + x] = abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >> 16 & 0xFF;
                }
            }
            out.add(new int[][] {pixels});
        }
        return out;
    }

    // ---- the modern ticker

    /** {@code SpriteContents.createTicker} returned {@code ticker}: a sprite with a legacy animation gets a driver. */
    public static void tickerCreated(Object contents, Object ticker) {
        if (!(contents instanceof Contents c) || !(ticker instanceof Ticker t)) return;
        Object animation = c.legacyconnector$legacyAnimation();
        if (animation == null) return;
        var sprite = (net.minecraft.client.renderer.texture.SpriteContents) contents;
        var image = sprite.getOriginalImage();
        int w = sprite.width(), h = sprite.height();
        if (w <= 0 || h <= 0) return;
        int columns = Math.max(1, image.getWidth() / w);
        t.legacyconnector$setDriver(new Driver(c, animation instanceof AnimationMetadataSection a ? a : null, columns,
                columns * Math.max(1, image.getHeight() / h), w, h));
    }

    /** One modern ticker driven by a legacy animation section: 1.7.10's {@code TextureAtlasSprite.updateAnimation}. Render thread. */
    public static final class Driver {
        private final Contents contents;
        private final AnimationMetadataSection animation;
        private final int columns, frames, width, height;
        private int frameCounter, tickCounter;
        private boolean failed;

        Driver(Contents contents, AnimationMetadataSection animation, int columns, int frames, int width, int height) {
            this.contents = contents;
            this.animation = animation;
            this.columns = columns;
            this.frames = frames;
            this.width = width;
            this.height = height;
        }

        /** One animation tick at atlas position (x, y); false: vanilla's ticker runs instead. */
        public boolean tick(int x, int y) {
            if (failed) return false;
            AnimationMetadataSection a = animation;
            if (a == null) return true; // frozen on its first frame
            try {
                if (++tickCounter < a.getFrameTimeSingle(frameCounter)) return true;
                int previous = a.getFrameIndex(frameCounter);
                int count = a.getFrameCount() == 0 ? frames : a.getFrameCount();
                frameCounter = (frameCounter + 1) % count;
                tickCounter = 0;
                int current = a.getFrameIndex(frameCounter);
                if (previous != current && current >= 0 && current < frames) {
                    contents.legacyconnector$uploadFrame(x, y, current % columns * width, current / columns * height);
                }
                return true;
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                if (FAILURES.incrementAndGet() <= 8) LOG.warn("A legacy sprite animation failed, the sprite animates as loaded: {}", e.toString());
                return false;
            }
        }
    }
}
