package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Tasked1122;

/** A task that a mod adds to one of the game's mobs is asked as often as 1.12.2 asked it: to start in one tick of three, to go on in every tick. */
class TaskTurns1122Test {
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
        public boolean shouldContinueExecuting() {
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
        var legacy = HostedMob1122.in(Tasked1122.class, BlocksLevel.of(Map.of()).withWorldData());
        mob = (Mob) legacy.mcc$entity;
        selector = new GoalSelector(() -> InactiveProfiler.INSTANCE);
        targetGoals = new GoalSelector(() -> InactiveProfiler.INSTANCE);
        Allocated.set(mob, Mob.class, "goalSelector", selector);
        Allocated.set(mob, Mob.class, "targetSelector", targetGoals);
        tasks = new EntityAITasks();
        tasks.mcc$bindGoals(legacy, false);
        targets = new EntityAITasks();
        targets.mcc$bindGoals(legacy, true);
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
            public boolean shouldContinueExecuting() {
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

    @Test
    void aGoalOfTheGameThatIsAddedAgainKeepsItsTurns() {
        int[] asked = {0};
        Goal own = new Goal() {
            @Override
            public boolean canUse() {
                asked[0]++;
                return false;
            }
        };
        selector.addGoal(5, own);
        var entry = EntityAITasks.mcc$get$taskEntries(tasks).iterator().next();
        tasks.removeTask(entry.action);
        tasks.addTask(1, entry.action);
        assertEquals(1, selector.getAvailableGoals().size());
        ticks(selector, 60);
        assertEquals(30, asked[0]);
    }

    @Test
    void aTargetGoalOfTheGameThatIsAddedAgainKeepsItsFlag() {
        Goal own = new Goal() {
            @Override
            public boolean canUse() {
                return true;
            }
        };
        own.setFlags(java.util.EnumSet.of(Goal.Flag.TARGET));
        targetGoals.addGoal(1, own);
        var task = EntityAITasks.mcc$get$taskEntries(targets).iterator().next().action;
        targets.removeTask(task);
        targets.addTask(3, task);
        assertEquals(java.util.EnumSet.of(Goal.Flag.TARGET), targetGoals.getAvailableGoals().iterator().next().getFlags());
        targets.removeTask(task);
        task.setMutexBits(2); // a mod's own wish counts
        targets.addTask(3, task);
        assertEquals(java.util.EnumSet.of(Goal.Flag.LOOK), targetGoals.getAvailableGoals().iterator().next().getFlags());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void aGoalOfTheGameThatIsAddedAgainIsUpdatedAsOftenAsBefore(boolean everyTick) {
        int[] updates = {0};
        Goal own = new Goal() {
            @Override
            public boolean canUse() {
                return true;
            }

            @Override
            public boolean requiresUpdateEveryTick() {
                return everyTick;
            }

            @Override
            public void tick() {
                updates[0]++;
            }
        };
        selector.addGoal(5, own);
        ticks(selector, 2); // it runs from here on
        updates[0] = 0;
        ticks(selector, 60);
        int before = updates[0];
        assertEquals(everyTick ? 60 : 30, before);
        var task = EntityAITasks.mcc$get$taskEntries(tasks).iterator().next().action;
        tasks.removeTask(task);
        tasks.addTask(1, task);
        ticks(selector, 2);
        updates[0] = 0;
        ticks(selector, 60);
        assertEquals(before, updates[0]);
    }

    /** Mods read the chance, and the old task draws with it once a mod changes its class. */
    @Test
    void theOldTaskOfATargetGoalHasTheChanceTheGoalWasGiven() throws ReflectiveOperationException {
        targetGoals.addGoal(1, new net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<>(mob, net.minecraft.world.entity.player.Player.class, false));
        var task = EntityAITasks.mcc$get$taskEntries(targets).iterator().next().action;
        var type = legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget.class;
        assertInstanceOf(type, task);
        var chance = type.getDeclaredField("targetChance");
        chance.setAccessible(true);
        assertEquals(10, chance.getInt(task));
    }

    @Test
    void aFlagThatIsOffHoldsATaskBackOnlyWhileAnotherRuns() {
        var hosted = new EntityAITasks(); // the list of a mod's own mob
        var task = new Counting(1);
        hosted.disableControlFlag(1);
        hosted.addTask(1, task);
        hosted.onUpdateTasks();
        assertEquals(1, task.starts);
        for (int i = 0; i < 3; i++) hosted.onUpdateTasks();
        assertEquals(1, task.ends, "the next whole round looks at the flags");
        var other = new Counting(2);
        var both = new EntityAITasks();
        both.disableControlFlag(1);
        both.addTask(1, other);
        var held = new Counting(1);
        both.addTask(2, held);
        both.onUpdateTasks();
        assertEquals(1, other.starts);
        assertEquals(0, held.turns);
    }
}
