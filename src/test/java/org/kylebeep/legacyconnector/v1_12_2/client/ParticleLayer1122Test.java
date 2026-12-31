package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2's GL state and order of the particle queues: never lit; the lit layer first, with blending off and the additive function. */
class ParticleLayer1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static String state() {
        return (RenderContext.isLightingEnabled() ? "lit" : "unlit") + (RenderContext.blendEnabled() ? " blend " : " solid ") + RenderContext.blendDst()
                + (RenderContext.tracked(0x0B72) == 1 ? " depth " : " nodepth ") + RenderContext.tracked(0x0BC2);
    }

    @Test
    void eachPassAndQueueGetsItsState() {
        List<String> seen = new ArrayList<>();
        RenderContext.beginWorld(new PoseStack(), type -> {
            throw new AssertionError("nothing is drawn");
        }, 0, OverlayTexture.NO_OVERLAY, RenderContext.KIND_PARTICLES);
        try {
            LegacyParticles1122.passState(true);
            seen.add(state());
            LegacyParticles1122.passState(false);
            LegacyParticles1122.queueState(0);
            seen.add(state());
            LegacyParticles1122.queueState(1);
            seen.add(state());
        } finally {
            RenderContext.resetState();
            RenderContext.end();
        }
        float faint = org.kylebeep.legacyconnector.client.FaintParticles.LIMIT;
        assertEquals(List.of("unlit solid 1 depth 0.1", "unlit blend 771 nodepth " + faint, "unlit blend 771 depth " + faint), seen);
    }

    @Test
    void theLitLayerIsDrawnFirstAndTheQueueWithoutDepthBeforeTheOther() {
        assertEquals("[[3, 0], [3, 1], [0, 0], [0, 1], [1, 0], [1, 1], [2, 0], [2, 1]]", java.util.Arrays.deepToString(LegacyParticles1122.DRAW_ORDER));
    }
}
