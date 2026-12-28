package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class EntitySheets147Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theGamesSkinsHaveASprite() {
        assertEquals(Identifier.withDefaultNamespace("entity/blaze"), EntitySheets147.sprite("/mob/fire.png"));
        assertEquals(Identifier.withDefaultNamespace("entity/creeper/creeper"), EntitySheets147.sprite("/mob/creeper.png"));
    }

    @Test
    void otherImagesHaveNone() {
        assertNull(EntitySheets147.sprite("/terrain.png"));
        assertNull(EntitySheets147.sprite("/item/chest.png"));
        assertNull(EntitySheets147.sprite("/mymod/mob/fire.png"));
    }
}
