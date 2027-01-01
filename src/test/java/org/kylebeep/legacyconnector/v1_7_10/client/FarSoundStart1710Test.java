package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.audio.PositionedSoundRecord;
import legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler;
import legacyconnector.v1_7_10.paulscode.sound.SoundSystem;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A sound that starts out of hearing is started all the same and heard when it comes near, and is heard as far as the original said at its start. */
class FarSoundStart1710Test {
    /** A mod's moving sound: at 0, 0, 0 until its first tick. */
    private static final class Moving extends AbstractTickableSoundInstance {
        private boolean follows;

        Moving(float volume) {
            super(SoundEvent.createVariableRangeEvent(ResourceLocation.parse("testmod:whoosh")), SoundSource.MASTER, RandomSource.create(1L));
            this.volume = volume;
            this.sound = new Sound(ResourceLocation.parse("testmod:whoosh"), ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1, Sound.Type.FILE, false, false, 16);
        }

        void to(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        void loud(float volume) {
            this.volume = volume;
        }

        /** Goes to the listener with its first tick, as a mod's sound goes to its entity. */
        @Override
        public void tick() {
            if (follows) to(0.0D, 150.0D, 0.0D);
        }
    }

    @BeforeEach
    void listenerHighUp() {
        LegacyAttenuation.LISTENER = () -> new Vec3(0.0D, 150.0D, 0.0D);
    }

    @AfterEach
    void gameListener() {
        LegacyAttenuation.LISTENER = LegacyAttenuation::camera;
    }

    @Test
    void aSoundWithoutItsPlaceYetIsStartedAndHeardOnceItIsThere() {
        Moving sound = new Moving(1.0F);
        SoundInstance played = LegacyAttenuation.wrap(sound);
        assertEquals(0.0F, played.getVolume(), "150 blocks away");
        assertTrue(played.canStartSilent(), "the engine has to start it: its own volume is not 0");
        sound.to(0.0D, 146.0D, 0.0D);
        assertEquals(0.75F, played.getVolume(), 1.0E-6F, "4 of 16 blocks away");
    }

    @Test
    void aSoundThatGoesToItsEntityInItsFirstTickIsHeardInThatTick() {
        Moving sound = new Moving(1.0F);
        sound.follows = true;
        var played = (TickableSoundInstance) LegacyAttenuation.wrap(sound);
        assertTrue(played.canStartSilent());
        assertEquals(0.0F, played.getVolume());
        played.tick(); // the engine asks for the volume right after it
        assertEquals(1.0F, played.getVolume());
    }

    @Test
    void aSoundAtAFarPlaceTakesNoChannel() {
        SoundInstance fixed = new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(ResourceLocation.parse("testmod:whoosh")), SoundSource.MASTER, 1.0F, 1.0F,
                RandomSource.create(1L), 0.0D, 0.0D, 0.0D) {
            {
                this.sound = new Moving(1.0F).getSound();
            }
        };
        SoundInstance played = LegacyAttenuation.wrap(fixed);
        assertEquals(0.0F, played.getVolume());
        assertFalse(played.canStartSilent());
    }

    @Test
    void aSoundWithoutVolumeIsLeftOutAsBefore() {
        assertFalse(LegacyAttenuation.wrap(new Moving(0.0F)).canStartSilent());
    }

    @Test
    void theRangeIsTheOneOfTheStart() {
        Moving sound = new Moving(1.0F);
        sound.to(0.0D, 142.0D, 0.0D);
        SoundInstance played = LegacyAttenuation.wrap(sound);
        assertEquals(0.5F, played.getVolume(), 1.0E-6F);
        sound.loud(4.0F);
        assertEquals(0.5F, played.getVolume(), 1.0E-6F, "louder now, but it still reaches 16 blocks");
    }

    @Test
    void aModSetsTheRangeOfASoundItWasToldOf() {
        Moving sound = new Moving(1.0F);
        sound.to(0.0D, 118.0D, 0.0D);
        SoundInstance played = LegacyAttenuation.wrap(sound);
        assertEquals(0.0F, played.getVolume());
        String name = DimensionSounds1710.named(new Object(), played);
        new SoundSystem().setDistOrRoll(name, 64.0F);
        assertEquals(0.5F, played.getVolume(), 1.0E-6F, "32 of 64 blocks away");
    }

    @Test
    void aHookIsGivenTheModsOwnSound() {
        var own = new PositionedSoundRecord(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("testmod:whoosh"), 1.0F, 1.0F, 0.0F, 0.0F, 0.0F);
        Moving sound = new Moving(1.0F);
        SoundInstance played = LegacyAttenuation.wrap(sound);
        SoundHandler.INSTANCE.mcc$bind(own, played);
        try {
            assertSame(own, SoundHandler.INSTANCE.mcc$legacy(played));
            assertSame(own, SoundHandler.INSTANCE.mcc$legacy(sound), "the hook asks by the sound inside the fall-off");
        } finally {
            SoundHandler.INSTANCE.mcc$bind(null, null);
        }
    }
}
