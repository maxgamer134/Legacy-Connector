package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's {@code SoundManager.playingSounds} held every sound that played, the game's own too. */
class PlayingSounds1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void theGamesOwnSoundIsNamed() {
        SoundInstance fuse = new SimpleSoundInstance(ResourceLocation.parse("entity.creeper.primed"), SoundSource.HOSTILE, 1.0F, 1.0F, RandomSource.create(1L), false, 0,
                SoundInstance.Attenuation.LINEAR, 1.5D, 64.0D, 2.5D, false);
        var first = LegacySounds1122.playing(List.of(fuse), s -> false);
        assertEquals(1, first.size());
        assertEquals("entity.creeper.primed", first.keySet().iterator().next().getSoundLocation().getPath());
        assertEquals(first, LegacySounds1122.playing(List.of(fuse), s -> s == fuse), "asked again it is the same one, with the same source name");
    }
}
