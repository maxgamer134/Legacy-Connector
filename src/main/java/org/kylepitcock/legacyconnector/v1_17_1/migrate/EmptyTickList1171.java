package org.kylepitcock.legacyconnector.v1_17_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.ticks.TickPriority;

/**
 * Minecraft 1.16's and 1.17's {@code EmptyTickList}: a tick list that schedules nothing (mods' fake and preview levels answer it from
 * {@code getBlockTicks()}). Forward stage A2 renames the class here; 1.18's counterpart is {@code BlackholeTickAccess}.
 */
public class EmptyTickList1171<T> implements TickList1171<T> {
    private static final EmptyTickList1171<Object> INSTANCE = new EmptyTickList1171<>();

    @SuppressWarnings("unchecked")
    public static <T> EmptyTickList1171<T> empty() {
        return (EmptyTickList1171<T>) INSTANCE;
    }

    @Override
    public boolean hasScheduledTick(BlockPos pos, T type) {
        return false;
    }

    @Override
    public void scheduleTick(BlockPos pos, T type, int delay) {
    }

    @Override
    public void scheduleTick(BlockPos pos, T type, int delay, TickPriority priority) {
    }

    @Override
    public boolean willTickThisTick(BlockPos pos, T type) {
        return false;
    }

    @Override
    public int size() {
        return 0;
    }
}
