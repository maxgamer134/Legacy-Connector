package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.SleepingLocationCheckEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.SleepTick;

/** Forge 1.14.4 to 1.20.1: {@code Player.tick} posted the time event alone, {@code LivingEntity.checkBedExists} the location event alone. */
class SleepQuestions1201Test {
    private static final BlockPos BED = new BlockPos(1, 64, 1);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        NeoForge.EVENT_BUS.start();
    }

    private static String tick(Event$Result place, Event$Result time, boolean day, boolean bed) throws ReflectiveOperationException {
        List<String> asked = new ArrayList<>();
        Consumer<SleepingLocationCheckEvent> places = e -> {
            asked.add("place");
            ForgeApi1201.eventSetResult(e, place);
        };
        Consumer<SleepingTimeCheckEvent> times = e -> {
            asked.add("time");
            ForgeApi1201.eventSetResult(e, time);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, SleepingLocationCheckEvent.class, places);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, SleepingTimeCheckEvent.class, times);
        try {
            var level = BlocksLevel.of(bed ? Map.of(BED, Blocks.RED_BED.defaultBlockState()) : Map.of()).withWorldData().withServer();
            Player player = AServerPlayer.of(level, GameType.SURVIVAL);
            player.setSleepingPos(BED);
            return SleepTick.of(player, day, bed, Forge1201Events::onSleepingTime) + " " + asked;
        } finally {
            NeoForge.EVENT_BUS.unregister(places);
            NeoForge.EVENT_BUS.unregister(times);
        }
    }

    @Test
    void eachPlaceAsksItsOwnEvent() throws ReflectiveOperationException {
        assertEquals("asleep [time, place]", tick(Event$Result.DEFAULT, Event$Result.DEFAULT, false, true));
        assertEquals("true true [time, place]", tick(Event$Result.DENY, Event$Result.DEFAULT, false, true), "a refused place wakes as a missing bed");
        assertEquals("false true [time]", tick(Event$Result.ALLOW, Event$Result.DEFAULT, true, true), "an allowed place is no answer about the day");
        assertEquals("true true [time, place]", tick(Event$Result.DEFAULT, Event$Result.ALLOW, true, false), "an allowed time is no bed");
        assertEquals("asleep [time, place]", tick(Event$Result.ALLOW, Event$Result.ALLOW, true, false));
    }
}
