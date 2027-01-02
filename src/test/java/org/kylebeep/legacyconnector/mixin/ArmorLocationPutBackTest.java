package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The put-back {@code getArmorLocation} of the armour layer: with no mod's hook in it, the game's own choice of texture comes out untouched. */
class ArmorLocationPutBackTest {
    @Test
    void withoutAHookTheGamesTextureIsTheAnswer() {
        var layer = new HumanoidArmorResourceLegacy1201Mixin() {
        };
        for (String overlay : new String[] {null, "overlay"}) {
            ResourceLocation game = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/models/armor/iron_layer_1.png");
            assertSame(game, layer.legacyconnector$armorLocation(null, false, overlay, game));
        }
    }
}
