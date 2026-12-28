package org.kylebeep.legacyconnector.v1_13_2.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.13 subclass of the nearest target goal reads of it ({@link Goals1132}). */
class TargetGoals1132Test {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void ownerAndSorterAreThoseOfTheGoal() throws Exception {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of()).withWorldData().withServer();
        Zombie zombie = new Zombie(EntityType.ZOMBIE, level);
        var goal = new NearestAttackableTargetGoal<>(zombie, Pig.class, true);
        assertSame(zombie, Gaps1132.goalMob(goal));
        Pig near = new Pig(EntityType.PIG, level);
        near.setPos(2, 0, 0);
        Cow far = new Cow(EntityType.COW, level);
        far.setPos(9, 0, 0);
        List<net.minecraft.world.entity.Entity> found = new ArrayList<>(List.of(far, near));
        found.sort(Gaps1132.targetSorter(goal));
        assertEquals(List.of(near, far), found);
        assertFalse(Gaps1132.targetSelector(goal).test(null));
    }
}
