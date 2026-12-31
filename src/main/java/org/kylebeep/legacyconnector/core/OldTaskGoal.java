package org.kylebeep.legacyconnector.core;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * An AI task that a 1.7.10 or 1.12.2 mod added to one of the game's mobs, asked as often as the old task list asked it: whether to start in one tick
 * of three, whether to go on in every tick. Today's selector asks both in every second tick only, so a task started half as often again, and a count
 * or chance in its "go on" took twice as long.
 *
 * <p>The selector comes by in every second tick, so two of three of its rounds are taken: the turns are two and four ticks apart instead of three.
 * All tasks of a mob take the same rounds, as they did in the old list.</p>
 */
public abstract class OldTaskGoal extends Goal {
    /** Null: every round is taken (a goal of today's game that a mod took out and added again counts on that). */
    private final Mob mob;
    /** Whether the task was asked to go on, or started, since its last update. */
    private boolean asked;
    /** The task ended between two rounds; the selector lets go of it in its next one. */
    private boolean ended;

    protected OldTaskGoal(Mob mob) {
        this.mob = mob;
    }

    protected abstract boolean shouldStart();

    protected abstract boolean goesOn();

    protected abstract void begin();

    protected abstract void end();

    protected abstract void update();

    /** The flags of a task's mutex bits: 1 moving, 2 looking, 4 jumping; for a target task 1 is the target, as in the game's own old target tasks. */
    protected static EnumSet<Flag> flags(int bits, boolean target) {
        EnumSet<Flag> flags = EnumSet.noneOf(Flag.class);
        if ((bits & 1) != 0) flags.add(target ? Flag.TARGET : Flag.MOVE);
        if ((bits & 2) != 0) flags.add(Flag.LOOK);
        if ((bits & 4) != 0) flags.add(Flag.JUMP);
        return flags;
    }

    @Override
    public final boolean canUse() {
        if (mob != null && Math.floorMod((mob.tickCount + mob.getId()) >> 1, 3) == 2) return false;
        return shouldStart();
    }

    @Override
    public final boolean canContinueToUse() {
        if (ended) return false;
        asked = true;
        return goesOn();
    }

    @Override
    public final void start() {
        ended = false;
        asked = true;
        begin();
    }

    @Override
    public final void stop() {
        boolean told = ended;
        ended = false;
        if (!told) end();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public final void tick() {
        if (ended) return;
        if (mob != null && !asked && !goesOn()) {
            ended = true;
            end();
            return;
        }
        asked = false;
        update();
    }
}
