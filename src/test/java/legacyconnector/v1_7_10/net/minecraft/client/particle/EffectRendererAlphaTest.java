package legacyconnector.v1_7_10.net.minecraft.client.particle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.7.10's EffectRenderer.renderParticles drew at glAlphaFunc(GL_GREATER, 0.003921569F) and left 0.1F, with which renderLitParticles drew its layer. */
class EffectRendererAlphaTest {
    private static final List<String> SEEN = new ArrayList<>();

    static final class Watch extends EntityFX {
        int layer;

        private Watch() {
            super(null, 0, 0, 0, 0, 0, 0);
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
            SEEN.add(layer + " at " + RenderContext.tracked(0x0BC2));
        }
    }

    @Test
    void theUnlitLayersAreDrawnAtOneStep() throws Exception {
        SEEN.clear();
        EffectRenderer effects = new EffectRenderer(null, null);
        for (int layer : new int[] {0, 1, 3}) {
            Watch fx = Allocated.of(Watch.class);
            fx.layer = layer;
            effects.fxLayers[layer].add(fx);
        }
        effects.mcc$render(0, 1, 1, 0, 0, 0);
        assertEquals(List.of("0 at 0.003921569", "1 at 0.003921569", "3 at 0.1"), SEEN);
        assertEquals(0.1F, RenderContext.tracked(0x0BC2));
    }
}
