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

    /** The game's lightmap: its image, and the texture it is drawn with. */
    public interface Source {
        NativeImage legacyconnector$lightPixels();

        /** The OpenGL id of the lightmap's texture; 0 off the render thread. */
        int legacyconnector$lightTextureId();

        /** The name the lightmap's texture is registered under. */
        net.minecraft.resources.ResourceLocation legacyconnector$lightTextureName();

        /** Brings the image to the graphics card (later, when asked off the render thread). */
        void legacyconnector$uploadLight();
    }

    private static final CopyOnWriteArrayList<int[]> KEPT = new CopyOnWriteArrayList<>();

    /** Fills the array with the colours of now and keeps it current from here on. All bright where there is no lightmap yet. */
    public static int[] keep(int[] colours) {
        if (isKept(colours)) return colours;
        java.util.Arrays.fill(colours, 0xFFFFFFFF);
        KEPT.add(colours);
        Source source = LightmapColours.source.get();
        if (source != null) {
            NativeImage pixels = source.legacyconnector$lightPixels();
            write(pixels::getPixelRGBA, colours);
        }
        return colours;
    }

    private static Source game() {
        var game = net.minecraft.client.Minecraft.getInstance();
        return game != null && game.gameRenderer != null && game.gameRenderer.lightTexture() instanceof Source source ? source : null;
    }

    /** The game's lightmap, null while there is none; tests put one of their own here. */
    static java.util.function.Supplier<Source> source = LightmapColours::game;

    /** The OpenGL id of the lightmap the game draws with: mods bind it to light what they draw themselves. 0 while there is none. */
    public static int textureId() {
        Source source = LightmapColours.source.get();
        return source == null ? 0 : source.legacyconnector$lightTextureId();
    }

    /** The name of the lightmap's texture. */
    public static net.minecraft.resources.ResourceLocation textureName() {
        Source source = LightmapColours.source.get();
        return source == null ? net.minecraft.resources.ResourceLocation.withDefaultNamespace("dynamic/light_map_1") : source.legacyconnector$lightTextureName();
    }

    /** A mod changed the colours and uploads them: the game draws with them until it works out its next lightmap, as the old games did. */
    public static void show(int[] colours) {
        Source source = LightmapColours.source.get();
        if (source == null) return;
        NativeImage pixels = source.legacyconnector$lightPixels();
        for (int i = 0; i < Math.min(256, colours.length); i++) {
            int argb = colours[i];
            pixels.setPixelRGBA(i & 15, i >> 4, argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16);
        }
        source.legacyconnector$uploadLight();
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
