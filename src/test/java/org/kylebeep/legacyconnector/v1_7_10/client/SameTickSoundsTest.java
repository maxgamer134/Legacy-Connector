package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Identical plays of one client tick are one louder play, except when the first was stopped in between (a television's channel, #705). */
class SameTickSoundsTest {
    private static SoundInstance channel(double x) {
        return new SimpleSoundInstance(ResourceLocation.parse("testmod:channel_1"), SoundSource.RECORDS, 4.0F, 1.0F, RandomSource.create(1L), false, 0,
                SoundInstance.Attenuation.LINEAR, x, 64.5D, 0.5D, false);
    }

    @Test
    void aSoundOutOfRangeStartsUnlessItsOwnVolumeIsZero() {
        // 1.12.2 never dropped a sound for its distance: a mod's moving sound is still at 0,0,0 when the engine asks for its volume (#178)
        assertTrue(LegacyAttenuation.wrap(shot(1.0F)).canStartSilent());
        assertFalse(LegacyAttenuation.wrap(shot(0.0F)).canStartSilent(), "silent by itself: left out, as before");
    }

    private static SoundInstance shot(float volume) {
        return new SimpleSoundInstance(ResourceLocation.parse("testmod:shot"), SoundSource.MASTER, volume, 1.0F, RandomSource.create(1L), false, 0,
                SoundInstance.Attenuation.LINEAR, 0.0D, 0.0D, 0.0D, false) {
            @Override
            public float getVolume() {
                return volume; // the game's reads the picked file, which this sound has none of
            }
        };
    }

    @BeforeEach
    void nothingPlayedYet() {
        LegacyAttenuation.stoppingAll();
    }

    @Test
    void aRepeatInTheSameTickIsMerged() {
        assertFalse(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 7));
        assertTrue(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 7));
        assertFalse(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 8), "another tick is another play");
    }

    @Test
    void aSoundStoppedAndStartedAgainInOneTickIsHeard() {
        SoundInstance first = channel(0.5D);
        SoundInstance played = LegacyAttenuation.wrap(first);
        assertFalse(LegacyAttenuation.mergeSameTick(played, 7));
        assertSame(played, LegacyAttenuation.stopping(first), "the engine stops the wrapper it plays");
        SoundInstance again = LegacyAttenuation.wrap(channel(0.5D));
        assertFalse(LegacyAttenuation.mergeSameTick(again, 7), "nothing plays any more that it could be merged into");
        assertTrue(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 7), "a third one is merged into the second");
    }

    @Test
    void stoppingAnotherSoundChangesNothing() {
        SoundInstance other = channel(9.5D);
        assertFalse(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(other), 7));
        assertFalse(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 7));
        LegacyAttenuation.stopping(other);
        assertTrue(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 7));
    }

    @Test
    void afterAllSoundsStoppedEachIsStartedAnew() {
        assertFalse(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 7));
        LegacyAttenuation.stoppingAll();
        assertFalse(LegacyAttenuation.mergeSameTick(LegacyAttenuation.wrap(channel(0.5D)), 7));
    }
}
