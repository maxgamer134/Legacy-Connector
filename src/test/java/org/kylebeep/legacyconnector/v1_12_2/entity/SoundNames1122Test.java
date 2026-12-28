package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The client played SoundEvent.getSoundName, whatever name the sound was registered under (read from 1.12.2's bytecode). */
class SoundNames1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aSoundIsPlayedByItsOwnNameNotItsRegistryName() {
        var sound = new SoundEvent(new ResourceLocation("soundnames", "soundnames.beast_ambient"));
        sound.setRegistryName(new ResourceLocation("soundnames", "beast_ambient"));
        var played = Sounds1122.modern(sound);
        assertEquals("soundnames:soundnames.beast_ambient", played.location().toString());
        assertSame(sound, Sounds1122.legacy(played), "a mod compares with its own constant");
    }

    @Test
    void aSoundRegisteredUnderItsOwnNameStaysAsItWas() {
        var sound = new SoundEvent(new ResourceLocation("soundnames", "hum"));
        sound.setRegistryName(new ResourceLocation("soundnames", "hum"));
        assertEquals("soundnames:hum", Sounds1122.modern(sound).location().toString());
    }
}
