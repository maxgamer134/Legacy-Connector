package org.kylebeep.legacyconnector.core.worldgen;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.apache.commons.lang3.mutable.MutableObject;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.slf4j.LoggerFactory;

/**
 * The land old mods shape themselves, known before its chunk exists. Up to 1.12 a mod could rewrite the bare land of a chunk in an event; the game's
 * generator answers {@code getBaseHeight} and {@code getBaseColumn} from its noise alone, so structures, maps and distant terrain were told of a plain where a
 * cliff stands. Here the same old code shapes the same bare land when such a question comes, and the answer is read from that. The chunk itself is made as
 * before: this changes no block of it.
 */
public final class OldLand {
    /** Old land code of one version. */
    public interface Shaper {
        /** Whether a mod listens at all: a level without one asks nothing and keeps nothing. */
        boolean wanted(ServerLevel level);

        /** Shapes a chunk of bare land that belongs to no level. */
        void shape(ServerLevel level, ChunkAccess chunk);
    }

    /** Makes a chunk's bare land, and shapes it. */
    public interface Maker {
        ChunkAccess bare(int chunkX, int chunkZ);

        void shape(ChunkAccess chunk);
    }

    /** What a level's random state carries, which the generator is handed with every question. */
    public interface Keeper {
        Land legacyconnector$oldLand();

        void legacyconnector$oldLand(Land land);
    }

    private static final List<Shaper> SHAPERS = List.of(org.kylebeep.legacyconnector.v1_7_10.bridge.TerrainEvents1710.LAND,
            org.kylebeep.legacyconnector.v1_12_2.bridge.TerrainEvents1122.LAND);
    /** The thread is at the old code: what that asks is answered as the game does. */
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<>();

    private OldLand() {}

    /** The old code that shapes land in a level, in the order it runs over a chunk. */
    public static List<Shaper> of(ServerLevel level) {
        return SHAPERS.stream().filter(s -> s.wanted(level)).toList();
    }

    /** One column as runs of equal blocks from the bottom up; {@code ends} are the heights the runs stop below. */
    record Column(BlockState[] blocks, short[] ends) {
        static Column of(BlockState[] all) {
            var blocks = new ArrayList<BlockState>();
            var ends = new ArrayList<Short>();
            for (int i = 0; i < all.length; i++) {
                if (i + 1 < all.length && all[i + 1] == all[i]) continue;
                blocks.add(all[i]);
                ends.add((short) (i + 1));
            }
            var e = new short[ends.size()];
            for (int i = 0; i < e.length; i++) e[i] = ends.get(i);
            return new Column(blocks.toArray(BlockState[]::new), e);
        }

        /** The height above the topmost block that matches, counted from the bottom. */
        OptionalInt top(Predicate<BlockState> which) {
            for (int i = blocks.length - 1; i >= 0; i--) if (which.test(blocks[i])) return OptionalInt.of(ends[i]);
            return OptionalInt.empty();
        }

        BlockState[] all() {
            var out = new BlockState[ends[ends.length - 1]];
            for (int i = 0, y = 0; i < blocks.length; i++) while (y < ends[i]) out[y++] = blocks[i];
            return out;
        }
    }

    /** The shaped columns of a chunk, x + z * 16; null where the old code left the land alone. */
    private static final Column[] UNTOUCHED = new Column[0];

    /** The old land of one level. */
    public static final class Land {
        private static final int KEPT = 512;
        private final Maker maker;
        private final Long2ObjectLinkedOpenHashMap<Column[]> chunks = new Long2ObjectLinkedOpenHashMap<>();

        public Land(Maker maker) {
            this.maker = maker;
        }

        /**
         * The column at a place, null for the game's own. A thread that holds a mod's lock gets the game's answer, as before: the old code may wait for
         * that lock, and what such a generator reads must not depend on which chunks were asked for earlier.
         */
        public Column column(int x, int z) {
            if (BUSY.get() != null || LegacyModLocks.holdsAny()) return null;
            long key = ChunkPos.pack(x >> 4, z >> 4);
            Column[] found;
            synchronized (chunks) {
                found = chunks.getAndMoveToLast(key);
            }
            if (found == null) {
                found = make(x >> 4, z >> 4); // two threads may both make it: they get the same land, and neither waits for the other
                synchronized (chunks) {
                    chunks.putAndMoveToLast(key, found);
                    if (chunks.size() > KEPT) chunks.removeFirst();
                }
            }
            return found == UNTOUCHED ? null : found[(z & 15) << 4 | x & 15];
        }

        /** The generator's {@code iterateNoiseColumn} for shaped land; null where the game's own answer holds. */
        public OptionalInt answer(LevelHeightAccessor level, int x, int z, MutableObject<NoiseColumn> column, Predicate<BlockState> stop) {
            var shaped = column(x, z);
            if (shaped == null) return null;
            if (column != null) column.setValue(new NoiseColumn(level.getMinY(), shaped.all()));
            if (stop == null) return OptionalInt.empty();
            var top = shaped.top(stop);
            return top.isPresent() ? OptionalInt.of(level.getMinY() + top.getAsInt()) : top;
        }

        private Column[] make(int cx, int cz) {
            BUSY.set(Boolean.TRUE);
            try {
                var chunk = maker.bare(cx, cz);
                var before = read(chunk);
                maker.shape(chunk);
                return changed(before, read(chunk));
            } catch (RuntimeException | LinkageError e) {
                GenerationFailures.report(LoggerFactory.getLogger("LegacyConnector/WorldGen"), "old land ahead of its chunk", null, "chunk " + cx + "," + cz, e);
                return UNTOUCHED;
            } finally {
                BUSY.remove();
            }
        }
    }

    private static BlockState[][] read(ChunkAccess chunk) {
        int height = chunk.getHeight(), bottom = chunk.getMinY(), bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
        var out = new BlockState[256][height];
        var pos = new BlockPos.MutableBlockPos();
        for (int c = 0; c < 256; c++) for (int y = 0; y < height; y++) out[c][y] = chunk.getBlockState(pos.set(bx + (c & 15), bottom + y, bz + (c >> 4)));
        return out;
    }

    static Column[] changed(BlockState[][] before, BlockState[][] after) {
        Column[] out = UNTOUCHED;
        for (int c = 0; c < 256; c++) {
            if (java.util.Arrays.equals(before[c], after[c])) continue;
            if (out == UNTOUCHED) out = new Column[256];
            out[c] = Column.of(after[c]);
        }
        return out;
    }
}
