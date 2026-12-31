package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.kylebeep.legacyconnector.core.OldTaskGoal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A legacy AI task ({@code tasks.addTask} on the view of a modern mob, as 1.7.10 mods did for vanilla mobs in a join event or a coremod) run as a goal
 * of that mob. Mutex bits become flags (1 move, 2 look, 4 jump; for a target task 1 is the target); a task that throws stops and is left out from then on.
 */
public final class LegacyTaskGoal extends OldTaskGoal {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static final Set<Class<?>> REPORTED = ConcurrentHashMap.newKeySet();

    final EntityAIBase task;
    private boolean broken;

    LegacyTaskGoal(EntityAIBase task, boolean target, Mob mob) {
        super(mob);
        this.task = task;
        setFlags(flags(task.getMutexBits(), target));
    }

    /** The goal for a task of a mob's tasks ({@code target}: of its target tasks). */
    public static Goal of(EntityAIBase task, boolean target, Mob mob) {
        return new LegacyTaskGoal(task, target, mob);
    }

    private boolean failed(RuntimeException e) {
        broken = true;
        if (REPORTED.add(task.getClass())) LOG.warn("A legacy AI task failed and is left out from now on ({})", task.getClass().getName(), e);
        return false;
    }

    @Override
    protected boolean shouldStart() {
        if (broken) return false;
        try {
            return task.shouldExecute();
        } catch (RuntimeException e) {
            return failed(e);
        }
    }

    @Override
    protected boolean goesOn() {
        if (broken) return false;
        try {
            return task.continueExecuting();
        } catch (RuntimeException e) {
            return failed(e);
        }
    }

    @Override
    public boolean isInterruptable() {
        return task.isInterruptible();
    }

    @Override
    protected void begin() {
        try {
            task.startExecuting();
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    @Override
    protected void end() {
        try {
            task.resetTask();
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    @Override
    protected void update() {
        if (broken) return;
        try {
            task.updateTask();
        } catch (RuntimeException e) {
            failed(e);
        }
    }
}
