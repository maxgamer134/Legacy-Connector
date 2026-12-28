package org.kylebeep.legacyconnector.v1_13_2.client;

import com.mojang.blaze3d.platform.TextureUtil;
import java.util.ArrayDeque;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.util.Mth;

/** 1.13.2 members of the client which later versions dropped or changed. */
public final class ClientGaps1132 {
    private ClientGaps1132() {}

    // 1.13's ActiveRenderInfo held the camera's turn as five factors, which a mod's own particles build their quads from. The camera of today turns
    // itself in the front view already, so its angles need no flip.

    private static Camera camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera();
    }

    public static float rotationX() {
        return Mth.cos(camera().yRot() * Mth.DEG_TO_RAD);
    }

    public static float rotationXZ() {
        return Mth.cos(camera().xRot() * Mth.DEG_TO_RAD);
    }

    public static float rotationZ() {
        return Mth.sin(camera().yRot() * Mth.DEG_TO_RAD);
    }

    public static float rotationYZ() {
        return -rotationZ() * Mth.sin(camera().xRot() * Mth.DEG_TO_RAD);
    }

    public static float rotationXY() {
        return rotationX() * Mth.sin(camera().xRot() * Mth.DEG_TO_RAD);
    }

    /** {@code TextureUtil.allocateTexture(id, width, height)}. */
    public static void allocateTexture(int id, int width, int height) {
        TextureUtil.prepareImage(id, width, height);
    }

    /**
     * {@code particleManager.fxLayers}: the living particles, as one layer of one depth. A copy made at the call, for reading them; particles are
     * still added through the manager.
     */
    @SuppressWarnings("unchecked")
    public static ArrayDeque<Particle>[][] particles(ParticleEngine engine) {
        ArrayDeque<Particle> all = new ArrayDeque<>();
        engine.particles.values().forEach(all::addAll);
        return (ArrayDeque<Particle>[][]) new ArrayDeque<?>[][] {{all}};
    }
}
