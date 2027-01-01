package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Map;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;

/**
 * 1.19.2 brain task wrappers that 1.19.4 removed with the move to {@code BehaviorControl} factories ({@code RunIf}, {@code RunSometimes}); rows of
 * {@code forward/1.19.2/mc-calls.tsv} turn {@code new RunIf(...)}/{@code new RunSometimes(...)} into these. The other 1.19.2 task constructors that
 * became factories ({@code new AcquirePoi(...)} is {@code AcquirePoi.create(...)}) are rows onto the vanilla factory itself.
 */
public final class BrainTasks1192 {
    private BrainTasks1192() {}

    /** {@code InteractWith.of(type, distance, otherMobFilter, memory, speed, closeEnough)}: the mob itself had no filter in this form. */
    public static <T extends LivingEntity> BehaviorControl<LivingEntity> interactWith(net.minecraft.world.entity.EntityType<? extends T> type, int distance,
            Predicate<T> other, MemoryModuleType<T> memory, float speed, int closeEnough) {
        return net.minecraft.world.entity.ai.behavior.InteractWith.of(type, distance, entity -> true, other, memory, speed, closeEnough);
    }

    /** {@code new RunIf(predicate, task)}. */
    public static RunIf1192 runIf(Predicate<LivingEntity> predicate, BehaviorControl<LivingEntity> task) {
        return new RunIf1192(predicate, Map.of(), task, false);
    }

    /** {@code new RunIf(predicate, task, checkWhileRunningAlso)}. */
    public static RunIf1192 runIf(Predicate<LivingEntity> predicate, BehaviorControl<LivingEntity> task, boolean checkWhileRunning) {
        return new RunIf1192(predicate, Map.of(), task, checkWhileRunning);
    }

    /** {@code new RunIf(entryCondition, predicate, task, checkWhileRunningAlso)}. */
    public static RunIf1192 runIf(Map<MemoryModuleType<?>, MemoryStatus> entryCondition, Predicate<LivingEntity> predicate,
            BehaviorControl<LivingEntity> task, boolean checkWhileRunning) {
        return new RunIf1192(predicate, entryCondition, task, checkWhileRunning);
    }

    /** {@code new RunIf(entryCondition, task)}. */
    public static RunIf1192 runIf(Map<MemoryModuleType<?>, MemoryStatus> entryCondition, BehaviorControl<LivingEntity> task) {
        return new RunIf1192(entity -> true, entryCondition, task, false);
    }

    /** {@code new RunSometimes(task, interval)}. */
    public static BehaviorControl<LivingEntity> runSometimes(BehaviorControl<LivingEntity> task, UniformInt interval) {
        return new RunSometimes(task, false, interval);
    }

    /** {@code new RunSometimes(task, resetTicks, interval)}. */
    public static BehaviorControl<LivingEntity> runSometimes(BehaviorControl<LivingEntity> task, boolean resetTicks, UniformInt interval) {
        return new RunSometimes(task, resetTicks, interval);
    }

    /**
     * 1.19.2's RunSometimes: between two starts of the task lie {@code interval} start attempts (1.19.2 counted the attempts that passed the task's own
     * start conditions; a {@code BehaviorControl} does not tell them apart, so every attempt counts).
     */
    static final class RunSometimes implements BehaviorControl<LivingEntity> {
        private final BehaviorControl<LivingEntity> task;
        private final UniformInt interval;
        private boolean resetTicks;
        private int ticksUntilNextStart;

        RunSometimes(BehaviorControl<LivingEntity> task, boolean resetTicks, UniformInt interval) {
            this.task = task;
            this.resetTicks = resetTicks;
            this.interval = interval;
        }

        @Override
        public Behavior.Status getStatus() {
            return task.getStatus();
        }

        @Override
        public boolean tryStart(ServerLevel level, LivingEntity entity, long gameTime) {
            if (resetTicks) {
                ticksUntilNextStart = interval.sample(entity.getRandom());
                resetTicks = false;
            }
            if (ticksUntilNextStart > 0) {
                ticksUntilNextStart--;
                return false;
            }
            if (!task.tryStart(level, entity, gameTime)) return false;
            ticksUntilNextStart = interval.sample(entity.getRandom());
            return true;
        }

        @Override
        public void tickOrStop(ServerLevel level, LivingEntity entity, long gameTime) {
            task.tickOrStop(level, entity, gameTime);
        }

        @Override
        public void doStop(ServerLevel level, LivingEntity entity, long gameTime) {
            task.doStop(level, entity, gameTime);
        }

        @Override
        public String debugString() {
            return "RunSometimes: " + task.debugString();
        }
    }
}
