package legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model;

import static org.junit.jupiter.api.Assertions.assertFalse;

import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** FaceBakery.makeBakedQuad of 1.12.2 calls applyFacing whenever the element has no rotation, locked uvs and Forge transforms included. */
class FaceWinding1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void cornersAreReorderedForEveryTransform() {
        assertFalse(FaceBakery.modelState(ModelRotation.X0_Y90, false).mayApplyArbitraryRotation());
        assertFalse(FaceBakery.modelState(ModelRotation.X0_Y90, true).mayApplyArbitraryRotation());
        assertFalse(FaceBakery.modelState(TRSRTransformation.identity(), true).mayApplyArbitraryRotation());
        assertFalse(FaceBakery.modelState(TRSRTransformation.identity(), false).mayApplyArbitraryRotation());
    }
}
