package legacyconnector.v1_7_10.net.minecraft.client.particle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.init.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The particle of a broken item takes its picture through setParticleIcon, which asks the particle for its layer: 1.7.10's constructor did. */
class BreakingLayer1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    static class Counting extends EntityBreakingFX {
        int layers;

        Counting() {
            super(null, 0.0D, 0.0D, 0.0D, Items.diamond, 0);
        }

        @Override
        public int getFXLayer() {
            layers++;
            return super.getFXLayer();
        }
    }

    @Test
    void theLayerIsAskedForWhileItIsMade() {
        assertEquals(2, new Counting().layers, "not 1, so the original asked again whether it is 2");
    }
}
