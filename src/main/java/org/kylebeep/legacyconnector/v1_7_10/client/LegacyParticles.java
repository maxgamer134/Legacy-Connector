package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Ticks legacy particles with the client and draws them right after vanilla particles. */
public final class LegacyParticles {
    private LegacyParticles() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(LegacyParticles::onTick);
        NeoForge.EVENT_BUS.addListener(LegacyParticles::onRender);
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> effects().clearEffects(null));
    }

    private static EffectRenderer effects() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().effectRenderer;
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            effects().clearEffects(null);
            return;
        }
        if (!mc.isPaused() && org.kylebeep.legacyconnector.core.WorldRuns.now(mc.level)) effects().updateEffects();
    }

    private static final boolean CULL_BUILT_IN = org.kylebeep.legacyconnector.core.LegacyConfig.perfCullLegacyParticles();
    private static final boolean CULL_MODS = org.kylebeep.legacyconnector.core.LegacyConfig.perfCullModParticles();

    private static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        // no legacy particles: no state setup and no flush of the buffer source (ImmediatelyFast's / Sodium's fully buffered
        // source walks all its buffers on every endBatch: 0.14% of the render thread in ATM10 with none alive)
        EffectRenderer effects = effects();
        // a mod's own renderer (DragonAPI's ThrottleableEffectRenderer) keeps its particles outside the layers: always ask it
        boolean own = effects.mcc$ownRender();
        if (!own && effects.mcc$isEmpty()) return;
        var camera = event.getCamera();
        var cam = camera.getPosition();
        float partialTicks = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var origin = RenderEvents1710.legacyOrigin(camera, partialTicks);
        EntityFX.interpPosX = origin.x;
        EntityFX.interpPosY = origin.y;
        EntityFX.interpPosZ = origin.z;
        // The legacy camera basis (ActiveRenderInfo): particles span these vectors to face the camera.
        double yaw = Math.toRadians(camera.getYRot());
        double pitch = Math.toRadians(camera.getXRot());
        float rx = (float) Math.cos(yaw);
        float rz = (float) Math.sin(yaw);
        float ryz = (float) (-rz * Math.sin(pitch));
        float rxy = (float) (rx * Math.sin(pitch));
        float rxz = (float) Math.cos(pitch);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        pose.pushPose();
        RenderEvents1710.toOrigin(pose, origin, cam);
        RenderContext.beginWorld(pose, buffers, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                RenderContext.KIND_PARTICLES);
        try {
            RenderContext.setBlend(true);
            if (own) {
                // as 1.7.10's EntityRenderer did: the renderer's own renderParticles and renderLitParticles, on the camera basis
                legacyconnector.v1_7_10.net.minecraft.client.renderer.ActiveRenderInfo.mcc$update(camera.getYRot(), camera.getXRot());
                var viewer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$renderViewEntity(
                        legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
                EffectRenderer.mcc$beginFrame(event.getFrustum(), CULL_BUILT_IN, CULL_MODS);
                try {
                    // EntityRenderer.renderWorld's order: the lit layer, then the others; GL lighting off for both (lit, a flame lost a quarter of its colour, #103)
                    RenderContext.setLighting(false);
                    EffectRenderer.mcc$litLayerState();
                    effects.renderLitParticles(viewer, partialTicks);
                    RenderContext.setLighting(false);
                    effects.renderParticles(viewer, partialTicks);
                } catch (RuntimeException | LinkageError e) {
                    RenderContext.failed();
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Particles").debug("Legacy particle renderer {} failed: {}",
                            effects.getClass().getName(), e.toString());
                } finally {
                    EffectRenderer.mcc$endFrame();
                }
            } else {
                effects.mcc$render(partialTicks, rx, rxz, rz, ryz, rxy, event.getFrustum(), CULL_BUILT_IN, CULL_MODS);
            }
        } finally {
            RenderContext.end();
            pose.popPose();
        }
        buffers.endBatch();
    }
}
