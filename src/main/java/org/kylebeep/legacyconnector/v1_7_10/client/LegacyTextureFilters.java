package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.texture.AbstractTexture;

/**
 * The minification and magnification filters legacy code set on a texture with {@code glTexParameteri}. A modern draw sets a texture's
 * filter from its render type ({@link AbstractTexture#setFilter}: nearest unless the type blurs), so a filter a mod chose (GL_LINEAR for a
 * smooth overlay, a linear ramp) was reset to nearest at its first draw. The texture keeps what the legacy code set until the code sets
 * another value, as a GL 1.x texture object did. Render thread only.
 */
public final class LegacyTextureFilters {
    private LegacyTextureFilters() {}

    private static final int MIN = 0x2801, MAG = 0x2800;
    /** [min, mag], 0 where the legacy code set none. Weak: a texture that is released is forgotten with it. */
    private static final Map<AbstractTexture, int[]> SET = new WeakHashMap<>();

    public static void record(AbstractTexture texture, int pname, int param) {
        if (texture == null || pname != MIN && pname != MAG) return;
        SET.computeIfAbsent(texture, t -> new int[2])[pname == MIN ? 0 : 1] = param;
    }

    /** A copy of what the legacy code set for the texture, null for nothing. */
    public static int[] of(AbstractTexture texture) {
        int[] f = SET.get(texture);
        return f == null ? null : f.clone();
    }

    /** Puts back what {@link #of} answered. */
    public static void restore(AbstractTexture texture, int[] filters) {
        if (texture == null) return;
        if (filters == null) SET.remove(texture);
        else SET.put(texture, filters.clone());
    }

    /**
     * A dynamic texture was uploaded and is bound: TextureUtil.uploadTexture set it to nearest and to repeat each time (func_147954_b(false, false) and
     * setTextureClamped(false); setTextureBlurMipmap in 1.12.2), so what the code had set before is gone. Takes an
     * Object: a dedicated server refuses the game's texture classes, and would load them to check a call from the old class.
     */
    public static void uploaded(Object texture) {
        forget((AbstractTexture) texture);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(0x0DE1, 0x2802, 0x2901);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(0x0DE1, 0x2803, 0x2901);
    }

    static void forget(AbstractTexture texture) {
        SET.remove(texture);
        if (texture instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture.Modern modern) modern.mcc$linear = false;
    }

    /** The bound texture, when it is one of the game's atlases, has no filter of a mod any more. */
    public static void forgetBoundAtlas() {
        if (SET.isEmpty() || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        if (RenderContext.bindCurrentTextureToGl() instanceof net.minecraft.client.renderer.texture.TextureAtlas atlas) SET.remove(atlas);
    }

    /** After {@code setFilter} (the texture is bound): the legacy filters again. */
    public static void reapply(AbstractTexture texture) {
        if (SET.isEmpty()) return;
        int[] f = SET.get(texture);
        if (f == null) return;
        if (f[0] != 0) com.mojang.blaze3d.platform.GlStateManager._texParameter(0x0DE1, MIN, f[0]);
        if (f[1] != 0) com.mojang.blaze3d.platform.GlStateManager._texParameter(0x0DE1, MAG, f[1]);
    }

    /** The textures whose .mcmeta file asks for a linear filter. Weak like the map above; a texture may load on another thread. */
    private static final java.util.Set<AbstractTexture> BLURRED = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new WeakHashMap<>()));

    /** What the .mcmeta of a texture that is loading says ({@code "texture": {"blur": true}}). */
    public static void file(AbstractTexture texture, boolean blur) {
        if (blur) BLURRED.add(texture);
        else BLURRED.remove(texture);
    }

    static boolean isBlurred(AbstractTexture texture) {
        return !BLURRED.isEmpty() && BLURRED.contains(texture);
    }

    /**
     * For a legacy draw, after its render type set the filter to nearest: the file's linear filter, which 1.7.10 and 1.12.2 set once when the texture was
     * loaded (SimpleTexture.loadTexture) and nothing took away. A filter the legacy code set itself goes first ({@link #reapply} follows every setFilter).
     */
    static void applyFile(net.minecraft.resources.ResourceLocation location) {
        if (BLURRED.isEmpty()) return;
        AbstractTexture texture = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(location);
        if (isBlurred(texture)) texture.setFilter(true, false);
    }
}
