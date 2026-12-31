package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RecordingPlayer;

/** What an old mod is answered when it lays its player down at a block that is no bed. */
class OldSleepCallsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static RecordingPlayer player(boolean day, double x) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        Allocated.set(level, net.minecraft.world.level.Level.class, "skyDarken", day ? 0 : 11);
        var player = RecordingPlayer.in(level, new Vec3(x, 0, 0));
        player.sleep = net.neoforged.bus.api.BusBuilder.builder().build();
        var installed = HostedBeds.class.getDeclaredField("installed");
        installed.setAccessible(true);
        boolean before = installed.getBoolean(null);
        installed.setBoolean(null, false);
        try {
            HostedBeds.install(player.sleep);
        } finally {
            installed.setBoolean(null, before);
        }
        return player;
    }

    private static String of1122(boolean day, double x) throws ReflectiveOperationException {
        var player = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player(day, x));
        return player.trySleep(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 0, 0)).name();
    }

    private static String of1710(boolean day, double x) throws ReflectiveOperationException {
        var player = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player(day, x));
        return player.sleepInBedAt(0, 0, 0).name();
    }

    @Test
    void trySleepOf1122() throws ReflectiveOperationException {
        assertEquals("OK", of1122(false, 3));
        assertEquals("NOT_POSSIBLE_NOW", of1122(true, 1));
        assertEquals("TOO_FAR_AWAY", of1122(false, 3.4));
    }

    @Test
    void sleepInBedAtOf1710() throws ReflectiveOperationException {
        assertEquals("OK", of1710(false, 3));
        assertEquals("NOT_POSSIBLE_NOW", of1710(true, 1));
        assertEquals("TOO_FAR_AWAY", of1710(false, 3.4));
    }
}
