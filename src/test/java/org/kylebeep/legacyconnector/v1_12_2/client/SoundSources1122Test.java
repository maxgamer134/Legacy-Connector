package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.paulscode.sound.SoundSystemConfig;
import legacyconnector.v1_12_2.paulscode.sound.libraries.SourceLWJGLOpenAL;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.junit.jupiter.api.Test;

/** The source of the old sound library made for a sound of the game, and when one is. */
class SoundSources1122Test {
    @org.junit.jupiter.api.BeforeAll
    static void start() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** As Mixin names the handlers of CoremodInPlaceSwaps and CoremodMethodEnds. */
    private static final class Swapped {
        @SuppressWarnings("unused") void handler$zza000$mcc$swap$play() {}
    }

    private static final class Headed {
        @SuppressWarnings("unused") void handler$zza000$mcc$head$0$play() {}
    }

    @Test
    void onlyAChangedClassIsAsked() {
        assertFalse(SoundSources1122.changed(SourceLWJGLOpenAL.class));
        assertTrue(SoundSources1122.changed(Swapped.class));
        assertTrue(SoundSources1122.changed(Headed.class));
    }

    private static final class Heard extends AbstractSoundInstance {
        Heard(SoundInstance.Attenuation fades) {
            super(ResourceLocation.withDefaultNamespace("a"), SoundSource.BLOCKS, RandomSource.create(1));
            sound = new Sound(ResourceLocation.withDefaultNamespace("step/stone1"), ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1, Sound.Type.FILE, false, false, 16);
            attenuation = fades;
            x = 3;
            y = 64;
            z = -5;
        }
    }

    @Test
    void theSourceIsTheSound() {
        var s = SoundSources1122.made(new Heard(SoundInstance.Attenuation.LINEAR), false, 1.5F, 0.5F, 24.0F);
        assertEquals("3.0 64.0 -5.0 1.5 0.5 24.0", s.position.x + " " + s.position.y + " " + s.position.z + " " + s.getPitch() + " " + s.sourceVolume + " " + s.distOrRoll);
        assertEquals(SoundSystemConfig.ATTENUATION_LINEAR, s.attModel);
        assertEquals("minecraft:sounds/step/stone1.ogg", s.filenameURL.getFilename());
        assertTrue(s.temporary);
        assertEquals(SoundSystemConfig.ATTENUATION_NONE, SoundSources1122.made(new Heard(SoundInstance.Attenuation.NONE), true, 1.0F, 1.0F, 24.0F).attModel);
    }
}
