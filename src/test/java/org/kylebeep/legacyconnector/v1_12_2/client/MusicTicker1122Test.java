package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker;
import legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's music ticker is heard where it wants music of its own; elsewhere the game still chooses by biome. */
class MusicTicker1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theGamesOwnMusicIsLeftToTheGame() throws Exception {
        MusicTicker ticker = new MusicTicker(null) {};
        assertFalse(ticker.mcc$leavesToGame(), "until it has asked for something the ticker owns the music");
        Method leave = MusicTicker.class.getDeclaredMethod("mcc$leave", MusicType.class, MusicType.class, boolean.class);
        leave.setAccessible(true);
        assertEquals(true, leave.invoke(ticker, MusicType.GAME, MusicType.GAME, true));
        assertTrue(ticker.mcc$leavesToGame());
        assertEquals(false, leave.invoke(ticker, MusicType.GAME, MusicType.GAME, false), "a mod's dimension");
        assertFalse(ticker.mcc$leavesToGame());
        leave.invoke(ticker, MusicType.GAME, MusicType.GAME, true);
        assertEquals(false, leave.invoke(ticker, MusicType.END, MusicType.GAME, true), "music of its own");
        assertFalse(ticker.mcc$leavesToGame());
    }

    /** MusicTicker$MusicType's constants in 1.12.2. */
    @Test
    void theCreditsStartAtOnce() {
        assertEquals(0, MusicType.CREDITS.getMinDelay());
        assertEquals(0, MusicType.CREDITS.getMaxDelay());
    }
}
