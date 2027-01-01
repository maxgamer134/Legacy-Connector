package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.SleepTick;

/** A coremod that lets players of 1.7.10 sleep without a bed answers once a tick, before the daylight is asked. */
class SleepQuestions1710Test {
    public static class Hooks {
        static int asked;

        public static boolean yes() {
            asked++;
            return true;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static String tick(boolean day) throws Exception {
        String[] out = new String[1];
        Hooks.asked = 0;
        HookedPlace.with("1.7.10", CoremodSites.IN_BED, Hooks.class, "yes", "()Z", "answers:true:1", () -> {
            var player = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData().withServer(), GameType.SURVIVAL);
            player.setSleepingPos(new BlockPos(1, 64, 1));
            out[0] = SleepTick.of(player, day, false, CoremodSites::askBed) + ", asked " + Hooks.asked;
        });
        return out[0];
    }

    @Test
    void theHookIsAskedOnceAndTheDaylightWakes() throws Exception {
        assertEquals("asleep, asked 1", tick(false));
        assertEquals("false true, asked 1", tick(true));
    }
}
