package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The skin's second layer as the player set it, on 1.12.2's player model. */
class SkinParts1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void eachPartFollowsItsOwnSwitch() {
        ModelPlayer model = new ModelPlayer(0.0F, false);
        Map<EnumPlayerModelParts, ModelRenderer> parts = Map.of(EnumPlayerModelParts.HAT, model.bipedHeadwear, EnumPlayerModelParts.JACKET, model.bipedBodyWear,
                EnumPlayerModelParts.LEFT_PANTS_LEG, model.bipedLeftLegwear, EnumPlayerModelParts.RIGHT_PANTS_LEG, model.bipedRightLegwear,
                EnumPlayerModelParts.LEFT_SLEEVE, model.bipedLeftArmwear, EnumPlayerModelParts.RIGHT_SLEEVE, model.bipedRightArmwear);
        for (var off : parts.keySet()) {
            model.setVisible(true);
            RenderPlayer.mcc$outerLayer(model, part -> part != off);
            parts.forEach((part, box) -> assertEquals(part != off, box.showModel, part + " with " + off + " switched off"));
            assertTrue(model.bipedHead.showModel && model.bipedBody.showModel, "the skin itself stays");
        }
    }
}
