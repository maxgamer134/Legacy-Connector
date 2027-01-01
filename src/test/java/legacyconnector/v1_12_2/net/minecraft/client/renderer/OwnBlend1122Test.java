package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Which blending of a mod's the game's block renderer would lose. */
class OwnBlend1122Test {
    @Test
    void onlyThePlainOnesAreTheGames() {
        assertFalse(BlockRendererDispatcher.mcc$ownBlend(770, 771));
        assertFalse(BlockRendererDispatcher.mcc$ownBlend(1, 0));
        assertTrue(BlockRendererDispatcher.mcc$ownBlend(32771, 32772), "by the blend colour's alpha: a ghost block");
        assertTrue(BlockRendererDispatcher.mcc$ownBlend(770, 1), "added on top");
    }
}
