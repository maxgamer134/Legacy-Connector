package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.world.entity.Mob;
import org.kylebeep.legacyconnector.core.OldTaskGoal;

/**
 * A 1.12.2 AI task a mod added to a vanilla mob, run by the mob's modern goal selector. Mutex bits become goal flags (1 movement,
 * 2 looking, 4 jumping; for a target task 1 is the target). A task that throws stops running (reported once per class).
 */
public final class LegacyGoal1122 extends OldTaskGoal {
    private final EntityAIBase task;
    private boolean broken;
    private static final java.util.Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** @param mob whose selector runs it */
    public LegacyGoal1122(EntityAIBase task, boolean target, Mob mob) {
        super(task instanceof NativeGoals1122.NativeTask ? null : mob);
        this.task = task;
        // a goal of the game keeps its own flags: 1.12's three bits have no word for the target
        setFlags(task instanceof NativeGoals1122.NativeTask n && n.keepsFlags() ? java.util.EnumSet.copyOf(n.goal().getFlags()) : flags(task.getMutexBits(), target));
    }

    public EntityAIBase task() {
        return task;
    }

    private void fail(Throwable e) {
        broken = true;
        if (FAILED.add(task.getClass())) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("AI task {} failed and was stopped: {}", task.getClass().getName(), e.toString());
        }
    }

    @Override
    protected boolean shouldStart() {
        if (broken) return false;
        try {
            return task.shouldExecute();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    @Override
    protected boolean goesOn() {
        if (broken) return false;
        try {
            return task.shouldContinueExecuting();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** A goal of the game is updated as often as before a mod took it out and added it again. */
    @Override
    public boolean requiresUpdateEveryTick() {
        return !(task instanceof NativeGoals1122.NativeTask n) || n.goal().requiresUpdateEveryTick();
    }

    @Override
    public boolean isInterruptable() {
        return task.isInterruptible();
    }

    @Override
    protected void begin() {
        try {
            task.startExecuting();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    @Override
    protected void end() {
        try {
            task.resetTask();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    @Override
    protected void update() {
        if (broken) return;
        try {
            task.updateTask();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }
}
