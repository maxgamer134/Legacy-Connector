package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.resources.PlayerSkin;
import org.junit.jupiter.api.Test;

/**
 * The player renderer keys in 1.20.1's terms: the models are "default" and "slim"; a name a 1.20.1 mod's own mixin put into
 * {@code createPlayerRenderers} is a String in the 1.21.1 map and stays that name (the cast to {@code PlayerSkin.Model} threw).
 */
class ClientCompatSkinNameTest {
    @Test
    void modelsAreTheirOldNames() {
        assertEquals("default", ClientCompat.skinName(PlayerSkin.Model.WIDE));
        assertEquals("slim", ClientCompat.skinName(PlayerSkin.Model.SLIM));
    }

    @Test
    void aNameAModAddedStaysThatName() {
        assertEquals("lich", ClientCompat.skinName("lich"));
    }
}
