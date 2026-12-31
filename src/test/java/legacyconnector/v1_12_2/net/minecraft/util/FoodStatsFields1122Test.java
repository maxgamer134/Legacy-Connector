package legacyconnector.v1_12_2.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.food.FoodData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The hunger fields mods reach by reflection: each is the player's own value, and writing one leaves the others. */
class FoodStatsFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theExhaustionIsReadAndWritten() {
        var data = new FoodData();
        data.setFoodLevel(11);
        data.setSaturation(2.5F);
        var stats = FoodStats.mcc$of(data);

        FoodStats.mcc$set$foodExhaustionLevel(stats, 3.25F);
        assertEquals(3.25F, FoodStats.mcc$get$foodExhaustionLevel(stats));
        assertEquals(3.25F, data.getExhaustionLevel());
        assertEquals(11, data.getFoodLevel());
        assertEquals(2.5F, data.getSaturationLevel());
    }

    @Test
    void theTimerIsReadAndWritten() {
        var data = new FoodData();
        data.setFoodLevel(9);
        data.addExhaustion(1.5F);
        var stats = FoodStats.mcc$of(data);

        assertEquals(0, FoodStats.mcc$get$foodTimer(stats));
        FoodStats.mcc$set$foodTimer(stats, 47);
        assertEquals(47, FoodStats.mcc$get$foodTimer(stats));
        assertEquals(9, data.getFoodLevel());
        assertEquals(1.5F, data.getExhaustionLevel());
    }
}
