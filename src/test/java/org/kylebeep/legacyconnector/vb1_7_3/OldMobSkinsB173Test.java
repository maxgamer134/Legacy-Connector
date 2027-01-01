package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The shim's ghast and slime name Beta's skins; a mod's subclass that keeps them drew the missing texture. */
class OldMobSkinsB173Test {
    @Test
    void theShimsOwnDefaultSkinsAreTheGamesOfToday() {
        for (String[] pair : new String[][] {{"/mob/ghast.png", "textures/entity/ghast/ghast.png"},
                {"/mob/ghast_fire.png", "textures/entity/ghast/ghast_shooting.png"}, {"/mob/slime.png", "textures/entity/slime/slime.png"}}) {
            var now = MobTexturesB173.resolve(null, pair[0]);
            assertEquals("minecraft:" + pair[1], now.toString(), pair[0]);
        }
    }
}
