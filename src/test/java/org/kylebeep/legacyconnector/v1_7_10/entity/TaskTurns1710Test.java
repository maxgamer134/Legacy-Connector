package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Tasked1710;

/** A task that a mod adds to one of the game's mobs is asked as often as 1.7.10 asked it: to start in one tick of three, to go on in every tick. */
class TaskTurns1710Test {
    private Mob mob;
    private GoalSelector selector;
    private GoalSelector targetGoals;
    private EntityAITasks tasks;
    private EntityAITasks targets;

    /** A task that counts; it wants to start once, and stops when it was asked to go on often enough. */
    private static class Counting extends EntityAIBase {
        int wishes = Integer.MAX_VALUE;
        int stamina = Integer.MAX_VALUE;
        int starts, goOns, updates, ends, turns;

        Counting(int bits) {
            setMutexBits(bits);
        }

        @Override
        public boolean shouldExecute() {
            turns++;
            return wishes-- > 0;
        }

        @Override
        public boolean continueExecuting() {
            goOns++;
            return goOns < stamina;
        }

        @Override
        public void startExecuting() {
            starts++;
        }

        @Override
        public void updateTask() {
            updates++;
        }

        @Override
        public void resetTask() {
            ends++;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void aMob() throws ReflectiveOperationException {
        var legacy = HostedMob1710.in(Tasked1710.class, BlocksLevel.of(Map.of()).withWorldData());
        mob = (Mob) legacy.mcc$entity;
        selector = new GoalSelector(() -> InactiveProfiler.INSTANCE);
        targetGoals = new GoalSelector(() -> InactiveProfiler.INSTANCE);
        tasks = new EntityAITasks((legacyconnector.v1_7_10.net.minecraft.profiler.Profiler) null);
        tasks.mcc$host(mob, selector, false);
        targets = new EntityAITasks((legacyconnector.v1_7_10.net.minecraft.profiler.Profiler) null);
        targets.mcc$host(mob, targetGoals, true);
        mob.tickCount = 2;
    }

    /** Lets time pass as Mob.serverAiStep does: a whole round in every second tick, only updates in between. */
    private void ticks(GoalSelector goals, int count) {
        for (int i = 0; i < count; i++) {
            mob.tickCount++;
            if ((mob.tickCount + mob.getId()) % 2 != 0) goals.tickRunningGoals(false);
            else goals.tick();
        }
    }

    @Test
    void itIsAskedToStartInOneTickOfThree() {
        var idle = new Counting(1);
        idle.wishes = 0;
        tasks.addTask(3, idle);
        ticks(selector, 60);
        assertEquals(20, idle.turns);
    }

    @Test
    void itIsAskedToGoOnInEveryTick() {
        var running = new Counting(1);
        tasks.addTask(3, running);
        ticks(selector, 60);
        assertEquals(1, running.starts);
        assertTrue(running.updates >= 55, () -> "updates: " + running.updates);
        assertEquals(running.updates - 1, running.goOns, "every tick but the one it starts in");
    }

    @Test
    void itStopsInTheTickItWantsTo() {
        for (int stamina = 1; stamina <= 6; stamina++) {
            var tired = new Counting(1);
            tired.wishes = 1;
            tired.stamina = stamina;
            tasks.addTask(3, tired);
            ticks(selector, 30);
            assertEquals(stamina, tired.goOns);
            assertEquals(stamina, tired.updates, "the start and every tick it went on");
            assertEquals(1, tired.ends, "it is told once");
            tasks.removeTask(tired);
            assertEquals(1, tired.ends);
        }
    }

    @Test
    void itStartsAgainAfterItStopped() {
        var again = new Counting(1) {
            @Override
            public boolean continueExecuting() {
                goOns++;
                return goOns % 5 != 0;
            }
        };
        tasks.addTask(3, again);
        ticks(selector, 60);
        assertTrue(again.starts > 5, () -> "starts: " + again.starts);
        assertTrue(again.starts - again.ends <= 1 && again.starts >= again.ends, () -> again.starts + " starts, " + again.ends + " ends");
    }

    @Test
    void allTasksOfAMobTakeTheSameTurns() {
        var first = new Counting(1);
        var second = new Counting(1);
        first.wishes = second.wishes = 0;
        tasks.addTask(1, first);
        ticks(selector, 7);
        tasks.addTask(2, second);
        int before = first.turns;
        ticks(selector, 30);
        assertEquals(first.turns - before, second.turns);
    }

    @Test
    void targetTasksShareTheTargetByTheirBits() {
        var none = new Counting(0);
        var target = new Counting(1);
        var other = new Counting(2);
        var refused = new Counting(1);
        targets.addTask(1, target);
        targets.addTask(2, none);
        targets.addTask(3, other);
        targets.addTask(4, refused);
        ticks(targetGoals, 12);
        assertEquals(1, target.starts);
        assertEquals(1, none.starts, "no bits, nobody in its way");
        assertEquals(1, other.starts, "another bit");
        assertEquals(0, refused.starts, "the same bit");
    }
}
