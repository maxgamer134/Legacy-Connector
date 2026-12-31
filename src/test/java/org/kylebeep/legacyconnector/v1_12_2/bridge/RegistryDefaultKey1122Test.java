package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.RegistryBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code RegistryBuilder.setDefaultKey}: that entry answers for every name, number and object a mod's own registry does not know. */
class RegistryDefaultKey1122Test {
    public static class Spell extends IForgeRegistryEntry.Impl<Spell> {}

    public static class Plain extends IForgeRegistryEntry.Impl<Plain> {}

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static ResourceLocation name(String path) {
        return new ResourceLocation("defaultkeytest", path);
    }

    @Test
    void theDefaultEntryAnswersForUnknownOnes() {
        var spells = new RegistryBuilder<Spell>().setName(name("spells")).setType(Spell.class).setDefaultKey(name("none")).create();
        assertNull(spells.getValue(name("nothing")), "not registered yet");
        var fire = new Spell().setRegistryName(name("fire"));
        var none = new Spell().setRegistryName(name("none"));
        spells.register(fire);
        spells.register(none);
        assertSame(fire, spells.getValue(name("fire")));
        assertSame(none, spells.getValue(name("nothing")));
        assertFalse(spells.containsKey(name("nothing")));
        assertEquals(name("none"), spells.getKey(new Spell()));
        var numbers = (ForgeRegistry<Spell>) spells;
        assertSame(none, numbers.getValue(4000));
        assertEquals(numbers.getID(none), numbers.getID(new Spell()));
        assertEquals(numbers.getID(none), numbers.getID(name("nothing")));
        assertSame(fire, numbers.getValue(numbers.getID(fire)));
    }

    @Test
    void aRegistryWithoutOneKnowsNothing() {
        var plain = new RegistryBuilder<Plain>().setName(name("plain")).setType(Plain.class).create();
        plain.register(new Plain().setRegistryName(name("none")));
        assertNull(plain.getValue(name("nothing")));
        assertNull(plain.getKey(new Plain()));
        assertEquals(-1, ((ForgeRegistry<Plain>) plain).getID(new Plain()));
    }
}
