package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.HotProviders1122;

/** The music manager plays what a mod's world provider names; the game's own dimensions keep the game's choice. */
class ProviderMusic1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aModsDimensionPlaysItsMusic() {
        var music = Minecraft1122.providerMusic(new HotProviders1122.Plain(), MusicType.END);
        assertEquals("minecraft:music.end", music.getEvent().value().location().toString());
        assertEquals(6000, music.minDelay());
        assertEquals(24000, music.maxDelay());
        assertTrue(music.replaceCurrentMusic());
    }

    @Test
    void theGameKeepsItsOwn() {
        assertNull(Minecraft1122.providerMusic(new WorldProviderSurface(), MusicType.END));
        assertNull(Minecraft1122.providerMusic(new HotProviders1122.Plain(), MusicType.GAME));
        assertNull(Minecraft1122.providerMusic(null, MusicType.NETHER));
    }
}
