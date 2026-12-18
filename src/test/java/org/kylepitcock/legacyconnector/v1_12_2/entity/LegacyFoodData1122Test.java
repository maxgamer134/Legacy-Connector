package org.kylepitcock.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.util.FoodStats;
import net.minecraft.world.food.FoodData;
import org.junit.jupiter.api.Test;

/** A mod's own FoodStats (set as a player's foodStats) gets the modern game's eating through its addStats override. */
class LegacyFoodData1122Test {
    /** Doubles what is eaten, the way a mod's food stats change the gain. */
    public static class DoublingStats extends FoodStats {
        int calls;

        @Override
        public void addStats(int foodLevelIn, float foodSaturationModifier) {
            calls++;
            super.addStats(foodLevelIn * 2, foodSaturationModifier);
        }
    }

    @Test
    void eatingReachesTheModsAddStats() {
        var stats = new DoublingStats();
        FoodData data = stats.mcc$modern();
        data.setFoodLevel(0);
        data.eat(3, 0.5F);
        assertEquals(1, stats.calls);
        assertEquals(6, data.getFoodLevel());
        assertSame(stats, FoodStats.mcc$of(data));
    }

    @Test
    void plainStatsEatAsTheModernGame() {
        var stats = new FoodStats();
        FoodData data = stats.mcc$modern();
        data.setFoodLevel(0);
        data.eat(3, 0.5F);
        assertEquals(3, data.getFoodLevel());
    }
}
