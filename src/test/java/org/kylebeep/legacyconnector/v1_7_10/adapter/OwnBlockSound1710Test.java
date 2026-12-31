package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.sounds.SoundEvents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's sound type is asked with every sound, in 1.7.10 as in 1.12.2. */
class OwnBlockSound1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Changing extends Block.SoundType {
        float loud = 0.5F;
        String step = "step.wood";

        Changing() {
            super("test", 1.0F, 1.0F);
        }

        @Override
        public float getVolume() {
            return loud;
        }

        @Override
        public float getPitch() {
            return loud * 2.0F;
        }

        @Override
        public String getBreakSound() {
            return "dig.stone";
        }

        @Override
        public String getStepResourcePath() {
            return step;
        }

        @Override
        public String getPlaceSound() {
            return "dig.stone";
        }
    }

    @Test
    void itMayAnswerAnotherSoundEachTime() {
        var legacy = new Changing();
        var modern = OwnBlockSound1710.of(legacy);
        assertSame(modern, OwnBlockSound1710.of(legacy));
        assertEquals(0.5F, modern.getVolume());
        assertEquals(SoundEvents.WOOD_STEP, modern.getStepSound());
        assertEquals(SoundEvents.WOOD_STEP, modern.getFallSound());
        legacy.loud = 0.25F;
        legacy.step = "step.gravel";
        assertEquals(0.25F, modern.getVolume());
        assertEquals(0.5F, modern.getPitch());
        assertEquals(SoundEvents.GRAVEL_STEP, modern.getStepSound());
        assertEquals(SoundEvents.GRAVEL_STEP, modern.getHitSound());
        assertNull(OwnBlockSound1710.of(Block.soundTypeWood));
    }

    @Test
    void soMayOneOf1122() {
        float[] loud = {0.5F};
        var stone = legacyconnector.v1_12_2.net.minecraft.block.SoundType.STONE;
        var legacy = new legacyconnector.v1_12_2.net.minecraft.block.SoundType(1.0F, 1.0F, stone.getBreakSound(), stone.getStepSound(), stone.getPlaceSound(),
                stone.getHitSound(), stone.getFallSound()) {
            @Override
            public float getVolume() {
                return loud[0];
            }
        };
        var modern = legacy.mcc$toModern();
        assertEquals(0.5F, modern.getVolume());
        loud[0] = 0.25F;
        assertEquals(0.25F, modern.getVolume());
        assertEquals(1.0F, modern.getPitch());
    }
}
