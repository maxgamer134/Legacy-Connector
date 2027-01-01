package legacyconnector.v1_7_10.net.minecraft.entity.ai;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Legacy AI scheduler. Every third tick each task is re-evaluated (start when allowed and wanted, stop when it no
 * longer may continue); in between, running tasks are only checked for continuation. A task may run when every
 * running task of equal or higher priority uses disjoint mutex bits, and no running lower-priority task it would
 * displace is uninterruptible.
 */
public class EntityAITasks {
    public List<EntityAITaskEntry> taskEntries = new ArrayList<>();
    private final List<EntityAITaskEntry> executingTaskEntries = new ArrayList<>();
    private int tickCount;
    private int tickRate = 3;

    public EntityAITasks() {
    }

    /** {@code new EntityAITasks(world.theProfiler)}: the legacy profiler records nothing for the AI (the modern one profiles the goals). */
    public EntityAITasks(legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
    }

    /** The tasks of a modern mob's view: added tasks run as goals of the mob (null for a legacy mob, which runs {@link #onUpdateTasks}). */
    private net.minecraft.world.entity.ai.goal.GoalSelector mcc$selector;
    private net.minecraft.world.entity.Mob mcc$mob;
    private boolean mcc$target;
    /** The goals of the added tasks, null until there is one: a legacy mob never has any. */
    private java.util.Map<EntityAIBase, net.minecraft.world.entity.ai.goal.Goal> mcc$goals;

    /** Makes this the task list of a modern mob ({@code target}: its target tasks). */
    public void mcc$host(net.minecraft.world.entity.Mob mob, net.minecraft.world.entity.ai.goal.GoalSelector selector, boolean target) {
        this.mcc$mob = mob;
        this.mcc$selector = selector;
        this.mcc$target = target;
    }

    /** The mob's world was left: the list stays, the game's goals (which hold the mob and its level) go. */
    public final void mcc$left() {
        mcc$selector = null;
        mcc$mob = null;
        mcc$goals = null;
    }

    public void addTask(int priority, EntityAIBase task) {
        taskEntries.add(new EntityAITaskEntry(priority, task));
        if (mcc$selector != null && task != null) {
            net.minecraft.world.entity.ai.goal.Goal goal = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyTaskGoal.of(task, mcc$target, mcc$mob);
            if (mcc$goals == null) mcc$goals = new java.util.IdentityHashMap<>();
            mcc$goals.put(task, goal);
            mcc$selector.addGoal(priority, goal);
        }
    }

    public void removeTask(EntityAIBase task) {
        if (mcc$selector != null && mcc$goals != null) {
            net.minecraft.world.entity.ai.goal.Goal goal = mcc$goals.remove(task);
            if (goal != null) mcc$selector.removeGoal(goal);
        }
        Iterator<EntityAITaskEntry> it = taskEntries.iterator();
        while (it.hasNext()) {
            EntityAITaskEntry e = it.next();
            if (e.action == task) {
                if (executingTaskEntries.remove(e)) e.action.resetTask();
                it.remove();
            }
        }
    }

    public void onUpdateTasks() {
        List<EntityAITaskEntry> starting = new ArrayList<>();
        if (tickCount++ % tickRate == 0) {
            for (EntityAITaskEntry e : new ArrayList<>(taskEntries)) {
                boolean running = executingTaskEntries.contains(e);
                if (running) {
                    if (canUse(e) && canContinue(e)) continue;
                    e.action.resetTask();
                    executingTaskEntries.remove(e);
                }
                if (canUse(e) && e.action.shouldExecute()) {
                    starting.add(e);
                    executingTaskEntries.add(e);
                }
            }
        } else {
            Iterator<EntityAITaskEntry> it = executingTaskEntries.iterator();
            while (it.hasNext()) {
                EntityAITaskEntry e = it.next();
                if (!e.action.continueExecuting()) {
                    e.action.resetTask();
                    it.remove();
                }
            }
        }
        for (EntityAITaskEntry e : starting) e.action.startExecuting();
        for (EntityAITaskEntry e : new ArrayList<>(executingTaskEntries)) e.action.updateTask();
    }

    private boolean canContinue(EntityAITaskEntry e) {
        return e.action.continueExecuting();
    }

    private boolean canUse(EntityAITaskEntry e) {
        for (EntityAITaskEntry other : taskEntries) {
            if (other == e || !executingTaskEntries.contains(other)) continue;
            if (e.priority >= other.priority) {
                if (!areTasksCompatible(e, other)) return false;
            } else if (!other.action.isInterruptible()) {
                return false;
            }
        }
        return true;
    }

    private boolean areTasksCompatible(EntityAITaskEntry a, EntityAITaskEntry b) {
        return (a.action.getMutexBits() & b.action.getMutexBits()) == 0;
    }

    public class EntityAITaskEntry {
        public EntityAIBase action;
        public int priority;

        public EntityAITaskEntry(int priority, EntityAIBase action) {
            this.priority = priority;
            this.action = action;
        }
    }
}
