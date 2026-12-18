package org.kylepitcock.legacyconnector.v1_17_1.migrate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.TickPriority;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Minecraft 1.16's and 1.17's {@code ServerTickList}: the scheduled block or fluid ticks of a server level ({@code serverLevel.getBlockTicks()},
 * {@code getLiquidTicks()}). 1.18 replaced it by {@link LevelTicks} with one {@link LevelChunkTicks} per chunk; forward stage A2 renames the class
 * here and {@link Ticks1171} answers the getters with this view of the host's ticks. Scheduling goes through the level, so the delay counts from
 * the level's time as it did in 1.16.
 */
public class ServerTickList1171<T> implements TickList1171<T> {
    private final ServerLevel level;
    private final boolean fluids;

    public ServerTickList1171(ServerLevel level, boolean fluids) {
        this.level = level;
        this.fluids = fluids;
    }

    @SuppressWarnings("unchecked")
    private LevelTicks<T> ticks() {
        return (LevelTicks<T>) (fluids ? level.getFluidTicks() : level.getBlockTicks());
    }

    @SuppressWarnings("unchecked")
    private LevelChunkTicks<T> chunkTicks(LevelChunk chunk) {
        return (LevelChunkTicks<T>) (Object) (fluids ? chunk.getFluidTicks() : chunk.getBlockTicks());
    }

    @Override
    public boolean hasScheduledTick(BlockPos pos, T type) {
        return ticks().hasScheduledTick(pos, type);
    }

    @Override
    public void scheduleTick(BlockPos pos, T type, int delay, TickPriority priority) {
        if (fluids) level.scheduleTick(pos, (Fluid) type, delay, priority);
        else level.scheduleTick(pos, (Block) type, delay, priority);
    }

    @Override
    public boolean willTickThisTick(BlockPos pos, T type) {
        return ticks().willTickThisTick(pos, type);
    }

    @Override
    public int size() {
        return ticks().count();
    }

    /** {@code tick()}: the level ticks its own lists since 1.18. */
    public void tick() {
    }

    /**
     * {@code fetchTicksInChunk(pos, remove, includeRunning)}: the ticks scheduled in a loaded chunk (none for a chunk that is not loaded); with
     * {@code remove} they are taken out of the level. Ticks already taken for this game tick are no longer in the chunk, so {@code includeRunning}
     * changes nothing.
     */
    public List<TickNextTickData1171<T>> fetchTicksInChunk(ChunkPos pos, boolean remove, boolean includeRunning) {
        List<TickNextTickData1171<T>> out = new ArrayList<>();
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null) return out;
        LevelChunkTicks<T> ticks = chunkTicks(chunk);
        ticks.getAll().forEach(t -> out.add(TickNextTickData1171.of(t)));
        if (remove) ticks.removeIf(t -> true);
        return out;
    }

    /** {@code fetchTicksInArea(box, remove, includeRunning)}: the ticks of the loaded chunks inside the box. */
    public List<TickNextTickData1171<T>> fetchTicksInArea(BoundingBox box, boolean remove, boolean includeRunning) {
        List<TickNextTickData1171<T>> out = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                LevelChunkTicks<T> ticks = chunkTicks(chunk);
                ticks.getAll().filter(t -> box.isInside(t.pos())).forEach(t -> out.add(TickNextTickData1171.of(t)));
                if (remove) ticks.removeIf(t -> box.isInside(t.pos()));
            }
        }
        return out;
    }

    /** {@code copy(box, offset)}: schedules the box's ticks again moved by the offset. */
    public void copy(BoundingBox box, BlockPos offset) {
        ticks().copyArea(box, offset);
    }

    /** Schedules a tick taken from another list (the due time it carries counts from now, as 1.16's {@code TickNextTickData} did when re-added). */
    public void add(TickNextTickData1171<T> data) {
        long delay = Math.max(0L, data.triggerTick - level.getGameTime());
        scheduleTick(data.pos, data.getType(), (int) Math.min(Integer.MAX_VALUE, delay), data.priority);
    }
}
