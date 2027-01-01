package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraftforge.client.IRenderHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sky, fog, clouds and weather of mod dimensions: asks the legacy {@code WorldProvider} of the dimension the player is in.
 * Only what the provider's class overrides takes effect (a provider that keeps vanilla's fog colour keeps the biome fog),
 * and a legacy renderer that fails is dropped for that dimension (the vanilla sky is drawn instead).
 */
public final class LegacyDimensionEffects extends DimensionSpecialEffects {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    /** Another world has other data for its dimensions: what failed in the last one gets a try of its own. */
    public static void connected() {
        FAILED.clear();
    }

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    public LegacyDimensionEffects() {
        super(128.0F, true, SkyType.NORMAL, false, false);
    }

    /** The provider of the level the player is in, when it is a mod dimension; null otherwise. */
    static WorldProvider provider() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(level.effects() instanceof LegacyDimensionEffects) || LegacyDimensions.idOf(level.dimension().location()) == null) return null;
        try {
            return World.mcc$get$provider(World.mcc$wrap(level));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The provider a mod gave the Overworld, the Nether or the End, which keep the game's own effects; null otherwise. What it does not override stays the game's. */
    private static WorldProvider replaced() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || LegacyDimensions.idOf(level.dimension().location()) != null || !LegacyDimensions.ofAMod(level)) return null;
        try {
            return World.mcc$get$provider(World.mcc$wrap(level));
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
        return p == null || FAILED.contains(p.getClass().getName() + ":" + method) || !overridesCached(p, method, params) ? null : p;
    }

    /** The fog colour of a provider that took the place of the game's ({@code ProviderFogMixin}). */
    public static Vec3 replacedFogColor(ClientLevel level, float partialTick, Vec3 current) {
        WorldProvider p = replaced("getFogColor", float.class, float.class);
        if (p == null) return current;
        try {
            var legacy = p.getFogColor(level.getTimeOfDay(partialTick), partialTick);
            return legacy == null ? current : new Vec3(legacy.xCoord, legacy.yCoord, legacy.zCoord);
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
        if (p == null) return org.kylebeep.legacyconnector.v1_7_10.dimension.TypeLooks1710.cloudHeight(Minecraft.getInstance().level, current);
        try {
            return p.getCloudHeight();
        } catch (RuntimeException | LinkageError e) {
            fail(p, "getCloudHeight", e);
            return current;
        }
    }

    /** The provider of a level that has the game's own effects, once a mod gave any provider a renderer; null otherwise. Mods' dimensions have these effects, which ask their provider. */
    private static WorldProvider hosted(ClientLevel level) {
        if (!WorldProvider.mcc$anyRenderer || level == null || level.effects() instanceof LegacyDimensionEffects || level.effects() instanceof org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122) return null;
        try {
            return World.mcc$get$provider(World.mcc$wrap(level));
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
        try {
            return LegacyBlockAdapter.overrides(p, name, params);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static final java.util.Map<String, Boolean> OVERRIDES = new ConcurrentHashMap<>();
    /** The provider's own sky colour / star brightness may call the default, which asks the game again: answer that one vanilla. */
    private static final ThreadLocal<Boolean> IN_HOOK = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static boolean overridesCached(WorldProvider p, String name, Class<?>... params) {
        return OVERRIDES.computeIfAbsent(p.getClass().getName() + "#" + name, k -> overrides(p, name, params));
    }

    /**
     * The sky colour a mod dimension's provider overrides {@code getSkyColor} with (Galacticraft's planets colour their own
     * sky), called from {@code ClientLevelSkyColorMixin}; the game's colour otherwise.
     */
    public static Vec3 skyColor(ClientLevel level, Vec3 current, float partialTick) {
        if (IN_HOOK.get() || level != Minecraft.getInstance().level) return current;
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":skyColor") || !overridesCached(p, "getSkyColor",
                legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, float.class)) return current;
        IN_HOOK.set(Boolean.TRUE);
        try {
            var legacy = p.getSkyColor(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(Minecraft.getInstance().getCameraEntity()), partialTick);
            return legacy == null ? current : new Vec3(legacy.xCoord, legacy.yCoord, legacy.zCoord);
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
        if (p == null || FAILED.contains(p.getClass().getName() + ":isSkyColored") || !overridesCached(p, "isSkyColored")) return;
        try {
            if (p.isSkyColored() || !p.isSurfaceWorld() || p.getSkyRenderer() != null) return;
        } catch (RuntimeException | LinkageError failure) {
            fail(p, "isSkyColored", failure);
            return;
        }
        org.kylebeep.legacyconnector.client.LowerSky.draw(e);
    }

    /** {@link #provider} if the bottom of its dimension has the old dark particles and close fog; null otherwise. */
    static WorldProvider withVoidFog() {
        WorldProvider p = provider();
        if (p == null || FAILED.contains(p.getClass().getName() + ":voidParticles")) return null;
        try {
            return p.getWorldHasVoidParticles() ? p : null;
        } catch (RuntimeException | LinkageError e) {
            fail(p, "voidParticles", e);
            return null;
        }
    }

    /** How fast the fog darkens towards the bottom of the world, for a provider that overrides {@code getVoidFogYFactor} (1: no dark below floating land). */
    public static float voidFogFactor(float current) {
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":voidFog") || !overridesCached(p, "getVoidFogYFactor")) {
            return org.kylebeep.legacyconnector.v1_7_10.dimension.TypeLooks1710.voidFogFactor(Minecraft.getInstance().level, current);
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
            if (p != null && !overridesCached(p, "generateLightBrightnessTable")) return current; // the game's own is the same
        }
        float[] table = p == null ? null : p.lightBrightnessTable;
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
        if (p == null || FAILED.contains(p.getClass().getName() + ":sunBrightness") || !overridesCached(p, "getSunBrightness", float.class)) return current;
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

    /** The star brightness a provider overrides {@code getStarBrightness} with (a planet with always-visible stars), from the mixin. */
    public static float starBrightness(ClientLevel level, float current, float partialTick) {
        if (IN_HOOK.get() || level != Minecraft.getInstance().level) return current;
        WorldProvider p = asked();
        if (p == null || FAILED.contains(p.getClass().getName() + ":starBrightness") || !overridesCached(p, "getStarBrightness", float.class)) return current;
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
        return p != null && p.hasNoSky ? SkyType.NONE : SkyType.NORMAL;
    }

    /**
     * 1.7.10 drew vanilla clouds only in surface worlds ({@code RenderGlobal.renderClouds}); NaN tells the game (and Sodium)
     * to draw none. Thaumcraft's Outer Lands puts its cloud height at 1 and relies on that: its clouds floated under the maze.
     */
    private static boolean vanillaCloudsHidden(WorldProvider p) {
        try {
            return p.getCloudRenderer() == null && !p.isSurfaceWorld();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    public float getCloudHeight() {
        WorldProvider p = provider();
        if (p == null) return super.getCloudHeight();
        if (vanillaCloudsHidden(p)) return Float.NaN;
        try {
            return p.getCloudHeight();
        } catch (RuntimeException | LinkageError e) {
            return super.getCloudHeight();
        }
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        WorldProvider p = provider();
        // asked every frame: the reflective override check is cached and a provider whose fog colour failed is not asked again (an exception per frame)
        if (p == null || FAILED.contains(p.getClass().getName() + ":getFogColor") || !overridesCached(p, "getFogColor", float.class, float.class)) return fogColor.multiply(brightness * 0.94F + 0.06F, brightness * 0.94F + 0.06F, brightness * 0.91F + 0.09F);
        try {
            float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            var legacy = p.getFogColor(Minecraft.getInstance().level.getTimeOfDay(partial), partial);
            if (legacy != null) return new Vec3(legacy.xCoord, legacy.yCoord, legacy.zCoord);
        } catch (RuntimeException | LinkageError e) {
            fail(p, "getFogColor", e);
        }
        return fogColor.multiply(brightness * 0.94F + 0.06F, brightness * 0.94F + 0.06F, brightness * 0.91F + 0.09F);
    }

    /**
     * The sunrise and sunset glow a provider overrides {@code calcSunriseSunsetColors} with (a planet without dawn returns null, a red
     * world tints it): 1.7.10's sky renderer asked the provider with the celestial angle, which is the {@code timeOfDay} handed in here.
     */
    @Override
    public float[] getSunriseColor(float timeOfDay, float partialTick) {
        WorldProvider p = provider();
        if (p == null || FAILED.contains(p.getClass().getName() + ":calcSunriseSunsetColors")
                || !overridesCached(p, "calcSunriseSunsetColors", float.class, float.class)) return super.getSunriseColor(timeOfDay, partialTick);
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
            LOG.info("Sky of dimension {} ({}): legacy sky renderer {}, cloud renderer {}, hasNoSky {}", org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.label(p.dimensionId), p.getClass().getName(),
                    handler == null ? "none (the vanilla sky is drawn)" : handler.getClass().getName(), p.getCloudRenderer() == null ? "none" : "set", p.hasNoSky);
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
        if (handler == null) return p != null && vanillaCloudsHidden(p);
        return draw(p, "clouds", handler, level, partialTick, modelView, RenderContext.KIND_WORLD);
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture light, double camX, double camY, double camZ) {
        WorldProvider p = provider();
        IRenderHandler handler = p == null || FAILED.contains(p.getClass().getName() + ":weather") ? null : p.getWeatherRenderer();
        if (handler == null) return false;
        return draw(p, "weather", handler, level, partialTick, new Matrix4f(), RenderContext.KIND_WORLD);
    }

    /** Runs a legacy renderer against the current camera matrix; the geometry it draws is flushed right away. */
    private static boolean draw(WorldProvider p, String what, IRenderHandler handler, ClientLevel level, float partialTick, Matrix4f modelView,
            int kind) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        PoseStack pose = handlerPose(handlerMatrix(what, modelView), RenderEvents1710.legacyOrigin(partialTick), camera);
        var buffers = mc.renderBuffers().bufferSource();
        RenderContext.beginWorld(pose, buffers, LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, kind);
        enterOldState(what, mc.gameRenderer.getMainCamera().getEntity().getEyeY(), false);
        IRenderHandler outer = drawing;
        drawing = handler;
        try {
            handler.render(partialTick, (WorldClient) World.mcc$wrap(level), legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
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

    /**
     * The state the old game called a sky, cloud or weather renderer in (renderWorld of 1.7.10, renderWorldPass of 1.12.2): culling on, GL lighting and the
     * lightmap off; the weather without depth writes; the sky, and clouds seen from below 128, still under the alpha limit 0.5 the frame began with.
     * {@code skyFog}: 1.12.2's setupFog switched GL_FOG on before the sky, 1.7.10's only set its values and the frame before had left it off.
     */
    public static void enterOldState(String what, double eyeY, boolean skyFog) {
        RenderContext.disableLightmap(); // and GL lighting
        RenderContext.startCulled();
        if (what.equals("weather")) RenderContext.setDepthWrite(false);
        else if (what.equals("sky") || eyeY < 128.0) RenderContext.setAlphaFunc(516, 0.5F);
        if (what.equals("sky")) RenderContext.setFog(skyFog);
    }

    /**
     * The matrix a legacy renderer starts from. 1.7.10 ran the sky, cloud and weather renderers with the camera's rotation already on the
     * modelview stack. Geometry batched through a render type is drawn with the game's current modelview matrix on top of the pose stack,
     * and from the cloud pass on that matrix already holds the camera rotation (the sky pass runs before it is pushed), so applying
     * the rotation to the pose as well turned it twice: clouds swung around against the camera. The rotation goes into the pose only
     * when the game's own matrix does not hold it.
     */
    public static Matrix4f handlerMatrix(String what, Matrix4f modelView) {
        Matrix4f game = com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix();
        boolean holds = !isIdentityRotation(game);
        if (DEBUG && !isIdentityRotation(modelView) && DEBUG_SEEN.add(what)) LOG.info("Legacy {} renderer: game modelview {} camera matrix {} (game holds the rotation: {})", what, game, modelView, holds);
        return holds ? new Matrix4f() : modelView;
    }

    /**
     * The pose a sky, cloud or weather renderer of a mod starts with. renderWorld of 1.7.10 and renderWorldPass of 1.12.2 set the camera up once and ran them in the same
     * place as the rest of the world: {@code origin} is the view entity's, not the camera's. {@code start} is the camera's turn, or nothing when the game's own matrix has it.
     */
    public static PoseStack handlerPose(Matrix4f start, Vec3 origin, Vec3 camera) {
        PoseStack pose = new PoseStack();
        pose.last().pose().set(start);
        RenderEvents1710.toOrigin(pose, origin, camera);
        return pose;
    }

    private static final boolean DEBUG = org.kylebeep.legacyconnector.core.flags.Flags.SKY_DIAG.on();
    private static final Set<String> DEBUG_SEEN = ConcurrentHashMap.newKeySet();

    private static boolean isIdentityRotation(Matrix4f m) {
        return Math.abs(m.m00() - 1) < 1.0E-4F && Math.abs(m.m11() - 1) < 1.0E-4F && Math.abs(m.m22() - 1) < 1.0E-4F
                && Math.abs(m.m01()) < 1.0E-4F && Math.abs(m.m02()) < 1.0E-4F && Math.abs(m.m10()) < 1.0E-4F && Math.abs(m.m12()) < 1.0E-4F
                && Math.abs(m.m20()) < 1.0E-4F && Math.abs(m.m21()) < 1.0E-4F;
    }

    private static void fail(WorldProvider p, String what, Throwable e) {
        if (FAILED.add(p.getClass().getName() + ":" + what)) {
            LOG.warn("The legacy {} of dimension {} ({}) failed; the vanilla one is used instead: {}", what, p.dimensionId, p.getClass().getName(), e.toString());
        }
    }
}
