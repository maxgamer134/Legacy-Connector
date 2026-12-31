package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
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
     * {@code fetchTicksInChunk(pos, remove, skipCompleted)}: 1.16's box for a chunk reaches two blocks into its west and north neighbours
     * ({@code x} from {@code chunkX * 16 - 2} up to, not including, {@code chunkX * 16 + 16}; the same for {@code z}; any height).
     */
    public List<TickNextTickData1171<T>> fetchTicksInChunk(ChunkPos pos, boolean remove, boolean skipCompleted) {
        int x0 = (pos.x << 4) - 2;
        int z0 = (pos.z << 4) - 2;
        return fetch(x0, z0, x0 + 18, z0 + 18, remove, skipCompleted);
    }

    /** {@code fetchTicksInArea(box, remove, skipCompleted)}: 1.16 tested the box's x and z with an exclusive maximum and ignored the height. */
    public List<TickNextTickData1171<T>> fetchTicksInArea(BoundingBox box, boolean remove, boolean skipCompleted) {
        return fetch(box.minX(), box.minZ(), box.maxX(), box.maxZ(), remove, skipCompleted);
    }

    /**
     * 1.16's {@code fetchTicksInArea}: the scheduled ticks of the area (here: of its loaded chunks) in due order, then the ticks taken to run in this
     * game tick and not run yet, then, unless {@code skipCompleted}, the ones already run in this game tick; {@code remove} takes all of them out
     * (a taken tick then does not run). 1.18's {@link LevelTicks} keeps the last two in private lists, read here.
     */
    private List<TickNextTickData1171<T>> fetch(int x0, int z0, int x1, int z1, boolean remove, boolean skipCompleted) {
        java.util.function.Predicate<ScheduledTick<T>> inside = t -> {
            int x = t.pos().getX(), z = t.pos().getZ();
            return x >= x0 && x < x1 && z >= z0 && z < z1;
        };
        List<ScheduledTick<T>> pending = new ArrayList<>();
        for (int cx = x0 >> 4; cx <= (x1 - 1) >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= (z1 - 1) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                LevelChunkTicks<T> ticks = chunkTicks(chunk);
                ticks.getAll().filter(inside).forEach(pending::add);
                if (remove) ticks.removeIf(inside);
            }
        }
        pending.sort(ScheduledTick.DRAIN_ORDER);
        List<TickNextTickData1171<T>> out = new ArrayList<>();
        pending.forEach(t -> out.add(TickNextTickData1171.of(t)));
        LevelTicks<T> ticks = ticks();
        java.util.Queue<ScheduledTick<T>> running = RunningTicks.toRun(ticks);
        if (running != null) {
            running.stream().filter(inside).forEach(t -> out.add(TickNextTickData1171.of(t)));
            if (remove && running.removeIf(inside)) RunningTicks.toRunSet(ticks).removeIf(t -> t.pos().getX() >= x0 && t.pos().getX() < x1
                    && t.pos().getZ() >= z0 && t.pos().getZ() < z1);
        }
        List<ScheduledTick<T>> done = RunningTicks.alreadyRun(ticks);
        if (done != null) {
            if (!skipCompleted) done.stream().filter(inside).forEach(t -> out.add(TickNextTickData1171.of(t)));
            if (remove) done.removeIf(inside);
        }
        return out;
    }

    /** {@code LevelTicks}' private lists of the game tick being run. */
    /**
     * The tick the server runs right now on this block, for a hook of 1.14's to 1.17's {@code ServerLevel.tickBlock(TickNextTickData)}: 1.21.1 hands over only
     * its place and block, and has put the tick at the end of the ones already run. One without its time when it is not found there.
     */
    public static TickNextTickData1171<net.minecraft.world.level.block.Block> runningBlock(BlockPos pos, net.minecraft.world.level.block.Block block) {
        return running(pos, block, net.minecraft.server.level.ServerLevel::getBlockTicks);
    }

    /** As {@link #runningBlock}, for {@code ServerLevel.tickLiquid(TickNextTickData)}. */
    public static TickNextTickData1171<net.minecraft.world.level.material.Fluid> runningFluid(BlockPos pos, net.minecraft.world.level.material.Fluid fluid) {
        return running(pos, fluid, net.minecraft.server.level.ServerLevel::getFluidTicks);
    }

    private static <T> TickNextTickData1171<T> running(BlockPos pos, T type, java.util.function.Function<net.minecraft.server.level.ServerLevel, LevelTicks<T>> ticks) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (var level : server.getAllLevels()) {
                TickNextTickData1171<T> found = lastRun(ticks.apply(level), pos, type);
                if (found != null) return found;
            }
        }
        return new TickNextTickData1171<>(pos, type);
    }

    static <T> TickNextTickData1171<T> lastRun(LevelTicks<T> ticks, BlockPos pos, T type) {
        List<ScheduledTick<T>> run = RunningTicks.alreadyRun(ticks);
        if (run == null || run.isEmpty()) return null;
        ScheduledTick<T> last = run.get(run.size() - 1);
        return last.type() == type && last.pos().equals(pos) ? TickNextTickData1171.of(last) : null;
    }

    private static final class RunningTicks {
        private static final java.lang.invoke.VarHandle TO_RUN;
        private static final java.lang.invoke.VarHandle TO_RUN_SET;
        private static final java.lang.invoke.VarHandle ALREADY_RUN;

        static {
            java.lang.invoke.VarHandle toRun = null, toRunSet = null, alreadyRun = null;
            try {
                var lookup = java.lang.invoke.MethodHandles.privateLookupIn(LevelTicks.class, java.lang.invoke.MethodHandles.lookup());
                toRun = lookup.findVarHandle(LevelTicks.class, "toRunThisTick", java.util.Queue.class);
                toRunSet = lookup.findVarHandle(LevelTicks.class, "toRunThisTickSet", java.util.Set.class);
                alreadyRun = lookup.findVarHandle(LevelTicks.class, "alreadyRunThisTick", List.class);
            } catch (ReflectiveOperationException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("LevelTicks layout changed: running ticks are not fetched", e);
            }
            TO_RUN = toRun;
            TO_RUN_SET = toRunSet;
            ALREADY_RUN = alreadyRun;
        }

        @SuppressWarnings("unchecked")
        static <T> java.util.Queue<ScheduledTick<T>> toRun(LevelTicks<T> ticks) {
            return TO_RUN == null ? null : (java.util.Queue<ScheduledTick<T>>) TO_RUN.get(ticks);
        }

        @SuppressWarnings("unchecked")
        static java.util.Set<ScheduledTick<?>> toRunSet(LevelTicks<?> ticks) {
            return TO_RUN_SET == null ? new java.util.HashSet<>() : (java.util.Set<ScheduledTick<?>>) TO_RUN_SET.get(ticks);
        }

        @SuppressWarnings("unchecked")
        static <T> List<ScheduledTick<T>> alreadyRun(LevelTicks<T> ticks) {
            return ALREADY_RUN == null ? null : (List<ScheduledTick<T>>) ALREADY_RUN.get(ticks);
        }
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

    /** Takes one scheduled tick (position and block or fluid) out of its loaded chunk; false when none was scheduled there. */
    boolean unschedule(TickNextTickData1171<?> data) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(data.pos.getX() >> 4, data.pos.getZ() >> 4);
        if (chunk == null) return false;
        LevelChunkTicks<T> ticks = chunkTicks(chunk);
        boolean[] removed = {false};
        ticks.removeIf(t -> {
            boolean match = t.pos().equals(data.pos) && t.type() == data.getType();
            if (match) removed[0] = true;
            return match;
        });
        return removed[0];
    }

    /** The ticks scheduled in the loaded chunks, in 1.16's order (due time, then priority). */
    Scheduled<T> scheduled() {
        Scheduled<T> out = new Scheduled<>(this::add, this::unschedule);
        for (net.minecraft.server.level.ChunkHolder holder : level.getChunkSource().chunkMap.getChunks()) {
            LevelChunk chunk = holder.getTickingChunk();
            if (chunk != null) chunkTicks(chunk).getAll().forEach(t -> out.fill(TickNextTickData1171.of(t)));
        }
        return out;
    }

    /** 1.16/1.17's {@code tickNextTickSet} field: every scheduled tick of the level ({@link Scheduled}). */
    public static <T> java.util.Set<TickNextTickData1171<T>> tickNextTickSet(ServerTickList1171<T> list) {
        return list.scheduled();
    }

    /** 1.16/1.17's {@code tickNextTickList} field: the same ticks sorted by due time. */
    public static <T> java.util.TreeSet<TickNextTickData1171<T>> tickNextTickList(ServerTickList1171<T> list) {
        return list.scheduled();
    }

    /**
     * 1.16's sets of scheduled ticks ({@code tickNextTickSet}, {@code tickNextTickList}), as 1.18+ answers them: a copy of the loaded chunks' ticks
     * taken when the field is read. Removing an entry (directly, through the iterator, {@code removeIf}, {@code clear}) unschedules that tick in the
     * level and adding one schedules it, as editing 1.16's sets did; the copy does not follow ticks scheduled or run after it was taken.
     */
    static final class Scheduled<T> extends java.util.TreeSet<TickNextTickData1171<T>> {
        private final transient java.util.function.Consumer<TickNextTickData1171<T>> schedule;
        private final transient java.util.function.Predicate<TickNextTickData1171<?>> unschedule;

        Scheduled(java.util.function.Consumer<TickNextTickData1171<T>> schedule, java.util.function.Predicate<TickNextTickData1171<?>> unschedule) {
            super(java.util.Comparator.<TickNextTickData1171<T>>comparingLong(d -> d.triggerTick)
                    .thenComparing(d -> d.priority)
                    .thenComparingLong(d -> d.pos.asLong())
                    .thenComparingInt(d -> System.identityHashCode(d.getType())));
            this.schedule = schedule;
            this.unschedule = unschedule;
        }

        void fill(TickNextTickData1171<T> data) {
            super.add(data);
        }

        @Override
        public boolean add(TickNextTickData1171<T> data) {
            if (data == null) throw new NullPointerException();
            schedule.accept(data);
            return super.add(data);
        }

        @Override
        public boolean remove(Object o) {
            boolean here = super.remove(o);
            boolean inLevel = o instanceof TickNextTickData1171<?> d && unschedule.test(d);
            return here || inLevel;
        }

        @Override
        public void clear() {
            for (TickNextTickData1171<T> d : java.util.List.copyOf(this)) unschedule.test(d);
            super.clear();
        }

        @Override
        public java.util.Iterator<TickNextTickData1171<T>> iterator() {
            java.util.Iterator<TickNextTickData1171<T>> it = super.iterator();
            return new java.util.Iterator<>() {
                private TickNextTickData1171<T> last;

                @Override
                public boolean hasNext() {
                    return it.hasNext();
                }

                @Override
                public TickNextTickData1171<T> next() {
                    return last = it.next();
                }

                @Override
                public void remove() {
                    it.remove();
                    unschedule.test(last);
                }
            };
        }
    }
}
