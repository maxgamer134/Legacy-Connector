package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Loss row 59: effects a Forge 36-40 mod put into DimensionSpecialEffects.EFFECTS are the effects of its id. */
class DimensionEffects1165Test {
    @Test
    void putEffectsAreAnsweredForTheirIdOnly() {
        Identifier id = Identifier.fromNamespaceAndPath("examplemod", "sky");
        Identifier other = Identifier.fromNamespaceAndPath("examplemod", "other");
        DimensionSpecialEffects mine = new DimensionSpecialEffects.EndEffects();
        try {
            assertNull(DimensionEffects1165.effects().put(id, mine));
            assertSame(mine, DimensionEffects1165.effects().get(id));
            assertTrue(DimensionEffects1165.effects().containsKey(id));
            assertSame(mine, DimensionEffects1165.put(id), "the manager's lookup answers the mod's effects");
            assertNull(DimensionEffects1165.put(other), "other ids keep the game's effects");
            assertTrue(DimensionEffects1165.effects().object2ObjectEntrySet().stream().anyMatch(e -> e.getKey().equals(id) && e.getValue() == mine));
        } finally {
            DimensionEffects1165.effects().remove(id);
        }
        assertFalse(DimensionEffects1165.effects().containsKey(id));
        assertNull(DimensionEffects1165.put(id));
    }
}
