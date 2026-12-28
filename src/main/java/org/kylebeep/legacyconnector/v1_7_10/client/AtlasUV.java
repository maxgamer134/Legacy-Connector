package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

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
        if (!sodiumChecked) {
            synchronized (AtlasUV.class) {
                if (!sodiumChecked) {
                    try {
                        Class<?> api = Class.forName("net.caffeinemc.mods.sodium.api.texture.SpriteUtil");
                        Object instance = api.getField("INSTANCE").get(null);
                        sodiumMark = java.lang.invoke.MethodHandles.lookup().unreflect(api.getMethod("markSpriteActive", net.minecraft.client.renderer.texture.TextureAtlasSprite.class)).bindTo(instance);
                    } catch (ReflectiveOperationException | LinkageError e) {
                        sodiumMark = null;
                    }
                    sodiumChecked = true;
                }
            }
        }
        java.lang.invoke.MethodHandle mark = sodiumMark;
        if (mark == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        TextureAtlas atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
        if (atlas == null) return;
        try {
            var sprite = ANIMATED.get(spriteId);
            if (sprite == null) {
                Identifier rl = Identifier.tryParse(spriteId);
                if (rl == null) return;
                var found = atlas.getSprite(rl);
                sprite = found.contents().getUniqueFrames().count() > 1 ? found : NOT_ANIMATED;
                ANIMATED.put(spriteId, sprite);
            }
            if (sprite != NOT_ANIMATED) mark.invoke((net.minecraft.client.renderer.texture.TextureAtlasSprite) sprite);
        } catch (Throwable e) {
            // not stitched yet, or Sodium changed its API: the sprite just does not animate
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
            Identifier rl = Identifier.tryParse(id);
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
