package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.RunningGame;

class DirtySectionsTest {
    @org.junit.jupiter.api.BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** A renderer as Sodium makes it: the range is marked as it is given, without one block more on every side. */
    private static final class Unwidened extends net.minecraft.client.renderer.LevelRenderer {
        HashSet<List<Integer>> marked;

        private Unwidened() {
            super(null, null, null, null);
        }

        @Override
        public void setBlocksDirty(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            DirtySections.forEach(minX, minY, minZ, maxX, maxY, maxZ, this::setSectionDirty);
        }

        @Override
        public void setSectionDirty(int x, int y, int z) {
            marked.add(List.of(x, y, z));
        }
    }

    private static java.util.Set<List<Integer>> marked(java.util.function.Consumer<Unwidened> mark) throws ReflectiveOperationException {
        try (var game = new RunningGame()) {
            var renderer = Allocated.of(Unwidened.class);
            renderer.marked = new HashSet<>();
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "levelRenderer", renderer);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameThread", Thread.currentThread());
            mark.accept(renderer);
            return renderer.marked;
        }
    }

    @Test
    void theSectionNextDoorIsMarkedWhenTheRendererDoesNot() throws ReflectiveOperationException {
        assertEquals(java.util.Set.of(List.of(0, 6, 0), List.of(1, 6, 0)), marked(r -> DirtySections.mark(r, 15, 100, 6, 15, 100, 6)));
        assertEquals(java.util.Set.of(List.of(0, 6, 0)), marked(r -> DirtySections.mark(r, 14, 100, 6, 14, 100, 6)));
    }

    /** 1.13.2's markBlockRangeForRenderUpdate goes the same way. */
    @Test
    void aRangeOf1132MarksTheSectionNextDoorToo() throws ReflectiveOperationException {
        var level = Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class);
        Allocated.set(level, net.minecraft.world.level.Level.class, "isClientSide", true);
        var at = new net.minecraft.core.BlockPos(15, 100, 6);
        assertEquals(java.util.Set.of(List.of(0, 6, 0), List.of(1, 6, 0)), marked(r -> org.kylebeep.legacyconnector.v1_13_2.migrate.Members1132.renderUpdate(level, at, at)));
    }

    private final Long2LongOpenHashMap waiting = new Long2LongOpenHashMap();

    @Test
    void aFewBlocksGoTheGamesOwnWay() {
        assertFalse(DirtySections.wide(0, 0, 0, 15, 15, 15));
        assertTrue(DirtySections.wide(0, 0, 0, 16, 15, 15));
        assertTrue(DirtySections.wide(-30_000_000, -64, -30_000_000, 30_000_000, 319, 30_000_000));
    }

    @Test
    void aSpanKeepsNegativeSections() {
        long span = DirtySections.span(-4, 19);
        assertEquals(-4, DirtySections.low(span));
        assertEquals(19, DirtySections.high(span));
        span = DirtySections.span(-8, -2);
        assertEquals(-8, DirtySections.low(span));
        assertEquals(-2, DirtySections.high(span));
    }

    @Test
    void aColumnMarkedTwiceWaitsOnceWithTheSectionsOfBoth() {
        DirtySections.add(waiting, -1, -1, 1, 1, 0, 3);
        DirtySections.add(waiting, 1, 1, 2, 2, -4, 1);
        assertEquals(12, waiting.size());
        assertEquals(DirtySections.span(-4, 3), waiting.get(ChunkPos.asLong(1, 1)));
        assertEquals(DirtySections.span(0, 3), waiting.get(ChunkPos.asLong(-1, -1)));
        assertEquals(DirtySections.span(-4, 1), waiting.get(ChunkPos.asLong(2, 2)));
    }

    @Test
    void everyColumnInViewGetsItsTurnNearestFirstAndTheOthersWait() {
        DirtySections.add(waiting, -5, -5, 5, 5, 0, 1);
        long[] next = new long[7];
        double before = 0;
        int marked = 0;
        while (true) {
            int found = DirtySections.nearest(waiting, 0, 0, 5, c -> ChunkPos.getX(c) >= 0, next);
            if (found == 0) break;
            for (int i = 0; i < found; i++) {
                double distance = Math.hypot(ChunkPos.getX(next[i]), ChunkPos.getZ(next[i]));
                assertTrue(distance >= before, Arrays.toString(next));
                before = distance;
                assertTrue(waiting.containsKey(next[i]));
                waiting.remove(next[i]);
                marked++;
            }
        }
        assertEquals(6 * 11, marked);
        assertEquals(5 * 11, waiting.size());
    }

    @Test
    void columnsThePlayerHasLeftBehindAreDropped() {
        DirtySections.add(waiting, 0, 0, 3, 0, 0, 1);
        long[] next = new long[1];
        assertEquals(1, DirtySections.nearest(waiting, 5, 0, 3, c -> true, next));
        assertArrayEquals(new long[] {ChunkPos.asLong(3, 0)}, next);
        assertEquals(2, waiting.size());
    }

    /** What Sodium marks for a range (its own sections) and what is marked beside it are what the game marks, block by block with one more on every side. */
    @Test
    void theSectionsBesideAreTheOnesOneBlockMoreReaches() {
        int[][] ranges = {{15, 100, 6, 15, 104, 10}, {16, 0, 16, 16, 0, 16}, {5, 5, 5, 6, 6, 6}, {-1, -1, -1, -1, -1, -1}, {-16, 15, 31, 0, 16, 32}, {0, 0, 0, 47, 15, 15}};
        for (int[] r : ranges) {
            var game = new HashSet<List<Integer>>();
            for (int x = r[0] - 1; x <= r[3] + 1; x++) for (int y = r[1] - 1; y <= r[4] + 1; y++) for (int z = r[2] - 1; z <= r[5] + 1; z++) game.add(List.of(x >> 4, y >> 4, z >> 4));
            var own = new HashSet<List<Integer>>();
            DirtySections.forEach(r[0], r[1], r[2], r[3], r[4], r[5], (x, y, z) -> own.add(List.of(x, y, z)));
            var marked = new HashSet<>(own);
            DirtySections.beside(r[0], r[1], r[2], r[3], r[4], r[5], (x, y, z) -> {
                assertFalse(own.contains(List.of(x, y, z)), "marked by the renderer already");
                marked.add(List.of(x, y, z));
            });
            assertEquals(game, marked, Arrays.toString(r));
        }
    }
}
