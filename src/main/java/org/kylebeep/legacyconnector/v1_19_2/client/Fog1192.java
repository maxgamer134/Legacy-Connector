package org.kylebeep.legacyconnector.v1_19_2.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;

/** {@code FogRenderer.setupFog(camera, mode, farPlane, thickFog)} of 1.18.2 and older: 1.19 added the partial tick, which is the current frame's. */
public final class Fog1192 {
    private Fog1192() {}

    public static void setupFog(Camera camera, FogRenderer.FogMode mode, float farPlane, boolean thickFog) {
        FogRenderer.setupFog(camera, mode, farPlane, thickFog, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }
}
