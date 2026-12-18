package org.kylepitcock.legacyconnector.v1_16_5.client;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.DimensionSpecialEffects;

/**
 * Forge 36 to 40's render handlers of a dimension's effects ({@code DimensionRenderInfo.setSkyRenderHandler} and the cloud, weather and weather
 * particle ones), which NeoForge replaced with methods of {@code DimensionSpecialEffects} a subclass overrides. The handlers a mod sets are kept here
 * per effects object; the level renderer's mixin ({@code LevelRendererHandlers1165Mixin}) runs one instead of the vanilla sky, clouds, weather or rain
 * particles, as Forge 36 did. A NeoForge override of the same effects is not asked then.
 */
public final class Sky1165 {
    private static final Map<DimensionSpecialEffects, ISkyRenderHandler1165> SKY = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<DimensionSpecialEffects, ICloudRenderHandler1165> CLOUDS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<DimensionSpecialEffects, IWeatherRenderHandler1165> WEATHER = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<DimensionSpecialEffects, IWeatherParticleRenderHandler1165> PARTICLES = Collections.synchronizedMap(new WeakHashMap<>());
    /** Set once any handler was set: the mixin does one map lookup per frame only then. */
    static volatile boolean any;

    private Sky1165() {}

    public static boolean any() {
        return any;
    }

    public static void setSkyRenderHandler(DimensionSpecialEffects effects, ISkyRenderHandler1165 handler) {
        put(SKY, effects, handler);
    }

    public static ISkyRenderHandler1165 getSkyRenderHandler(DimensionSpecialEffects effects) {
        return effects == null ? null : SKY.get(effects);
    }

    public static void setCloudRenderHandler(DimensionSpecialEffects effects, ICloudRenderHandler1165 handler) {
        put(CLOUDS, effects, handler);
    }

    public static ICloudRenderHandler1165 getCloudRenderHandler(DimensionSpecialEffects effects) {
        return effects == null ? null : CLOUDS.get(effects);
    }

    public static void setWeatherRenderHandler(DimensionSpecialEffects effects, IWeatherRenderHandler1165 handler) {
        put(WEATHER, effects, handler);
    }

    public static IWeatherRenderHandler1165 getWeatherRenderHandler(DimensionSpecialEffects effects) {
        return effects == null ? null : WEATHER.get(effects);
    }

    public static void setWeatherParticleRenderHandler(DimensionSpecialEffects effects, IWeatherParticleRenderHandler1165 handler) {
        put(PARTICLES, effects, handler);
    }

    public static IWeatherParticleRenderHandler1165 getWeatherParticleRenderHandler(DimensionSpecialEffects effects) {
        return effects == null ? null : PARTICLES.get(effects);
    }

    private static <T> void put(Map<DimensionSpecialEffects, T> map, DimensionSpecialEffects effects, T handler) {
        if (effects == null) return;
        if (handler == null) {
            map.remove(effects);
        } else {
            map.put(effects, handler);
            any = true;
        }
    }

    /**
     * {@code LevelRenderer.skyFormat} (1.16: the vertex format of the sky and star buffers, a mod's sky renderer built its own buffers with it; 1.17 dropped
     * the field): the format 1.16 used, positions only. Read directly or through a mod's mixin accessor.
     */
    public static com.mojang.blaze3d.vertex.VertexFormat skyFormat(net.minecraft.client.renderer.LevelRenderer renderer) {
        return com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION;
    }
}
