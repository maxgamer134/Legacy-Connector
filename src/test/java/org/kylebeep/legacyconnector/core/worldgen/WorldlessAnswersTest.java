package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class WorldlessAnswersTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Looks at its world for the answer. */
    private static final class Asking extends WorldProvider {
        @Override
        public boolean canRespawnHere() {
            return worldObj.getWorldInfo().isInitialized();
        }
    }

    private static final class Never extends WorldProvider {
        @Override
        public boolean canRespawnHere() {
            return false;
        }
    }

    @Test
    void anAnswerThatNeedsAWorldIsTheBaseClasses() {
        assertTrue(WorldlessAnswers.yes(new Asking()::canRespawnHere));
        assertFalse(WorldlessAnswers.yes(new Never()::canRespawnHere));
    }
}
