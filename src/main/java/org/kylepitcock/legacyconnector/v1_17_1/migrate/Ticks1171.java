package org.kylepitcock.legacyconnector.v1_17_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickContainerAccess;
import net.minecraft.world.ticks.TickPriority;

/**
 * Forward stage A2 (1.17.1 to 1.18.2), tick lists: {@code getBlockTicks()} and {@code getLiquidTicks()} of a level, a generation region or a chunk
 * answer a {@link TickList1171} over the host's ticks ({@code forward/1.17.1/mc-calls.tsv}). A level schedules through its own {@code scheduleTick}
 * (the delay counted from the level's time, as 1.17 did); a chunk that is still generating has no time yet, so its tick is saved due at load, which is
 * when 1.17's proto chunk ticks ran too.
 */
public final class Ticks1171 {
    private Ticks1171() {
    }

    public static TickList1171<Block> blockTicks(Object owner) {
        return of(owner, false);
    }

    public static TickList1171<Fluid> liquidTicks(Object owner) {
        return of(owner, true);
    }

    /** {@code serverLevel.getBlockTicks()} of 1.16 and 1.17 (typed {@code ServerTickList}). */
    public static ServerTickList1171<Block> serverBlockTicks(Object level) {
        return new ServerTickList1171<>((net.minecraft.server.level.ServerLevel) level, false);
    }

    /** {@code serverLevel.getLiquidTicks()} of 1.16 and 1.17. */
    public static ServerTickList1171<Fluid> serverLiquidTicks(Object level) {
        return new ServerTickList1171<>((net.minecraft.server.level.ServerLevel) level, true);
    }

    @SuppressWarnings("unchecked")
    private static <T> TickList1171<T> of(Object owner, boolean fluids) {
        if (owner instanceof LevelChunk chunk) owner = chunk.getLevel();
        if (owner instanceof LevelAccessor level) return (TickList1171<T>) new LevelView<>(level, fluids);
        if (owner instanceof ChunkAccess chunk) return (TickList1171<T>) new ChunkView<>(chunk, fluids);
        throw new IllegalArgumentException("not a level or chunk: " + owner);
    }

    private record LevelView<T>(LevelAccessor level, boolean fluids) implements TickList1171<T> {
        @Override
        public boolean hasScheduledTick(BlockPos pos, T type) {
            return fluids ? level.getFluidTicks().hasScheduledTick(pos, (Fluid) type) : level.getBlockTicks().hasScheduledTick(pos, (Block) type);
        }

        @Override
        public void scheduleTick(BlockPos pos, T type, int delay, TickPriority priority) {
            if (fluids) level.scheduleTick(pos, (Fluid) type, delay, priority);
            else level.scheduleTick(pos, (Block) type, delay, priority);
        }

        @Override
        public boolean willTickThisTick(BlockPos pos, T type) {
            return fluids ? level.getFluidTicks().willTickThisTick(pos, (Fluid) type) : level.getBlockTicks().willTickThisTick(pos, (Block) type);
        }

        @Override
        public int size() {
            return fluids ? level.getFluidTicks().count() : level.getBlockTicks().count();
        }
    }

    private record ChunkView<T>(ChunkAccess chunk, boolean fluids) implements TickList1171<T> {
        @SuppressWarnings("unchecked")
        private TickContainerAccess<T> ticks() {
            return (TickContainerAccess<T>) (fluids ? chunk.getFluidTicks() : chunk.getBlockTicks());
        }

        @Override
        public boolean hasScheduledTick(BlockPos pos, T type) {
            return ticks().hasScheduledTick(pos, type);
        }

        @Override
        public void scheduleTick(BlockPos pos, T type, int delay, TickPriority priority) {
            ticks().schedule(new ScheduledTick<>(type, pos, delay, priority, 0L));
        }

        @Override
        public boolean willTickThisTick(BlockPos pos, T type) {
            return false; // a generating chunk does not tick
        }

        @Override
        public int size() {
            return ticks().count();
        }
    }
}
