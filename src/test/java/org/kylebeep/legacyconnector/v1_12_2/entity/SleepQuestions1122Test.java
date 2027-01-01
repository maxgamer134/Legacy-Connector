package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingLocationCheckEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.SleepTick;

/**
 * 1.12.2's {@code EntityPlayer.onUpdate}, asleep on the server: not in bed wakes with (true, true, false); in bed, but not the time, with (false, true, true).
 * The mods' two events answer one question each.
 */
class SleepQuestions1122Test {
    private static final BlockPos BED = new BlockPos(1, 64, 1);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    public static class Sleepers {
        Result place = Result.DEFAULT, time = Result.DEFAULT;
        final List<String> asked = new ArrayList<>();

        @SubscribeEvent
        public void place(SleepingLocationCheckEvent e) {
            asked.add("place");
            e.setResult(place);
        }

        @SubscribeEvent
        public void time(SleepingTimeCheckEvent e) {
            asked.add("time");
            e.setResult(time);
        }
    }

    private static Player sleeper(boolean bed) throws ReflectiveOperationException {
        var level = BlocksLevel.of(bed ? Map.of(BED, Blocks.RED_BED.defaultBlockState()) : Map.of()).withWorldData().withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setSleepingPos(BED);
        return player;
    }

    private static String tick(Result place, Result time, boolean day, boolean bed) throws ReflectiveOperationException {
        var mods = new Sleepers();
        mods.place = place;
        mods.time = time;
        MinecraftForge.EVENT_BUS.register(mods);
        try {
            return SleepTick.of(sleeper(bed), day, bed, ForgeEvents1122::goesOnSleeping) + " " + mods.asked;
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mods);
        }
    }

    @Test
    void aRefusedPlaceWakesAsAMissingBedDid() throws ReflectiveOperationException {
        assertEquals("true true [place]", tick(Result.DENY, Result.DEFAULT, false, true));
        assertEquals("true true [place]", tick(Result.DENY, Result.ALLOW, true, true));
        assertEquals("true true [place]", tick(Result.DEFAULT, Result.DEFAULT, false, false), "the bed is gone");
        assertEquals("true true [place]", tick(Result.DEFAULT, Result.ALLOW, true, false), "the time is not asked without a bed");
    }

    @Test
    void anAllowedPlaceNeedsNoBedAndSaysNothingOfTheTime() throws ReflectiveOperationException {
        assertEquals("asleep [place, time]", tick(Result.ALLOW, Result.DEFAULT, false, false));
        assertEquals("false true [place, time]", tick(Result.ALLOW, Result.DEFAULT, true, false), "the daylight wakes");
        assertEquals("asleep [place, time]", tick(Result.ALLOW, Result.ALLOW, true, false));
    }

    @Test
    void theTimeIsTheModsToo() throws ReflectiveOperationException {
        assertEquals("asleep [place, time]", tick(Result.DEFAULT, Result.DEFAULT, false, true));
        assertEquals("false true [place, time]", tick(Result.DEFAULT, Result.DEFAULT, true, true));
        assertEquals("asleep [place, time]", tick(Result.DEFAULT, Result.ALLOW, true, true));
        assertEquals("false true [place, time]", tick(Result.DEFAULT, Result.DENY, false, true));
    }
}
