package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnRegistry1122.Spell;

/** Forge's {@code GameData.freezeData}: a mod's own registry takes nothing more when the mods are loaded, and says so. */
class LockedRegistries1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Other tests register in registries of their own. */
    @AfterEach
    void unlock() {
        for (var reg : Registries1122.customRegistries()) reg.unfreeze();
    }

    private static Spell spell(String name) {
        Spell spell = new Spell();
        spell.setRegistryName("lockedtest", name);
        return spell;
    }

    @Test
    void aModsRegistryIsLockedOnceTheModsAreLoaded() {
        var reg = Registries1122.custom(new ResourceLocation("lockedtest", "spells"), Spell.class);
        var early = spell("early");
        reg.register(early);
        assertFalse(reg.isLocked());
        Registries1122.freezeCustom();
        assertTrue(reg.isLocked());

        var late = spell("late");
        var said = assertThrows(IllegalStateException.class, () -> reg.register(late));
        assertEquals("The object " + late + " (name lockedtest:late) is being added too late.", said.getMessage());
        assertNull(reg.getValue(new ResourceLocation("lockedtest", "late")));
        assertDoesNotThrow(() -> reg.register(early), "the same object again is no news");
        assertEquals("Attempted to remove from the registry to late.",
                assertThrows(IllegalStateException.class, () -> reg.remove(new ResourceLocation("lockedtest", "early"))).getMessage());
        assertEquals("Attempted to clear the registry to late.", assertThrows(IllegalStateException.class, reg::clear).getMessage());
        assertSame(early, reg.getValue(new ResourceLocation("lockedtest", "early")));

        reg.mcc$unasked(() -> reg.register(late));
        assertSame(late, reg.getValue(new ResourceLocation("lockedtest", "late")), "what the layer puts in");
        assertTrue(reg.isLocked());
        reg.unfreeze();
        reg.clear();
        assertTrue(reg.getKeys().isEmpty());
    }

    /** What a mod registers late of the game's kinds is still taken where that can be done. */
    @Test
    void theRegistriesOfTheGameStayOpen() {
        Registries1122.freezeCustom();
        assertFalse(Registries1122.BLOCKS.isLocked());
        assertFalse(Registries1122.ITEMS.isLocked());
    }
}
