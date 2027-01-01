package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraftforge.client.IRenderHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sky, fog, clouds and weather of 1.12.2 mod dimensions: asks the dimension's legacy {@code WorldProvider} (the 1.7.10 twin is
 * {@code LegacyDimensionEffects}). Only what the provider's class overrides takes effect, and a legacy renderer that fails is dropped
 * for that dimension (the vanilla one is drawn instead).
 */
public final class LegacyDimensionEffects1122 extends DimensionSpecialEffects {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions1122");
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    /** Another world has other data for its dimensions: what failed in the last one gets a try of its own. */
    public static void connected() {
        FAILED.clear();
    }

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private static final java.util.Map<String, Boolean> OVERRIDES = new ConcurrentHashMap<>();
    /** A provider's own sky colour may call the default, which asks the game again: answer that one vanilla. */
    private static final ThreadLocal<Boolean> IN_HOOK = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public LegacyDimensionEffects1122() {
        super(128.0F, true, SkyType.NORMAL, false, false);
    }

    private static WorldProvider provider() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(level.effects() instanceof LegacyDimensionEffects1122) || Dimensions1122.idOf(level.dimension().location()) == null) return null;
        try {
            return World.mcc$get$provider(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The provider a mod gave the Overworld, the Nether or the End, which keep the game's own effects; null otherwise. What it does not override stays the game's. */
    private static WorldProvider replaced() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || Dimensions1122.idOf(level.dimension().location()) != null || !Dimensions1122.ofAMod(level)) return null;
        try {
            return World.mcc$get$provider(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The mod's provider of the level the player is in, in a mod's dimension or in the game's; null where the game's own is. */
    private static WorldProvider asked() {
        WorldProvider p = provider();
        return p != null ? p : replaced();
    }

    /** {@link #replaced()} when it overrides this method and has not failed in it. */
    private static WorldProvider replaced(String method, Class<?>... params) {
        if (IN_HOOK.get()) return null;
        WorldProvider p = replaced();
        return p == null || FAILED.contains(p.getClass().getName() + ":" + method) || !overrides(p, method, params) ? null : p;
    }

    /** The fog colour of a provider that took the place of the game's ({@code ProviderFogMixin}). */
    public static Vec3 replacedFogColor(ClientLevel level, float partialTick, Vec3 current) {
        WorldProvider p = replaced("getFogColor", float.class, float.class);
        if (p == null) return current;
        try {
            var legacy = p.getFogColor(level.getTimeOfDay(partialTick), partialTick);
            return legacy == null ? current : vec(legacy);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "getFogColor", e);
            return current;
        }
    }

    /** Whether fog is close at a place, the same way. */
    public static boolean replacedFoggy(boolean current, int x, int z) {
        WorldProvider p = replaced("doesXZShowFog", int.class, int.class);
        if (p == null) return current;
        try {
            return p.doesXZShowFog(x, z);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "doesXZShowFog", e);
            return current;
        }
    }

    /** The glow of sunrise and sunset, the same way (null: none). */
    public static float[] replacedSunrise(float[] current, float timeOfDay, float partialTick) {
        WorldProvider p = replaced("calcSunriseSunsetColors", float.class, float.class);
        if (p == null) return current;
        try {
            return p.calcSunriseSunsetColors(timeOfDay, partialTick);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "calcSunriseSunsetColors", e);
            return current;
        }
    }

    /** The height of the clouds, the same way. */
    public static float replacedCloudHeight(float current) {
        WorldProvider p = replaced("getCloudHeight");
        if (p == null) return org.kylebeep.legacyconnector.v1_12_2.dimension.TypeLooks1122.cloudHeight(Minecraft.getInstance().level, current);
        try {
            return p.getCloudHeight();
        } catch (RuntimeException | LinkageError e) {
            fail(p, "getCloudHeight", e);
            return current;
        }
    }

    /** The provider of a level that has the game's own effects, once a mod gave any provider a renderer; null otherwise. Mods' dimensions have these effects, which ask their provider. */
    private static WorldProvider hosted(ClientLevel level) {
        if (!WorldProvider.mcc$anyRenderer || level == null || level.effects() instanceof LegacyDimensionEffects1122
                || level.effects() instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects) return null;
        try {
            return World.mcc$get$provider(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static IRenderHandler usable(WorldProvider p, String what, IRenderHandler handler) {
        return handler == null || handler == drawing || FAILED.contains(p.getClass().getName() + ":" + what) ? null : handler;
    }

    /** The sky renderer a mod gave the Overworld, Nether or End, drawn instead of the game's sky; false when there is none. */
    public static boolean hostedSky(ClientLevel level, float partialTick, Matrix4f modelView, Runnable setupFog) {
        WorldProvider p = hosted(level);
        IRenderHandler handler = p == null ? null : usable(p, "sky", p.getSkyRenderer());
        if (handler == null) return false;
        setupFog.run();
        return draw(p, "sky", handler, level, partialTick, modelView, RenderContext.KIND_SKY);
    }

    public static boolean hostedClouds(ClientLevel level, float partialTick, Matrix4f modelView) {
        WorldProvider p = hosted(level);
        IRenderHandler handler = p == null ? null : usable(p, "clouds", p.getCloudRenderer());
        return handler != null && draw(p, "clouds", handler, level, partialTick, modelView, RenderContext.KIND_WORLD);
    }

    public static boolean hostedWeather(ClientLevel level, float partialTick) {
        WorldProvider p = hosted(level);
        IRenderHandler handler = p == null ? null : usable(p, "weather", p.getWeatherRenderer());
        return handler != null && draw(p, "weather", handler, level, partialTick, new Matrix4f(), RenderContext.KIND_WORLD);
    }

    /** The renderer that draws now: one that asks for the game's sky ({@code RenderGlobal.renderSky}) while it is still set gets that, not itself. */
    private static IRenderHandler drawing;

    private static boolean overrides(WorldProvider p, String name, Class<?>... params) {
        return OVERRIDES.computeIfAbsent(p.getClass().getName() + "#" + name, k -> {
            try {
                return LegacyBlockAdapter.overrides(p, name, params);
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        });
    }

    private static Vec3 vec(legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d v) {
        return new Vec3(v.x, v.y, v.z);
    }

    /** The sky colour a provider's {@code getSkyColor} overrides (from ClientLevelSkyColorMixin); the game's colour otherwise. */
    public static Vec3 skyColor(ClientLevel level, Vec3 current, float partialTick) {
        if (IN_HOOK.get() || level != Minecraft.getInstance().level) return current;
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":skyColor")
                || !overrides(p, "getSkyColor", legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, float.class)) return current;
        IN_HOOK.set(Boolean.TRUE);
        try {
            var cam = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(Minecraft.getInstance().getCameraEntity());
            var legacy = p.getSkyColor(cam, partialTick);
            return legacy == null ? current : vec(legacy);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "skyColor", e);
            return current;
        } finally {
            IN_HOOK.set(Boolean.FALSE);
        }
    }

    /** After the game's own sky: the plane below the horizon in the sky's colour, for a provider whose {@code isSkyColored} is false ({@code LowerSky}). */
    public static void lowerSky(net.neoforged.neoforge.client.event.RenderLevelStageEvent e) {
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":isSkyColored") || !overrides(p, "isSkyColored")) return;
        try {
            if (p.isSkyColored() || !p.isSurfaceWorld() || p.getSkyRenderer() != null) return;
        } catch (RuntimeException | LinkageError failure) {
            fail(p, "isSkyColored", failure);
            return;
        }
        org.kylebeep.legacyconnector.client.LowerSky.draw(e);
    }

    /** How fast the fog darkens towards the bottom of the world, for a provider that overrides {@code getVoidFogYFactor} (1: no dark below floating land). */
    public static float voidFogFactor(float current) {
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":voidFog") || !overrides(p, "getVoidFogYFactor")) {
            return org.kylebeep.legacyconnector.v1_12_2.dimension.TypeLooks1122.voidFogFactor(Minecraft.getInstance().level, current);
        }
        try {
            return (float) p.getVoidFogYFactor();
        } catch (RuntimeException | LinkageError e) {
            fail(p, "voidFog", e);
            return current;
        }
    }

    /**
     * The brightness of a light level, in the light map and for the darkened screen edges: from the provider's own table ({@code generateLightBrightnessTable}, which The Betweenlands also fills anew
     * each tick by the player's height). The dimension type has only the brightness of level 0 of it.
     */
    public static float lightBrightness(int light, float current) {
        WorldProvider p = provider();
        if (p == null) {
            p = replaced();
            if (p != null && !overrides(p, "generateLightBrightnessTable")) return current; // the game's own is the same
        }
        float[] table = p == null ? null : p.getLightBrightnessTable();
        // a table nobody filled is all dark
        if (table == null || light < 0 || light >= table.length || !(table[table.length - 1] > 0.0F)) return current;
        return Float.isFinite(table[light]) ? table[light] : current;
    }

    /**
     * How bright the light map takes the sky to be, from a provider that overrides {@code getSunBrightness} (The Betweenlands: nothing while its Rift is
     * closed). The old versions' {@code EntityRenderer.updateLightmap} asked the world for it, and Forge's world its provider.
     */
    public static float sunBrightness(ClientLevel level, float current, float partialTick) {
        if (IN_HOOK.get() || level != Minecraft.getInstance().level) return current;
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":sunBrightness") || !overrides(p, "getSunBrightness", float.class)) return current;
        IN_HOOK.set(Boolean.TRUE);
        try {
            float sun = p.getSunBrightness(partialTick);
            return Float.isFinite(sun) ? sun : current;
        } catch (RuntimeException | LinkageError e) {
            fail(p, "sunBrightness", e);
            return current;
        } finally {
            IN_HOOK.set(Boolean.FALSE);
        }
    }

    /** The star brightness a provider overrides (from the mixin). */
    public static float starBrightness(ClientLevel level, float current, float partialTick) {
        if (IN_HOOK.get() || level != Minecraft.getInstance().level) return current;
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":starBrightness") || !overrides(p, "getStarBrightness", float.class)) return current;
        IN_HOOK.set(Boolean.TRUE);
        try {
            return p.getStarBrightness(partialTick);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "starBrightness", e);
            return current;
        } finally {
            IN_HOOK.set(Boolean.FALSE);
        }
    }

    @Override
    public SkyType skyType() {
        WorldProvider p = provider();
        try {
            return p != null && !p.hasSkyLight() && !p.isSurfaceWorld() ? SkyType.NONE : SkyType.NORMAL;
        } catch (RuntimeException | LinkageError e) {
            return SkyType.NORMAL;
        }
    }

    @Override
    public float getCloudHeight() {
        WorldProvider p = provider();
        if (p == null) return super.getCloudHeight();
        try {
            if (p.getCloudRenderer() == null && !p.isSurfaceWorld()) return Float.NaN;
            return p.getCloudHeight();
        } catch (RuntimeException | LinkageError e) {
            return super.getCloudHeight();
        }
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        Vec3 vanilla = fogColor.multiply(brightness * 0.94F + 0.06F, brightness * 0.94F + 0.06F, brightness * 0.91F + 0.09F);
        WorldProvider p = provider();
        if (p == null || !overrides(p, "getFogColor", float.class, float.class)) return vanilla;
        try {
            float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            var legacy = p.getFogColor(Minecraft.getInstance().level.getTimeOfDay(partial), partial);
            if (legacy != null) return vec(legacy);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "getFogColor", e);
        }
        return vanilla;
    }

    /** The sunrise and sunset glow of a provider that overrides {@code calcSunriseSunsetColors} (null: a world without one). */
    @Override
    public float[] getSunriseColor(float timeOfDay, float partialTick) {
        WorldProvider p = provider();
        if (p == null || FAILED.contains(p.getClass().getName() + ":calcSunriseSunsetColors")
                || !overrides(p, "calcSunriseSunsetColors", float.class, float.class)) return super.getSunriseColor(timeOfDay, partialTick);
        try {
            return p.calcSunriseSunsetColors(timeOfDay, partialTick);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "calcSunriseSunsetColors", e);
            return super.getSunriseColor(timeOfDay, partialTick);
        }
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        WorldProvider p = provider();
        if (p == null) return false;
        try {
            return p.doesXZShowFog(x, z);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelView, Camera camera, Matrix4f projection, boolean foggy,
            Runnable setupFog) {
        WorldProvider p = provider();
        IRenderHandler handler = p == null || FAILED.contains(p.getClass().getName() + ":sky") ? null : p.getSkyRenderer();
        if (p != null && REPORTED.add(p.getClass().getName())) {
            LOG.info("Sky of {} ({}): legacy sky renderer {}", level.dimension().location(), p.getClass().getName(),
                    handler == null ? "none (the vanilla sky is drawn, coloured by the provider)" : handler.getClass().getName());
        }
        if (handler == null || handler == drawing) return false;
        setupFog.run();
        return draw(p, "sky", handler, level, partialTick, modelView, RenderContext.KIND_SKY);
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack pose, double camX, double camY, double camZ, Matrix4f modelView,
            Matrix4f projection) {
        WorldProvider p = provider();
        IRenderHandler handler = p == null || FAILED.contains(p.getClass().getName() + ":clouds") ? null : p.getCloudRenderer();
        if (handler == null) return false;
        return draw(p, "clouds", handler, level, partialTick, modelView, RenderContext.KIND_WORLD);
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture light, double camX, double camY, double camZ) {
        WorldProvider p = provider();
        IRenderHandler handler = p == null || FAILED.contains(p.getClass().getName() + ":weather") ? null : p.getWeatherRenderer();
        if (handler == null) return false;
        return draw(p, "weather", handler, level, partialTick, new Matrix4f(), RenderContext.KIND_WORLD);
    }

    private static boolean draw(WorldProvider p, String what, IRenderHandler handler, ClientLevel level, float partialTick, Matrix4f modelView, int kind) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        PoseStack pose = org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.handlerPose(
                org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.handlerMatrix(what, modelView), WorldFrame1122.origin(camera, partialTick), camera.getPosition());
        var buffers = mc.renderBuffers().bufferSource();
        RenderContext.beginWorld(pose, buffers, LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, kind);
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.enterOldState(what, camera.getEntity().getEyeY(), true);
        IRenderHandler outer = drawing;
        drawing = handler;
        try {
            handler.render(partialTick, (legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level),
                    legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
            return true;
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            fail(p, what, e);
            return false;
        } finally {
            drawing = outer;
            RenderContext.end();
            buffers.endBatch();
        }
    }

    private static void fail(WorldProvider p, String what, Throwable e) {
        if (FAILED.add(p.getClass().getName() + ":" + what)) {
            LOG.warn("The legacy {} of dimension {} failed; the vanilla one is used instead: {}", what, p.getClass().getName(), e.toString());
        }
    }
}
