package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.kylebeep.legacyconnector.mixin.OverlayTextureAccessor;

/**
 * Hit colours other than vanilla's red. A 1.12.2 living renderer set the colour a hurt entity is blended with as the texture environment's
 * constant colour (Scape and Run: Parasites blinks green while a parasite adapts, purple once it did, grey when it takes nothing). The modern
 * entity shaders blend with a texel of the 16x16 overlay texture, of which vanilla reads rows 3 (hurt) and 10 (white flash) only: each such
 * colour takes one texel of the first three rows. So does the colour of a living renderer's own {@code getColorMultiplier} unless it is white: a
 * vertex colour can only darken, and a blue head under a red flash stayed blue.
 */
public final class HitTint {
    /** shortcut: 48 colours, the closest one is used past that; take rows 4 to 7 too if a mod fades its hit colour. */
    private static final int SLOTS = 48;
    private static final int[] COLORS = new int[SLOTS];
    private static int used;

    private HitTint() {}

    /** Overlay coordinates that blend an entity with the colour; {@code strength} is the colour's share, 0 to 1. -1 off the render thread. */
    public static int coords(float r, float g, float b, float strength) {
        Minecraft mc = Minecraft.getInstance();
        if (!RenderSystem.isOnRenderThread() || mc == null || mc.gameRenderer == null) return -1;
        // the shader's mix takes the share of the entity's own texture
        int abgr = channel(1.0F - strength) << 24 | channel(b) << 16 | channel(g) << 8 | channel(r);
        int slot = slot(abgr);
        if (slot == used) {
            DynamicTexture texture = ((OverlayTextureAccessor) mc.gameRenderer.overlayTexture()).legacyconnector$texture();
            NativeImage pixels = texture.getPixels();
            if (pixels == null) return -1;
            COLORS[used++] = abgr;
            pixels.setPixelRGBA(slot % 16, slot / 16, abgr);
            texture.upload();
        }
        return slot % 16 | slot / 16 << 16;
    }

    /** Vanilla's red of a hurt entity: its share in the overlay texture's red texel (alpha 178). */
    static final float HURT = 1.0F - 178.0F / 255.0F;

    /**
     * Red, green, blue and share of the one mix that does what the old game did in turn: the red of a hurt entity, then the ARGB colour over it, by its
     * alpha. The alpha goes in sixteenths, so a fading flash does not use up the texels. Null for white up to three quarters, which has texels of
     * vanilla's, and for no colour.
     */
    static float[] over(int argb, boolean hurt) {
        int alpha = argb >>> 24;
        if (alpha == 0 || (argb & 0xFFFFFF) == 0xFFFFFF && alpha <= 191) return null;
        float a = Math.max(1, Math.round(alpha / 255.0F * 16.0F)) / 16.0F, red = hurt ? HURT * (1.0F - a) : 0.0F, share = red + a;
        return new float[] {(red + a * (argb >> 16 & 255) / 255.0F) / share, a * (argb >> 8 & 255) / 255.0F / share, a * (argb & 255) / 255.0F / share, share};
    }

    private static int slot(int abgr) {
        int best = used, distance = Integer.MAX_VALUE;
        for (int i = 0; i < used; i++) {
            if (COLORS[i] == abgr) return i;
            int d = 0;
            for (int shift = 0; shift < 32; shift += 8) d += Math.abs((COLORS[i] >>> shift & 255) - (abgr >>> shift & 255));
            if (d < distance) {
                distance = d;
                best = i;
            }
        }
        return used < SLOTS ? used : best;
    }

    private static int channel(float v) {
        return Math.round(Math.max(0.0F, Math.min(1.0F, v)) * 255.0F);
    }
}
