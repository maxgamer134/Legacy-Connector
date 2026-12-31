package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.kylebeep.legacyconnector.compat.IrisState;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;

/**
 * A mod's own weather renderer ({@code WorldProvider.getWeatherRenderer}) is drawn before the translucent blocks, as renderWorld of 1.7.10 and
 * renderWorldPass of 1.12.2 did: water and glass in front blend over it. The game's own rain keeps its place. So does the mod's under Fabulous
 * graphics and under a shader pack, where the weather goes where the game puts it. Seen from below, both games drew the clouds before the weather;
 * today's come after the water, so they are drawn first here too. Render thread only.
 */
public final class EarlyWeather {
    /** The eye height up to which 1.7.10 and 1.12.2 drew the clouds first, in every dimension: their clouds' usual height. */
    private static final double OLD_CLOUDS = 128.0;

    private static boolean drawn, cloudsDrawn;

    private EarlyWeather() {}

    /** Before the translucent blocks of a level render; {@code clouds} draws the game's or a mod's clouds, null when they are switched off. */
    public static void beforeTranslucent(ClientLevel level, float partialTick, double eyeY, Runnable clouds) {
        start(keepsPlace(Minecraft.useShaderTransparency(), IrisState.shaderPackInUse()), () -> legacy(level) && hasRenderer(level),
                () -> draw(level, partialTick, clouds != null && belowClouds(eyeY, modDimension(level), level.effects().getCloudHeight()) ? clouds : null));
    }

    /** A mod's dimension keeps the old games' fixed height; the game's own ones have higher clouds today. */
    static boolean belowClouds(double eyeY, boolean modDimension, float cloudHeight) {
        return eyeY < (modDimension || Float.isNaN(cloudHeight) ? OLD_CLOUDS : cloudHeight);
    }

    static boolean keepsPlace(boolean fabulous, Boolean shaderPack) {
        return fabulous || Boolean.TRUE.equals(shaderPack);
    }

    /** Forgets the frame before, then draws if a mod has a renderer and the weather does not keep its place. {@code draw} answers whether that drew. */
    static void start(boolean keepsPlace, BooleanSupplier renderer, BooleanSupplier draw) {
        drawn = false;
        cloudsDrawn = false;
        if (!keepsPlace && renderer.getAsBoolean()) drawn = draw.getAsBoolean();
    }

    /** Draws the clouds now; the game's own call later in the frame then draws none. */
    static void cloudsFirst(Runnable clouds) {
        clouds.run();
        cloudsDrawn = true;
    }

    /** At the game's clouds: whether this frame's are drawn already. */
    public static boolean cloudsAlreadyDrawn() {
        boolean was = cloudsDrawn;
        cloudsDrawn = false;
        return was;
    }

    /**
     * At the game's weather place, once a frame: whether this frame's mod weather is drawn already, and nothing is to be drawn here. False also
     * when the earlier hook did not run: the weather then stays here.
     */
    public static boolean alreadyDrawn() {
        boolean was = drawn;
        drawn = false;
        return was;
    }

    private static boolean legacy(ClientLevel level) {
        return level != null && (modDimension(level)
                || legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer);
    }

    private static boolean modDimension(ClientLevel level) {
        return level.effects() instanceof LegacyDimensionEffects || level.effects() instanceof LegacyDimensionEffects1122;
    }

    private static boolean hasRenderer(ClientLevel level) {
        return LegacyDimensionEffects1122.hasWeather(level) || LegacyDimensionEffects.hasWeather(level);
    }

    /** The clouds, when they come first, and the renderer draw; the translucent blocks that follow find the game's state as it was. */
    private static boolean draw(ClientLevel level, float partialTick, Runnable clouds) {
        float[] colour = RenderSystem.getShaderColor().clone();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        FogShape shape = RenderSystem.getShaderFogShape();
        try {
            if (clouds != null) cloudsFirst(clouds);
            // a mod dimension asks its provider in its effects, the game's own dimensions have it asked for them
            if (level.effects() instanceof LegacyDimensionEffects1122 effects) return effects.renderSnowAndRain(level, 0, partialTick, null, 0, 0, 0);
            if (level.effects() instanceof LegacyDimensionEffects effects) return effects.renderSnowAndRain(level, 0, partialTick, null, 0, 0, 0);
            return LegacyDimensionEffects1122.hostedWeather(level, partialTick) || LegacyDimensionEffects.hostedWeather(level, partialTick);
        } finally {
            RenderSystem.setShaderColor(colour[0], colour[1], colour[2], colour[3]);
            RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogShape(shape);
            // the block layer's own state does not switch these on again
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(515);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }
}
