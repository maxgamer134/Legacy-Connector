package org.kylepitcock.legacyconnector.v1_17_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;

/**
 * Minecraft 1.16's and 1.17's {@code TickNextTickData} (a scheduled tick: position, block or fluid, the game time it is due, priority). 1.18 made
 * it {@link ScheduledTick}; forward stage A2 renames the class here. {@link ServerTickList1171#fetchTicksInChunk} answers these.
 */
public class TickNextTickData1171<T> {
    public final BlockPos pos;
    public final long triggerTick;
    public final TickPriority priority;
    private final T type;

    public TickNextTickData1171(BlockPos pos, T type) {
        this(pos, type, 0L, TickPriority.NORMAL);
    }

    public TickNextTickData1171(BlockPos pos, T type, long triggerTick, TickPriority priority) {
        this.pos = pos.immutable();
        this.type = type;
        this.triggerTick = triggerTick;
        this.priority = priority;
    }

    public T getType() {
        return type;
    }

    static <T> TickNextTickData1171<T> of(ScheduledTick<T> tick) {
        return new TickNextTickData1171<>(tick.pos(), tick.type(), tick.triggerTick(), tick.priority());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TickNextTickData1171<?> other && pos.equals(other.pos) && type == other.type;
    }

    @Override
    public int hashCode() {
        return pos.hashCode();
    }

    @Override
    public String toString() {
        return type + ": " + pos + ", " + triggerTick + ", " + priority;
    }
}
