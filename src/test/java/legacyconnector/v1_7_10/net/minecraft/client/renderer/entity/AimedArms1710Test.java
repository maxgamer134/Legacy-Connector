package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import org.junit.jupiter.api.Test;

/** RenderPlayer.doRender set {@code aimedBow} to true for a drawn bow and to nothing otherwise, after it had asked RenderPlayerEvent.Pre. */
class AimedArms1710Test {
    @Test
    void anArmAHandlerAimedStaysAimed() {
        ModelBiped model = new ModelBiped(0F);
        model.aimedBow = true; // a handler's
        RenderPlayer.mcc$hold(model, 1, false, true);
        assertTrue(model.aimedBow);
        assertTrue(model.isSneak);
        assertEquals(1, model.heldItemRight);
    }

    @Test
    void aDrawnBowIsAimedAndASwordIsNot() {
        ModelBiped model = new ModelBiped(0F);
        RenderPlayer.mcc$hold(model, 1, false, false);
        assertFalse(model.aimedBow);
        RenderPlayer.mcc$hold(model, 1, true, false);
        assertTrue(model.aimedBow);
    }
}
