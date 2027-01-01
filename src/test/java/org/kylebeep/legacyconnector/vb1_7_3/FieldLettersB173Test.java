package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Client and server named the fields of Beta's entity classes with the same letters in another order (names: the game's own two jars). */
class FieldLettersB173Test {
    private static final String ENTITY = "net/minecraft/entity/Entity", PLAYER = "net/minecraft/entity/player/PlayerEntity";

    @Test
    void theSideTheModWasBuiltForDecides() {
        assertEquals("world", ReflectionB173.readable(ENTITY, "aI", false));
        assertEquals("blocksSameBlockSpawning", ReflectionB173.readable(ENTITY, "aI", true));
        assertEquals("dimensionId", ReflectionB173.readable(PLAYER, "m", false));
        assertEquals("score", ReflectionB173.readable(PLAYER, "m", true));
    }

    @Test
    void aFieldOfTheClientIsFoundWithoutKnowingTheMod() throws Exception {
        assertEquals("chunkX", ReflectionB173.field(legacyconnector.vb1_7_3.net.minecraft.entity.Entity.class, "bG").getName());
        assertEquals("vehicle", ReflectionB173.field(legacyconnector.vb1_7_3.net.minecraft.entity.Entity.class, "aH").getName());
    }
}
