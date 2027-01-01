package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionTime1710;

/** A dimension whose provider keeps the world's time itself, as Mystcraft's ages do. */
class OwnClockTest {
    public static class Age1122 extends legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface {
        long time;

        @Override
        public long getWorldTime() {
            return time;
        }

        @Override
        public void setWorldTime(long time) {
            this.time = time;
        }
    }

    public static class Age1710 extends legacyconnector.v1_7_10.net.minecraft.world.WorldProvider {
        long time;

        @Override
        public long getWorldTime() {
            return time;
        }

        @Override
        public void setWorldTime(long time) {
            this.time = time;
        }

        @Override
        public String getDimensionName() {
            return "age";
        }
    }

    @BeforeAll
    static void registries() {
        GameForTests.boot();
    }

    @Test
    void aTickAndANightGoThroughTheProvider() {
        var age = new Age1122();
        age.time = 30000L;
        DimensionTime1122.counted(age, 1L);
        assertEquals(30001L, age.time);
        DimensionTime1122.morning(age);
        assertEquals(48000L, age.time);
        DimensionTime1122.morning(age);
        assertEquals(72000L, age.time, "a full day at sunrise too, as WorldServer.tick");
    }

    @Test
    void onlyAProviderThatKeepsTheTimeIsAsked() {
        assertTrue(DimensionTime1122.declares(Age1122.class, "setWorldTime", long.class));
        assertTrue(DimensionTime1710.keepsTime(new Age1710()));
        assertFalse(DimensionTime1122.declares(legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface.class, "setWorldTime", long.class));
    }

    /** The game's own dimensions keep the game's time, whatever is asked. */
    @Test
    void theOverworldIsLeftAlone() throws ReflectiveOperationException {
        ServerLevel overworld = BlocksLevel.of(Map.of());
        assertFalse(DimensionTime1122.setTime(overworld, 5L));
        assertFalse(DimensionTime1122.slept(overworld));
        assertFalse(DimensionTime1710.setTime(overworld, 5L));
        assertFalse(DimensionTime1710.hasClock(overworld));
        assertEquals(77L, DimensionTime1122.dayTime(overworld, 77L));
    }

    /** What the hooks stand on; the one for the night is optional and would switch itself off without an error. */
    @Test
    void theGameStillHasThePlaces() throws ReflectiveOperationException {
        ServerLevel.class.getDeclaredMethod("tickTime");
        ServerLevel.class.getMethod("setDayTime", long.class);
        ServerLevel.class.getMethod("tick", java.util.function.BooleanSupplier.class);
        net.minecraft.client.multiplayer.ClientLevel.class.getMethod("setDayTime", long.class);
    }
}
