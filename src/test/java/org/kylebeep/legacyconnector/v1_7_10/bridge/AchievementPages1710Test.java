package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.stats.Achievement;
import legacyconnector.v1_7_10.net.minecraftforge.common.AchievementPage;
import org.junit.jupiter.api.Test;

/** Pages of mods that list their achievements themselves, asked while the data pack is made: no player exists yet. */
class AchievementPages1710Test {
    @Test
    void aPageThatNeedsAPlayerCountsAsItWasMade() {
        AchievementPage unlockedOnly = new AchievementPage("Tea") {
            @Override
            public List<Achievement> getAchievements() {
                throw new NullPointerException("no player");
            }
        };
        assertEquals(List.of(), Achievements1710.achievementsOf(unlockedOnly));
    }

    @Test
    void aPageMayAnswerNothing() {
        AchievementPage none = new AchievementPage("None") {
            @Override
            public List<Achievement> getAchievements() {
                return null;
            }
        };
        assertEquals(List.of(), Achievements1710.achievementsOf(none));
    }
}
