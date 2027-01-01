package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A sound of the game's own as a 1.12.2 handler hears of it: PositionedSound keeps what was asked for and answers that times the file's volume and pitch. */
class HeardSound1122Test {
    private static final net.minecraft.resources.ResourceLocation STEP = net.minecraft.resources.ResourceLocation.parse("block.grass.step");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static SoundInstance told(Sound file) {
        return new SimpleSoundInstance(STEP, SoundSource.BLOCKS, 0.6F, 1.2F, RandomSource.create(1L), false, 0, SoundInstance.Attenuation.LINEAR, 1.5D, 64.0D, -2.5D, false) {
            {
                sound = file;
            }
        };
    }

    @Test
    void beforeTheFileIsPicked() {
        var told = told(null);
        var heard = LegacySounds1122.legacy(told);
        assertEquals(0.6F, heard.getVolume(), 1.0E-6F);
        assertEquals(1.2F, heard.getPitch(), 1.0E-6F);
        assertNull(told.getSound(), "telling of it picks no file: the engine picks the one it plays, once");
    }

    @Test
    void whileItPlays() {
        var heard = LegacySounds1122.legacy(told(new Sound(STEP, ConstantFloat.of(0.5F), ConstantFloat.of(0.8F), 1, Sound.Type.FILE, false, false, 16)));
        assertEquals(0.3F, heard.getVolume(), 1.0E-6F);
        assertEquals(0.96F, heard.getPitch(), 1.0E-6F);
        assertEquals(0.8F, heard.getSound().getPitch(), 1.0E-6F);
    }
}
