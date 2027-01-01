package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntBinaryOperator;

/**
 * The 256 light colours old mods read from {@code EntityRenderer.lightmapColors} (ARGB, index sky light * 16 + block light), to light what they draw with a
 * shader of their own. The old games wrote them into one array that stayed the same object; the modern game keeps them in an image. Arrays a mod asked for are
 * written again whenever the game has worked out its lightmap; nothing is done before one is asked for.
 */
public final class LightmapColours {
    private LightmapColours() {}

    /** The game's lightmap: its image. */
    public interface Source {
        NativeImage legacyconnector$lightPixels();
    }

    private static final CopyOnWriteArrayList<int[]> KEPT = new CopyOnWriteArrayList<>();

    /** Fills the array with the colours of now and keeps it current from here on. All bright where there is no lightmap yet. */
    public static int[] keep(int[] colours) {
        if (isKept(colours)) return colours;
        java.util.Arrays.fill(colours, 0xFFFFFFFF);
        KEPT.add(colours);
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game != null && game.gameRenderer != null && game.gameRenderer.lightTexture() instanceof Source source) {
            NativeImage pixels = source.legacyconnector$lightPixels();
            write(pixels::getPixelRGBA, colours);
        }
        return colours;
    }

    /** The array is no longer the game's (a mod put another in its place). */
    public static void drop(int[] colours) {
        KEPT.removeIf(kept -> kept == colours);
    }

    private static boolean isKept(int[] colours) {
        for (int[] kept : KEPT) if (kept == colours) return true;
        return false;
    }

    /** The game has a new lightmap. {@code pixels} answers the image's colour (ABGR) at block light, sky light. */
    public static void updated(IntBinaryOperator pixels) {
        for (int[] colours : KEPT) write(pixels, colours);
    }

    private static void write(IntBinaryOperator pixels, int[] colours) {
        for (int i = 0; i < Math.min(256, colours.length); i++) {
            int abgr = pixels.applyAsInt(i & 15, i >> 4);
            colours[i] = 0xFF000000 | (abgr & 0xFF) << 16 | abgr & 0xFF00 | abgr >> 16 & 0xFF;
        }
    }
}
