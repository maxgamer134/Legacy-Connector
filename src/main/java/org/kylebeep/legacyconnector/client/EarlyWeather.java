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
 * graphics and under a shader pack, where the weather goes where the game puts it. Render thread only.
 */
public final class EarlyWeather {
    private static boolean drawn;

    private EarlyWeather() {}

    /** Before the translucent blocks of a level render. */
    public static void beforeTranslucent(ClientLevel level, float partialTick) {
        start(keepsPlace(Minecraft.useShaderTransparency(), IrisState.shaderPackInUse()), () -> legacy(level) && draw(level, partialTick));
    }

    static boolean keepsPlace(boolean fabulous, Boolean shaderPack) {
        return fabulous || Boolean.TRUE.equals(shaderPack);
    }

    /** Forgets the frame before, then draws unless the weather keeps its place. {@code draw} answers whether a mod's renderer drew. */
    static void start(boolean keepsPlace, BooleanSupplier draw) {
        drawn = false;
        if (!keepsPlace) drawn = draw.getAsBoolean();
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
        return level != null && (level.effects() instanceof LegacyDimensionEffects || level.effects() instanceof LegacyDimensionEffects1122
                || legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer);
    }

    /** The renderer draws; the translucent blocks that follow find the game's state as it was. */
    private static boolean draw(ClientLevel level, float partialTick) {
        float[] colour = RenderSystem.getShaderColor().clone();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        FogShape shape = RenderSystem.getShaderFogShape();
        try {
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
