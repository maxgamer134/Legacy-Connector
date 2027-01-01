package org.kylebeep.legacyconnector.core.worldgen;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongPredicate;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tells the walls of a structure from a vein, for one run of a legacy generator on one thread. The ore partition ({@link OreSpread}) takes every solid
 * block set into natural stone for an ore, because old mods do not tag all of theirs; a generator that places ores and builds dungeons in one callback
 * lost its walls that way. An untagged block is a wall when the same run opened air (over something solid) or set a block with a tile entity within two
 * steps of it, through blocks of the run. A dungeon may place its walls before its air, so the answer is asked when the run is over.
 *
 * <p>Tagged ores are never handed in. Belongs to one run: not shared between threads, dropped when the run ends.
 */
public final class StructureWalls {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    /** Writes remembered per run and kind. Past it nothing more is remembered: those blocks stay with the pass the partition gave them to. */
    static final int LIMIT = 1 << 18;
    private static final AtomicBoolean TOLD = new AtomicBoolean();
    private static final Object NOTHING = new Object();

    /** Per generator and block: walls the split layer kept above or took back from the deep layer, with the lowest and highest one. */
    private static final java.util.Map<String, int[]> SPLIT_WALLS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Notes a block the split layer treats as a wall and not as an ore: placed after all by the normal pass, or taken back by the deep pass. Said at the
     * first one of a generator and block and each time their number doubles, so a log tells which generators' output differs, by how much and where.
     */
    public static void splitWall(String owner, Object block, int y) {
        int[] seen = SPLIT_WALLS.merge(owner + " " + block, new int[] {1, y, y},
                (a, b) -> new int[] {a[0] + 1, Math.min(a[1], b[1]), Math.max(a[2], b[2])});
        if (Integer.bitCount(seen[0]) == 1) {
            LOG.info("Split ore layer: {} of legacy world generator {} are walls of a building, not ores: {} so far, y {} to {}", block, owner,
                    seen[0], seen[1], seen[2]);
        }
    }

    private final String owner;
    private final int limit;
    // Plain lists, looked up in only when the run is over and opened something: hardly any run builds, and one may write thousands of vein blocks.
    /** Untagged blocks of the run, whichever pass keeps them: a wall may touch the room through another one. */
    private final LongArrayList own = new LongArrayList();
    /** Where the run opened air over something solid or set a tile entity. */
    private final LongArrayList opened = new LongArrayList();
    /** Air written where the block before it has to be predicted (past the generation region): asked only beside an own block. */
    private final LongArrayList unsure = new LongArrayList();
    /** The blocks to decide on, in the order they were written, each with what its owner needs to place, keep or undo it. */
    private final LongArrayList askedAt = new LongArrayList();
    private final ArrayList<Object> asked = new ArrayList<>();
    private boolean forgot;
    /** Veins of untagged blocks a deep pass left to another pass without looking at their places; {@code written}: how much of {@link #writtenAt} came before. */
    private record Unseen(int written, Vein vein) {}
    private final ArrayList<Unseen> unseen = new ArrayList<>();
    /** What the run wrote since the first of them, and what stood there. */
    private final LongArrayList writtenAt = new LongArrayList();
    private final ArrayList<BlockState> stood = new ArrayList<>();

    /** Called for each place of a vein. */
    @FunctionalInterface
    public interface Cells {
        void at(int x, int y, int z);
    }

    /** A vein nobody looked at yet. */
    @FunctionalInterface
    public interface Vein {
        /** Tells which places the vein would have been written to. {@code stood}: what stood where the run wrote after the vein was drawn. */
        void look(it.unimi.dsi.fastutil.longs.Long2ObjectMap<BlockState> stood, java.util.function.Consumer<BlockPos> written);
    }

    public StructureWalls(String owner) {
        this(owner, LIMIT);
    }

    StructureWalls(String owner, int limit) {
        this.owner = owner;
        this.limit = limit;
    }

    private boolean full(int size) {
        if (size < limit) return false;
        if (TOLD.compareAndSet(false, true)) {
            LOG.info("Legacy world generator {} made more than {} writes in one run: walls past that number are left to the ore partition, as veins are (logged once)", owner, limit);
        }
        return true;
    }

    /** Whether {@code state}, written over {@code before}, may be a vein or a wall: the partition's ore without the ore tag. A tagged ore is always a vein. */
    public static boolean veinOrWall(BlockState state, BlockState before) {
        return !state.isAir() && !InPlaceStructureGuard.holdsBlockEntity(state) && !state.is(Tags.Blocks.ORES) && before.is(BlockTags.BASE_STONE_OVERWORLD) && !state.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    /** The run writes air over {@code before}: it makes room only where something solid was. A cave that was there already says nothing about a block beside it. */
    public void air(BlockPos p, BlockState before) {
        if (before.blocksMotion()) opened(p);
    }

    /** An untagged block of the run (not air). */
    public void block(BlockPos p) {
        if (!full(own.size())) own.add(p.asLong());
    }

    /** The run opened air over something solid here, or set a block with a tile entity. */
    public void opened(BlockPos p) {
        if (!full(opened.size())) opened.add(p.asLong());
    }

    /** The run wrote air here; whether it opened anything is asked at the end ({@link #decide}). */
    public void maybeOpened(BlockPos p) {
        if (!full(unsure.size())) unsure.add(p.asLong());
    }

    /** Whether one more vein can be left for later. */
    public boolean canLeave() {
        return unseen.size() < limit;
    }

    /**
     * A vein of untagged blocks that belongs to another pass. Its blocks count as the run's own ({@link #block}), but only a run that opens a room asks for
     * them: they are looked up then, against what stood there when the vein was drawn.
     */
    public void leave(Vein vein) {
        unseen.add(new Unseen(writtenAt.size(), vein));
    }

    /** The run placed a block over {@code before}. */
    public void wrote(BlockPos p, BlockState before) {
        if (unseen.isEmpty()) return;
        writtenAt.add(p.asLong());
        stood.add(before);
    }

    private void lookAtUnseen() {
        var then = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<BlockState>();
        int from = writtenAt.size();
        for (int i = unseen.size() - 1; i >= 0; i--) {
            Unseen u = unseen.get(i);
            while (from > u.written()) {
                from--;
                then.put(writtenAt.getLong(from), stood.get(from)); // the earliest write after the vein tells what the vein would have found
            }
            u.vein().look(then, this::block);
        }
        unseen.clear();
    }

    /** An untagged block to decide on at the end of the run. False when it is not remembered (the bound is reached). */
    public boolean ask(BlockPos p, Object what) {
        if (full(asked.size())) return false;
        askedAt.add(p.asLong());
        asked.add(what);
        return true;
    }

    /** The run wrote something else here since: what was asked for the place before is not decided on. */
    public void forget(BlockPos p) {
        if (!asked.isEmpty() && ask(p, NOTHING)) forgot = true;
    }

    /** The run changed what it wrote here (the metadata): applies to a block asked about before. */
    public void change(BlockPos p, UnaryOperator<Object> change) {
        if (!asked.isEmpty()) ask(p, new Change(change));
    }

    private record Change(UnaryOperator<Object> change) {}

    public interface Decision {
        void on(BlockPos p, Object what, boolean wall);
    }

    /**
     * Decides on every asked block, in the order of the writes; of several writes to one place the last counts
     * (in a run without walls each is answered, the last one last, and without its {@link #change}). {@code solid}: whether something solid was
     * where {@link #maybeOpened} air was written. {@code veins} false: only the walls are wanted.
     */
    public void decide(LongPredicate solid, boolean veins, Decision decision) {
        if (asked.isEmpty()) return;
        if (!unseen.isEmpty() && !(opened.isEmpty() && unsure.isEmpty())) lookAtUnseen();
        LongOpenHashSet walls = opened.isEmpty() && unsure.isEmpty() ? new LongOpenHashSet() : walls(solid);
        if (walls.isEmpty() && !veins) return;
        if (walls.isEmpty() && !forgot) { // hardly any run builds: every block is a vein's, as it was written
            for (int i = 0, n = asked.size(); i < n; i++) {
                if (!(asked.get(i) instanceof Change)) decision.on(BlockPos.of(askedAt.getLong(i)), asked.get(i), false);
            }
            return;
        }
        Long2ObjectLinkedOpenHashMap<Object> last = new Long2ObjectLinkedOpenHashMap<>(asked.size());
        for (int i = 0, n = asked.size(); i < n; i++) {
            long k = askedAt.getLong(i);
            Object what = asked.get(i);
            if (what instanceof Change c) last.computeIfPresent(k, (at, before) -> c.change().apply(before));
            else if (what == NOTHING) last.remove(k);
            else last.putAndMoveToLast(k, what);
        }
        for (var e : last.long2ObjectEntrySet()) {
            boolean wall = walls.contains(e.getLongKey());
            if (wall || veins) decision.on(BlockPos.of(e.getLongKey()), e.getValue(), wall);
        }
    }

    private LongOpenHashSet walls(LongPredicate solid) {
        LongOpenHashSet blocks = new LongOpenHashSet(own);
        LongOpenHashSet near = new LongOpenHashSet();
        LongArrayList first = new LongArrayList();
        LongOpenHashSet rooms = new LongOpenHashSet(opened);
        for (var it = rooms.iterator(); it.hasNext();) beside(it.nextLong(), blocks, near, first);
        for (var it = new LongOpenHashSet(unsure).iterator(); it.hasNext();) {
            long k = it.nextLong();
            if (!rooms.contains(k) && touches(k, blocks) && solid.test(k)) beside(k, blocks, near, first);
        }
        for (int i = 0, n = first.size(); i < n; i++) beside(first.getLong(i), blocks, near, null);
        return near;
    }

    private static void beside(long at, LongOpenHashSet blocks, LongOpenHashSet near, LongArrayList added) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long k = BlockPos.offset(at, dx, dy, dz);
                    if (blocks.contains(k) && near.add(k) && added != null) added.add(k);
                }
            }
        }
    }

    private static boolean touches(long at, LongOpenHashSet blocks) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) if (blocks.contains(BlockPos.offset(at, dx, dy, dz))) return true;
            }
        }
        return false;
    }
}
