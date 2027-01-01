package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import org.kylebeep.legacyconnector.client.LegacyViewCamera;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog;

/**
 * The fog of the place the render view entity is at now, for legacy code that sets up a view of its own with 1.12.2's {@code EntityRenderer.setupFog} and
 * {@code updateFogColor}. The game's fog renderer works it out (fluids, effects, the biome, the mods' fog events); its result goes into the legacy GL
 * state, and the fog of the frame stays as it was.
 */
public final class ViewFog1122 {
    private static final String[] KEPT = {"fogRed", "fogGreen", "fogBlue", "targetBiomeFog", "previousBiomeFog", "biomeChangedTime"};

    private ViewFog1122() {}

    /** The fog range of the sky or of the terrain. */
    public static void range(boolean sky, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        var entity = mc == null ? null : mc.getCameraEntity();
        if (!RenderSystem.isOnRenderThread() || entity == null || mc.level == null) return;
        var camera = LegacyViewCamera.at(entity, partialTicks);
        var at = camera.getPosition();
        boolean foggy = mc.level.effects().isFoggyAt(Mth.floor(at.x), Mth.floor(at.z)) || mc.gui.getBossOverlay().shouldCreateWorldFog();
        float distance = mc.gameRenderer.getRenderDistance();
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        var shape = RenderSystem.getShaderFogShape();
        float ownStart, ownEnd;
        try {
            FogRenderer.setupFog(camera, sky ? FogRenderer.FogMode.FOG_SKY : FogRenderer.FogMode.FOG_TERRAIN, sky ? distance : Math.max(distance, 32.0F), foggy, partialTicks);
            ownStart = RenderSystem.getShaderFogStart();
            ownEnd = RenderSystem.getShaderFogEnd();
        } finally {
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogShape(shape);
        }
        LegacyFog.setRange(ownStart, ownEnd);
    }

    /** The fog colour, kept as the legacy view's; null when there is no level to look at. */
    public static float[] color(float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        var entity = mc == null ? null : mc.getCameraEntity();
        if (!RenderSystem.isOnRenderThread() || entity == null || mc.level == null) return null;
        Object[] kept = new Object[KEPT.length];
        for (int i = 0; i < KEPT.length; i++) kept[i] = Fields1122.get(FogRenderer.class, null, KEPT[i]);
        try {
            FogRenderer.setupColor(LegacyViewCamera.at(entity, partialTicks), partialTicks, mc.level, mc.options.getEffectiveRenderDistance(),
                    mc.gameRenderer.getDarkenWorldAmount(partialTicks));
            LegacyFog.viewColor((float) Fields1122.get(FogRenderer.class, null, KEPT[0]), (float) Fields1122.get(FogRenderer.class, null, KEPT[1]),
                    (float) Fields1122.get(FogRenderer.class, null, KEPT[2]));
        } finally {
            for (int i = 0; i < KEPT.length; i++) Fields1122.set(FogRenderer.class, null, KEPT[i], kept[i]);
        }
        return LegacyFog.viewColor();
    }
}
