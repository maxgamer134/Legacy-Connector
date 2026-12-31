package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * GL state while particles draw, as 1.7.10's EntityRenderer had it: lighting off for every layer (#103: dim flames), and the lit
 * layer entered with blending off and the additive function left by the block damage pass. The layers before it write no depth.
 */
class ParticleLightingTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Notes the state it is drawn in. */
    private static class Probe extends EntityFX {
        private final int layer;
        private final Map<Integer, String> seen;

        Probe(int layer, Map<Integer, String> seen) {
            super(null, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
            this.layer = layer;
            this.seen = seen;
        }

        @Override
        public int getFXLayer() {
            return layer;
        }

        @Override
        public int getBrightnessForRender(float partialTicks) {
            return 0xF000F0;
        }

        @Override
        public void renderParticle(Tessellator t, float partialTicks, float rx, float rxz, float rz, float ryz, float rxy) {
            seen.put(layer, (RenderContext.isLightingEnabled() ? "lit" : "unlit")
                    + (RenderContext.blendEnabled() ? " blend " : " solid ") + RenderContext.blendDst()
                    + (RenderContext.writesDepth() ? " depth" : ""));
            if (layer == 3) RenderContext.setLighting(true); // the old game switched it off again before the other layers
        }
    }

    @Test
    void noLayerIsLitAndTheLitLayerStartsWithoutBlending() {
        Map<Integer, String> seen = new TreeMap<>();
        EffectRenderer effects = new EffectRenderer(null, null);
        for (int layer = 0; layer < 4; layer++) effects.addEffect(new Probe(layer, seen));
        RenderContext.beginWorld(new PoseStack(), type -> {
            throw new AssertionError("nothing is drawn");
        }, 0, OverlayTexture.NO_OVERLAY, RenderContext.KIND_PARTICLES);
        try {
            RenderContext.setBlend(true); // as LegacyParticles does
            effects.mcc$render(0.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F);
        } finally {
            RenderContext.end();
        }
        assertEquals(Map.of(0, "unlit blend 771", 1, "unlit blend 771", 2, "unlit blend 771", 3, "unlit solid 1 depth"), seen);
    }

    /** 1.7.10's renderParticles: glDepthMask(false) before each layer, also after a particle that left it on; the lit layer, drawn first, writes depth. */
    @Test
    void onlyTheLitLayerWritesDepth() {
        List<String> seen = new java.util.ArrayList<>();
        EffectRenderer effects = new EffectRenderer(null, null);
        for (int layer = 0; layer < 4; layer++) {
            effects.addEffect(new Probe(layer, new TreeMap<>()) {
                @Override
                public void renderParticle(Tessellator t, float partialTicks, float rx, float rxz, float rz, float ryz, float rxy) {
                    seen.add(getFXLayer() + (RenderContext.writesDepth() ? " writes" : " does not"));
                    RenderContext.setDepthWrite(true);
                }
            });
        }
        RenderContext.beginWorld(new PoseStack(), type -> {
            throw new AssertionError("nothing is drawn");
        }, 0, OverlayTexture.NO_OVERLAY, RenderContext.KIND_PARTICLES);
        try {
            effects.mcc$render(0.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F);
            assertEquals(List.of("3 writes", "0 does not", "1 does not", "2 does not"), seen);
            assertEquals(true, RenderContext.writesDepth());
        } finally {
            RenderContext.end();
        }
    }
}
