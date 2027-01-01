package legacyconnector.v1_7_10.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 1.7.10 had one counter to the next change of the weather; the modern game keeps a dry spell of its own beside it. */
class WeatherTime1710Test {
    @Test
    void aDrySpellCountsTowardsTheNextRain() {
        assertEquals(6001, WorldInfo.mcc$until(1, false, 6000));
        assertEquals(1200, WorldInfo.mcc$until(1200, false, 0));
        assertEquals(300, WorldInfo.mcc$until(300, true, 0));
    }
}
