package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hook places of 1.12.2's {@code EntityRenderer.updateLightmap} and {@code WorldProviderHell.generateLightBrightnessTable}, replayed in 1.21's
 * {@code LightTexture.updateLightTexture} (mixin {@code LightTextureHook1122Mixin}). 1.21 keeps 1.12.2's numbers: the sky factor {@code 0.95 + 0.05}, and
 * the final {@code colour * 0.96 + 0.03} is its {@code lerp(0.75 grey, 0.04)}, which is the same formula. 1.7.10's {@code updateLightmap} has the same
 * steps, and its coremods patched the same points: the {@code _1710} places take their hooks (same keys or 1.7.10's own, 1.7.10 views of the world)
 * and run in the same code. Nothing here knows a mod.
 */
public final class CoremodLightmap1122 {
    private CoremodLightmap1122() {}

    private static final String LM = "net/minecraft/client/renderer/EntityRenderer.func_78472_g(F)V#";

    /**
     * A constant of the method and its repeats ({@code @2}...): 1.12.2 builds the three colour channels with the same numbers, each patched apart. The keys are
     * written out at every place: the loader's index of places reads them as constants of this class ({@code ShimIndexGenerator}).
     */
    private static Site constant(String label, String... keys) {
        return CoremodSites.site(label, new Class<?>[] {float.class}, keys).returns(float.class).plain();
    }

    public static final Site SKY_FACTOR = constant("lightmap sky factor (0.95)", LM + "const:0.95");
    public static final Site SKY_BASE = constant("lightmap sky base (0.05)", LM + "const:0.05");
    public static final Site COLOUR_FACTOR = constant("lightmap colour factor (0.96)", LM + "const:0.96", LM + "const:0.96@2",
            LM + "const:0.96@3", LM + "const:0.96@4", LM + "const:0.96@5", LM + "const:0.96@6");
    public static final Site COLOUR_BASE = constant("lightmap colour base (0.03)", LM + "const:0.03", LM + "const:0.03@2",
            LM + "const:0.03@3", LM + "const:0.03@4", LM + "const:0.03@5", LM + "const:0.03@6");
    /** The red and green of the sky's light, 1.7.10 to 1.12.2: {@code sky * 0.65 + 0.35}; 1.21 mixes the same share of white in. */
    public static final Site SKY_COLOUR_BASE = constant("lightmap sky colour base (0.35)", LM + "const:0.35", LM + "const:0.35@2",
            LM + "const:0.35@3", LM + "const:0.35@4");
    /** The gamma setting as the lightmap reads it. Value: the setting. */
    public static final Site GAMMA = CoremodSites.site("lightmap gamma", new Class<?>[] {float.class},
            LM + "after:getfield net/minecraft/client/settings/GameSettings.field_74333_Y F").returns(float.class).plain();
    /** True leaves out the End's own bright lightmap. */
    public static final Site NO_END_LIGHT = CoremodSites.site("lightmap without the End's light", new Class<?>[0],
            LM + "after:invokevirtual net/minecraft/world/DimensionType.func_186068_a()I").returns(boolean.class);
    /** WorldProviderHell.generateLightBrightnessTable, first thing: true leaves out the Nether's ambient light. */
    public static final Site NO_NETHER_LIGHT = CoremodSites.site("Nether brightness table left out", new Class<?>[0],
            "net/minecraft/world/WorldProviderHell.func_76556_a()V#head").returns(boolean.class);
    /** The finished lightmap (256 ARGB colours, index sky * 16 + block) before it is uploaded: the hook answers the colours. */
    public static final Site LIGHTMAP = CoremodSites.site("lightmap colours", new Class<?>[] {int[].class},
            LM + "after:getfield net/minecraft/client/renderer/EntityRenderer.field_78513_d Lnet/minecraft/client/renderer/texture/DynamicTexture;")
            .returns(int[].class);
    /** The same, told the colours, the block light flicker and the boss darkening (now, before). */
    public static final Site LIGHTMAP_DONE = CoremodSites.site("lightmap finished", new Class<?>[] {int[].class, float.class, float.class, float.class},
            LM + "after:aload 0").returns(void.class);

    /**
     * The finished colour of each lightmap texel, per channel, before 1.12.2 turned it into bytes: the hook answers a factor for it. Value: the world.
     * 1.21 applies the factors to the finished texels.
     */
    public static final Site TINT_RED = tint("lightmap red factor", "");
    public static final Site TINT_GREEN = tint("lightmap green factor", "@2");
    public static final Site TINT_BLUE = tint("lightmap blue factor", "@3");

    private static Site tint(String label, String repeat) {
        return CoremodSites.site(label, new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.world.World.class}, "=" + LM + "after:fstore 14" + repeat)
                .returns(float.class).plain();
    }

    /**
     * The same factors patched into 1.7.10's {@code updateLightmap}: the finished red, green and blue, each multiplied by a hook's answer before the bytes
     * (the hook list keys them by the {@code fconst_0} before them). Value: the world (1.7.10 view).
     */
    public static final Site TINT_RED_1710 = tint1710("lightmap red factor (1.7.10)", "");
    public static final Site TINT_GREEN_1710 = tint1710("lightmap green factor (1.7.10)", "@2");
    public static final Site TINT_BLUE_1710 = tint1710("lightmap blue factor (1.7.10)", "@3");

    private static Site tint1710(String label, String repeat) {
        return CoremodSites.site(label, new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.World.class}, "=" + LM + "after:fconst_0" + repeat)
                .returns(float.class).plain();
    }

    /**
     * 1.7.10's {@code updateLightmap}, the call of {@code World.getSunBrightness(1.0F)}: the hook answers in its place (the same key as 1.12.2's
     * {@code CoremodSites1122.WORLD_BRIGHTNESS}; this place binds the hooks that take 1.7.10's world). Value: the world.
     */
    public static final Site WORLD_BRIGHTNESS_1710 = CoremodSites.site("sun brightness of the lightmap (1.7.10)",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.World.class, float.class}, LM + "replace:func_72971_b(F)F").returns(float.class);

    private static final Class<?> RENDERER_1710 = legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class;

    /** 1.7.10's finished red, green and blue of a texel (0 to 1), before they became bytes: the hook answers the one to use. Values: the colour, the renderer. */
    public static final Site RED_1710 = local1710("red", LM + "local:11", float.class), GREEN_1710 = local1710("green", LM + "local:12", float.class),
            BLUE_1710 = local1710("blue", LM + "local:13", float.class);
    /** The bytes (0 to 255), after them. */
    public static final Site RED_BYTE_1710 = local1710("red byte", LM + "local:19", int.class), GREEN_BYTE_1710 = local1710("green byte", LM + "local:20", int.class),
            BLUE_BYTE_1710 = local1710("blue byte", LM + "local:21", int.class);

    private static Site local1710(String label, String key, Class<?> type) {
        return CoremodSites.site("lightmap " + label + " (1.7.10)", new Class<?>[] {type, RENDERER_1710}, key).returns(type).plain();
    }

    /** WorldProvider.dimensionId as 1.7.10's method reads it: 1 (the End) has a light of its own. Value: the number. */
    public static final Site DIMENSION_1710 = CoremodSites.site("lightmap's dimension (1.7.10)", new Class<?>[] {int.class},
            LM + "after:getfield net/minecraft/world/WorldProvider.field_76574_g I").returns(int.class).plain();
    /** The finished colours are in the renderer's {@code lightmapColors}, which the hook may write. Values: the renderer, the partial tick. */
    public static final Site COLOURS_1710 = CoremodSites.site("lightmap colours (1.7.10)", new Class<?>[] {RENDERER_1710, float.class},
            LM + "before:field_78513_d:Lnet/minecraft/client/renderer/texture/DynamicTexture;").returns(boolean.class);

    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<>();

    /** {@link #WORLD_BRIGHTNESS_1710}: the hook's brightness (a hook that asks the world itself gets the game's), or the game's. */
    public static float brightness1710(Level level, float brightness) {
        if (!WORLD_BRIGHTNESS_1710.listed() || !WORLD_BRIGHTNESS_1710.active() || IN_HOOK.get() != null) return brightness;
        IN_HOOK.set(Boolean.TRUE);
        try {
            return WORLD_BRIGHTNESS_1710.replace(brightness, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), 1.0F) instanceof Number n
                    ? n.floatValue() : brightness;
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("running a coremod hook on the lightmap", e);
            return brightness;
        } finally {
            IN_HOOK.remove();
        }
    }

    private static final boolean TINT_1710 = TINT_RED_1710.listed() || TINT_GREEN_1710.listed() || TINT_BLUE_1710.listed();

    private static final Site[] CHANNELS_1710 = {RED_1710, GREEN_1710, BLUE_1710, RED_BYTE_1710, GREEN_BYTE_1710, BLUE_BYTE_1710};
    private static final boolean LOCAL_1710 = java.util.Arrays.stream(CHANNELS_1710).anyMatch(Site::listed);

    private static final boolean ANY = LOCAL_1710 || DIMENSION_1710.listed() || COLOURS_1710.listed() || SKY_COLOUR_BASE.listed() || TINT_1710 || TINT_RED.listed() || TINT_GREEN.listed() || TINT_BLUE.listed() || SKY_FACTOR.listed() || SKY_BASE.listed() || COLOUR_FACTOR.listed() || COLOUR_BASE.listed() || GAMMA.listed()
            || NO_END_LIGHT.listed() || NO_NETHER_LIGHT.listed() || LIGHTMAP.listed() || LIGHTMAP_DONE.listed();

    /** Initialises the sites (so the start report sees their keys). */
    public static void touch() {
    }

    public static boolean any() {
        return ANY;
    }

    /** The answer of a constant site, or the constant. */
    public static float constant(Site site, float value) {
        if (!site.listed() || !site.active()) return value;
        try {
            return site.replace(null, value) instanceof Number n ? n.floatValue() : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    /**
     * 1.21's {@code lerp(c, t)} toward a grey: the factor and base the hooks answer for 1.12.2's {@code v * 0.96 + 0.03}, as {t, c}: {@code v * (1 - t) + c * t}.
     * Computed once per lightmap update.
     */
    public static float[] colourLerp() {
        float factor = constant(COLOUR_FACTOR, 0.96F), base = constant(COLOUR_BASE, 0.03F);
        float t = 1.0F - factor;
        if (Math.abs(t) < 1.0E-6F) return new float[] {0.0F, 0.75F}; // factor 1: no pull toward grey (a base alone has no 1.21 counterpart; left out)
        return new float[] {t, base / t};
    }

    public static float gamma(float value) {
        return constant(GAMMA, value);
    }

    public static boolean endLight(boolean forced) {
        if (forced && DIMENSION_1710.listed() && DIMENSION_1710.active() && DIMENSION_1710.modify(0, 1) instanceof Integer n && n != 1) return false;
        if (!forced || !NO_END_LIGHT.listed() || !NO_END_LIGHT.active()) return forced;
        Object[] a = NO_END_LIGHT.answer();
        return a == null || !Boolean.TRUE.equals(a[0]);
    }

    /** {@code getBrightness} without the dimension's ambient light, when the client is in the Nether and a hook leaves the Nether's table out. */
    public static float brightness(float value, int level) {
        if (!NO_NETHER_LIGHT.listed() || !NO_NETHER_LIGHT.active()) return value;
        var world = Minecraft.getInstance().level;
        if (world == null || world.dimension() != Level.NETHER) return value;
        Object[] a = NO_NETHER_LIGHT.answer();
        if (a == null || !Boolean.TRUE.equals(a[0])) return value;
        float f = level / 15.0F;
        return f / (4.0F - 3.0F * f); // 1.21's getBrightness with an ambient light of 0
    }

    /** Before the lightmap is uploaded: the hooks see (and may answer) the 256 colours. */
    public static void finished(NativeImage pixels, float flicker) {
        tint(pixels);
        if (LOCAL_1710) channels1710(pixels);
        if (COLOURS_1710.listed() && COLOURS_1710.active()) colours1710(pixels);
        if (!LIGHTMAP.listed() && !LIGHTMAP_DONE.listed()) return;
        if (!LIGHTMAP.active() && !LIGHTMAP_DONE.active()) return;
        try {
            int[] colours = new int[256];
            for (int sky = 0; sky < 16; sky++) for (int block = 0; block < 16; block++) colours[sky * 16 + block] = argb(pixels.getPixelRGBA(block, sky));
            int[] before = colours.clone();
            if (LIGHTMAP.active() && LIGHTMAP.replace(null, colours) instanceof int[] answer && answer.length == 256) colours = answer;
            if (LIGHTMAP_DONE.active()) {
                var renderer = Minecraft.getInstance().gameRenderer;
                LIGHTMAP_DONE.fire(colours, flicker, renderer.getDarkenWorldAmount(1.0F), renderer.getDarkenWorldAmount(0.0F));
            }
            for (int i = 0; i < 256; i++) if (colours[i] != before[i]) pixels.setPixelRGBA(i & 15, i >> 4, abgr(colours[i]));
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("running a coremod hook on the lightmap", e);
        }
    }

    /** {@link #TINT_RED} and the others: each texel's channels times the hooks' factors. */
    private static void tint(NativeImage pixels) {
        if (!TINT_RED.listed() && !TINT_GREEN.listed() && !TINT_BLUE.listed() && !TINT_1710) return;
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        try {
            float r = 1.0F, g = 1.0F, b = 1.0F;
            if (TINT_RED.listed() || TINT_GREEN.listed() || TINT_BLUE.listed()) {
                Object world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
                r = factor(TINT_RED, world);
                g = factor(TINT_GREEN, world);
                b = factor(TINT_BLUE, world);
            }
            if (TINT_1710) {
                Object world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
                r *= factor(TINT_RED_1710, world);
                g *= factor(TINT_GREEN_1710, world);
                b *= factor(TINT_BLUE_1710, world);
            }
            if (r == 1.0F && g == 1.0F && b == 1.0F) return;
            for (int sky = 0; sky < 16; sky++) {
                for (int block = 0; block < 16; block++) {
                    int abgr = pixels.getPixelRGBA(block, sky);
                    int red = channel(abgr & 0xFF, r), green = channel(abgr >> 8 & 0xFF, g), blue = channel(abgr >> 16 & 0xFF, b);
                    pixels.setPixelRGBA(block, sky, abgr & 0xFF000000 | blue << 16 | green << 8 | red);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("running a coremod hook on the lightmap", e);
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer renderer1710() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
    }

    /** {@link #RED_1710} and the others, for each texel, as 1.7.10 did them. */
    public static void channels1710(NativeImage pixels) {
        try {
            var renderer = renderer1710();
            boolean[] on = new boolean[CHANNELS_1710.length];
            for (int i = 0; i < on.length; i++) on[i] = CHANNELS_1710[i].listed() && CHANNELS_1710[i].active();
            for (int i = 0; i < 256; i++) {
                int abgr = pixels.getPixelRGBA(i & 15, i >> 4), out = abgr & 0xFF000000;
                for (int c = 0; c < 3; c++) {
                    int value = abgr >> c * 8 & 0xFF;
                    if (on[c] && CHANNELS_1710[c].modify(0, value / 255.0F, renderer) instanceof Number n && !Float.isNaN(n.floatValue())) value = (int) (n.floatValue() * 255.0F + 0.001F);
                    if (on[c + 3] && CHANNELS_1710[c + 3].modify(0, value, renderer) instanceof Number n) value = n.intValue();
                    out |= Math.max(0, Math.min(255, value)) << c * 8;
                }
                if (out != abgr) pixels.setPixelRGBA(i & 15, i >> 4, out);
            }
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("running a coremod hook on the lightmap", e);
        }
    }

    /** {@link #COLOURS_1710}: what the hook left in the renderer's colours is the lightmap. */
    private static void colours1710(NativeImage pixels) {
        try {
            var renderer = renderer1710();
            int[] colours = legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.mcc$get$lightmapColors(renderer), before = new int[256];
            for (int i = 0; i < 256; i++) colours[i] = before[i] = argb(pixels.getPixelRGBA(i & 15, i >> 4));
            COLOURS_1710.cancels(renderer, 1.0F); // (1.7.10 uploaded the picture after it in any case)
            for (int i = 0; i < 256; i++) if (colours[i] != before[i]) pixels.setPixelRGBA(i & 15, i >> 4, abgr(colours[i]));
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("running a coremod hook on the lightmap", e);
        }
    }

    private static float factor(Site site, Object world) {
        if (!site.listed() || !site.active()) return 1.0F;
        Object[] a = site.answer(world);
        return a != null && a[0] instanceof Float f && !f.isNaN() ? f : 1.0F;
    }

    private static int channel(int value, float factor) {
        return Math.max(0, Math.min(255, (int) (value * factor)));
    }

    private static int argb(int abgr) {
        return 0xFF000000 | (abgr & 0xFF) << 16 | (abgr >> 8 & 0xFF) << 8 | (abgr >> 16 & 0xFF);
    }

    private static int abgr(int argb) {
        return 0xFF000000 | (argb & 0xFF) << 16 | (argb >> 8 & 0xFF) << 8 | (argb >> 16 & 0xFF);
    }
}
