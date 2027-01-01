package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/** Positions of legacy icons (modern sprite ids) in the block atlas: {minU, maxU, minV, maxV, width, height}. */
public final class AtlasUV {
    private static final Map<String, float[]> CACHE = new ConcurrentHashMap<>();
    private static volatile TextureAtlas cachedAtlas;
    /** Moves on whenever the positions may have changed; a sprite keeps its UVs together with the generation they came from. */
    private static volatile int generation = 1;

    /** UVs a sprite remembers, with the {@link #generation} they belong to. */
    public record Slot(int generation, String spriteId, float[] uv) {}

    private AtlasUV() {}

    private static final Map<String, Object> ANIMATED = new ConcurrentHashMap<>();
    private static final Object NOT_ANIMATED = new Object();
    private static volatile java.lang.invoke.MethodHandle sodiumMark;
    private static volatile boolean sodiumChecked;

    /**
     * Sodium only advances the animation of atlas sprites that its own meshing or sprite-aware vertex consumers marked as drawn this frame; a legacy
     * mod that reads an icon's UVs and draws them itself with the atlas bound (Fisk's flames over an animated icon) never marks it, so the sprite
     * stood still. Reading the UVs on the render thread marks the sprite (no-op without Sodium).
     */
    public static void markActive(String spriteId) {
        if (spriteId == null) return;
        java.lang.invoke.MethodHandle mark = sodiumMark();
        if (mark == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        try {
            var sprite = ANIMATED.get(spriteId);
            if (sprite == null) {
                TextureAtlas atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
                if (atlas == null) return;
                ResourceLocation rl = ResourceLocation.tryParse(spriteId);
                if (rl == null) return;
                var found = atlas.getSprite(rl);
                sprite = found.contents().getUniqueFrames().count() > 1 ? found : NOT_ANIMATED;
                ANIMATED.put(spriteId, sprite);
            }
            if (sprite == NOT_ANIMATED) return;
            DisplayLists.drawsSprite(spriteId);
            mark.invoke((net.minecraft.client.renderer.texture.TextureAtlasSprite) sprite);
        } catch (Throwable e) {
            // not stitched yet, or Sodium changed its API: the sprite just does not animate
        }
    }

    /** Sodium's {@code markSpriteActive}, or null without Sodium. */
    private static java.lang.invoke.MethodHandle sodiumMark() {
        if (!sodiumChecked) {
            synchronized (AtlasUV.class) {
                if (!sodiumChecked) {
                    sodiumMark = spriteMarker();
                    sodiumChecked = true;
                }
            }
        }
        return sodiumMark;
    }

    /**
     * Quads the game itself writes. Sodium marks the sprites of the quads it writes; into a buffer it can't write to (one that changes the normals of a
     * legacy item, a mod's own) it lets the game write them and marks none, so an animated icon only shown that way stood still.
     */
    public static void markDrawn(java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> quads) {
        java.lang.invoke.MethodHandle mark = sodiumMark();
        if (mark == null || quads.isEmpty() || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        boolean list = DisplayLists.notesSprites();
        for (int i = 0, n = quads.size(); i < n; i++) {
            var sprite = quads.get(i).getSprite();
            if (sprite == null) continue;
            if (list) markActive(sprite.contents().name().toString()); // the list says so again at every call
            try {
                mark.invoke(sprite);
            } catch (Throwable e) {
                return; // Sodium changed its API: the sprite just does not animate
            }
        }
    }

    /** Sodium's or Embeddium's call that marks a sprite as drawn this frame; null without either, or when the API changed. */
    static java.lang.invoke.MethodHandle spriteMarker() {
        try {
            Class<?> api = Class.forName("net.caffeinemc.mods.sodium.api.texture.SpriteUtil");
            Object instance = api.getField("INSTANCE").get(null);
            return java.lang.invoke.MethodHandles.lookup().unreflect(api.getMethod("markSpriteActive", net.minecraft.client.renderer.texture.TextureAtlasSprite.class))
                    .bindTo(instance);
        } catch (ReflectiveOperationException | LinkageError e) {
            // no Sodium: Embeddium has the method in a class of its own, static
        }
        try {
            Class<?> api = Class.forName("org.embeddedt.embeddium.api.render.texture.SpriteUtil");
            return java.lang.invoke.MethodHandles.publicLookup().unreflect(api.getMethod("markSpriteActive", net.minecraft.client.renderer.texture.TextureAtlasSprite.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    /** The atlas was (re)stitched: sprite positions changed. */
    public static void invalidate() {
        generation++;
        CACHE.clear();
        ANIMATED.clear();
    }

    /**
     * {@link #of}, remembered in the caller's slot while the atlas is the same (per-vertex UV getters ask several times a quad). A
     * failed lookup is not remembered (the atlas may still be stitching), as in {@link #of}.
     */
    public static Slot of(String spriteId, Slot slot) {
        TextureAtlas atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
        if (slot != null && atlas == cachedAtlas && slot.generation() == generation && java.util.Objects.equals(slot.spriteId(), spriteId)) return slot;
        int gen = generation;
        float[] uv = of(spriteId);
        if (uv == null) return null;
        // tagged with the generation read before the lookup: if the atlas was rebuilt or invalidated meanwhile, the next call looks up again
        return new Slot(gen, spriteId, uv);
    }

    /** Whether the stitched atlas has no sprite of this id and shows its missing texture for it; false while there is no atlas to ask. */
    public static boolean isMissing(String spriteId) {
        float[] uv = of(spriteId), missing = of("minecraft:missingno");
        return uv != null && missing != null && uv[0] == missing[0] && uv[2] == missing[2];
    }

    public static float[] of(String spriteId) {
        if (spriteId == null) return null;
        // the atlas as stitched: the model manager refuses (with an exception per call) until the first reload has finished, and
        // TextureStitchEvent.Post handlers read their icons' UVs inside that reload
        TextureAtlas atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
        if (atlas == null) return null;
        if (atlas != cachedAtlas) {
            generation++;
            CACHE.clear(); // resources reloaded: the atlas was rebuilt
            ANIMATED.clear();
            cachedAtlas = atlas;
        }
        return CACHE.computeIfAbsent(spriteId, id -> {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null) return null;
            net.minecraft.client.renderer.texture.TextureAtlasSprite sprite;
            try {
                sprite = atlas.getSprite(rl);
            } catch (IllegalStateException e) {
                return null; // the atlas is still being stitched (TextureStitchEvent.Post runs before it is ready)
            }
            var c = sprite.contents();
            return new float[] {sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1(), c.width(), c.height()};
        });
    }
}
