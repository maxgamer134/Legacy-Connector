package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Several threads lay the surface of 1.16 biomes with one builder object. */
class ParallelSurface1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A mod's builder that makes its noise in two parts, as they do. */
    private static final class Slow extends SurfaceBuilder1165 {
        final AtomicInteger made = new AtomicInteger();
        volatile int first;
        volatile int second;

        Slow() {
            super((Object) "slow");
        }

        @Override
        public void initNoise(long seed) {
            made.incrementAndGet();
            first = 0;
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            first = second = (int) seed;
        }
    }

    private static <T> List<T> together(int threads, java.util.concurrent.Callable<T> work) throws Exception {
        var pool = Executors.newFixedThreadPool(threads);
        try {
            var barrier = new CyclicBarrier(threads);
            List<Future<T>> asked = new ArrayList<>();
            for (int i = 0; i < threads; i++) asked.add(pool.submit(() -> {
                barrier.await(20, TimeUnit.SECONDS);
                return work.call();
            }));
            List<T> out = new ArrayList<>();
            for (Future<T> f : asked) out.add(f.get(60, TimeUnit.SECONDS));
            return out;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aBuildersNoiseIsMadeOnceForASeedAndNobodyReadsHalfOfIt() throws Exception {
        var builder = new Slow();
        var configured = new ConfiguredSurfaceBuilder1165(builder, SurfaceBuilder1165.CONFIG_GRASS);
        for (String seen : together(8, () -> {
            configured.initNoise(7);
            return builder.first + " " + builder.second;
        })) assertEquals("7 7", seen);
        assertEquals(1, builder.made.get());
        configured.initNoise(8);
        assertEquals("8 8", builder.first + " " + builder.second);
    }

    private static BlockState[] bands(BadlandsSurfaceBuilder1165 builder) {
        BlockState[] out = new BlockState[256];
        for (int i = 0; i < out.length; i++) out[i] = builder.getBand(i * 37, i & 127, i * 91);
        return out;
    }

    /** A mod's own builder asks the game's for its bands itself. */
    @Test
    void theBadlandsBandsAreWholeForEveryThread() throws Exception {
        var alone = new BadlandsSurfaceBuilder1165("alone");
        alone.initNoise(42);
        BlockState[] expected = bands(alone);
        for (int round = 0; round < 200; round++) {
            var shared = new BadlandsSurfaceBuilder1165("shared");
            for (BlockState[] seen : together(4, () -> {
                shared.initNoise(42);
                return bands(shared);
            })) assertArrayEquals(expected, seen);
        }
    }
}
