package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import net.minecraft.world.level.biome.Biome.Precipitation;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_12_2.client.WorldFrame1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Places of Minecraft 1.12.2's weather, fog and sky drawing, for mods with a weather of their own (most reach them by mixins, see the loader's
 * {@code VanillaMixinHooks}). Client only; nothing here knows a mod.
 */
public final class CoremodSitesWeather1122 {
    private CoremodSitesWeather1122() {}

    private static final String ER = "net/minecraft/client/renderer/EntityRenderer.";

    /** EntityRenderer.renderRainSnow, last thing: draws in the world after the rain. Value: the partial tick. */
    public static final Site RAIN_DRAWN = CoremodSites.site("after the rain and snow are drawn", new Class<?>[] {float.class},
            ER + "func_78474_d(F)V#tail").returns(void.class);
    /** EntityRenderer.setupFog, last thing: sets the fog with GL calls. Values: the start coordinate (-1 for the sky), the partial tick, the entity renderer. */
    public static final Site FOG_SET = CoremodSites.site("after the fog is set", new Class<?>[] {int.class, float.class, Object.class},
            ER + "func_78468_a(IF)V#tail").returns(void.class);
    /** EntityRenderer.renderRainSnow, whether the biome has rain. Value: the biome. */
    public static final Site BIOME_RAINS = CoremodSites.site("biome rain, drawing", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.class},
            ER + "func_78474_d(F)V#replace:func_76738_d()Z").returns(boolean.class);
    /** EntityRenderer.renderRainSnow, whether the biome has snow. Value: the biome. */
    public static final Site BIOME_SNOWS = CoremodSites.site("biome snow, drawing", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.class},
            ER + "func_78474_d(F)V#replace:func_76746_c()Z").returns(boolean.class);
    /** RenderGlobal.renderSky, the colours of the sunrise and sunset glow (null: none). Values: the world's provider, the celestial angle, the partial tick. */
    public static final Site SUNRISE = CoremodSites.site("sunrise and sunset glow", new Class<?>[] {WorldProvider.class, float.class, float.class},
            "net/minecraft/client/renderer/RenderGlobal.func_174976_a(FI)V#replace:func_76560_a(FF)[F").returns(float[].class);

    static void touch() {}

    /**
     * The rain and snow of this frame are drawn: the hooks draw from the view entity's feet, where 1.12.2's renderRainSnow had its origin (from the
     * camera all they draw was an eye height too high, and a snowstorm ended at the horizon).
     */
    public static void rainDrawn(float partialTick) {
        if (!RAIN_DRAWN.active()) return;
        var buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        var origin = WorldFrame1122.origin(camera, partialTick);
        WorldFrame1122.tell(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getRenderManager(), origin);
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        WorldFrame1122.toOrigin(pose, origin, camera.getPosition());
        RenderContext.beginWorld(pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, RenderContext.KIND_WORLD);
        try {
            RAIN_DRAWN.fire(partialTick);
        } finally {
            RenderContext.end();
            buffers.endBatch();
        }
    }

    /** What the rain renderer draws in a column: nothing when the hooks say the biome has neither rain nor snow (1.12.2 asks for both). */
    public static Precipitation precipitation(net.minecraft.world.level.biome.Biome biome, Precipitation value) {
        if (value == Precipitation.NONE || !BIOME_RAINS.active() && !BIOME_SNOWS.active()) return value;
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return value;
        var holder = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).wrapAsHolder(biome);
        if (!(BiomeBridge1122.legacy(holder) instanceof legacyconnector.v1_12_2.net.minecraft.world.biome.Biome legacy)) return value;
        // a place without a hook keeps the biome's own answer; the game found rain or snow here, so one of the two is true
        boolean rains = BIOME_RAINS.active() ? Boolean.TRUE.equals(BIOME_RAINS.replace(true, legacy)) : value == Precipitation.RAIN;
        boolean snows = BIOME_SNOWS.active() ? Boolean.TRUE.equals(BIOME_SNOWS.replace(true, legacy)) : value == Precipitation.SNOW;
        return rains || snows ? value : Precipitation.NONE;
    }

    /** The glow after the hooks. */
    public static float[] sunrise(float[] value, float angle, float partialTick) {
        if (!SUNRISE.active()) return value;
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null || !(WorldBridge1122.wrap(level) instanceof World world)) return value;
        WorldProvider provider = World.mcc$get$provider(world);
        Object[] a = provider == null ? null : SUNRISE.answer(provider, angle, partialTick);
        return a == null ? value : (float[]) a[0];
    }
}
