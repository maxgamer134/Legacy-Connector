package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.TriState;
import org.junit.jupiter.api.Test;

class AmbientOcclusionClient1201Test {
    /** Forge 41-47 shape: both forms; the render-type one answers. */
    public static class ByType {
        public boolean useAmbientOcclusion(BlockState state) {
            return false;
        }

        public boolean useAmbientOcclusion(BlockState state, RenderType type) {
            return true;
        }
    }

    /** Forge 37-40 shape: the state form only. */
    public static class ByState {
        public boolean useAmbientOcclusion(BlockState state) {
            return false;
        }
    }

    /** Its render-type form makes Forge's default super call, which the layer answers by asking the 1.21.1 method on the model again. */
    public static class SuperCalling {
        int stateCalls;

        public boolean useAmbientOcclusion(BlockState state) {
            stateCalls++;
            return false;
        }

        public boolean useAmbientOcclusion(BlockState state, RenderType type) {
            return AmbientOcclusionClient1201.useAmbientOcclusion(this, state, null, type) == TriState.TRUE;
        }
    }

    /** Its state form makes the super call: the chain ends in the model's own flag (DEFAULT). */
    public static class StateSuperCalling {
        public boolean useAmbientOcclusion(BlockState state) {
            return AmbientOcclusionClient1201.useAmbientOcclusion(this, state, null, null) != TriState.FALSE;
        }
    }

    @Test
    void theRenderTypeFormAnswersFirst() {
        assertEquals(TriState.TRUE, AmbientOcclusionClient1201.useAmbientOcclusion(new ByType(), null, null, null));
    }

    @Test
    void theStateFormAnswersWhenAlone() {
        assertEquals(TriState.FALSE, AmbientOcclusionClient1201.useAmbientOcclusion(new ByState(), null, null, null));
    }

    @Test
    void aModelWithNeitherFormLeavesItToTheGame() {
        assertEquals(TriState.DEFAULT, AmbientOcclusionClient1201.useAmbientOcclusion(new Object(), null, null, null));
    }

    @Test
    void aSuperCallGoesDownForgesChainInsteadOfLooping() {
        SuperCalling model = new SuperCalling();
        assertEquals(TriState.FALSE, AmbientOcclusionClient1201.useAmbientOcclusion(model, null, null, null));
        assertEquals(1, model.stateCalls);
        assertEquals(TriState.TRUE, AmbientOcclusionClient1201.useAmbientOcclusion(new StateSuperCalling(), null, null, null));
    }
}
