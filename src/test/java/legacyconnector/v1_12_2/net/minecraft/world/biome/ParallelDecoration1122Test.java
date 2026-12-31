package legacyconnector.v1_12_2.net.minecraft.world.biome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDoublePlant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Two chunks decorated at once with what 1.12.2 kept in one place for all of them. */
class ParallelDecoration1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @AfterEach
    void patience() {
        BiomeDecorator.mcc$patience = 5000;
    }

    /** Notes which chunk it decorates when it starts and when it ends. */
    private static final class Noting extends BiomeDecorator {
        final Map<Thread, List<Integer>> seen = new ConcurrentHashMap<>();
        final CountDownLatch inside = new CountDownLatch(1);
        final CountDownLatch goOn = new CountDownLatch(1);

        @Override
        public void genDecorations(Biome biome, World world, Random random) {
            int first = chunkPos.getX();
            decorate(world, random, biome, new BlockPos(-1, 0, 0)); // a decoration that asks for itself again changes nothing
            inside.countDown();
            if (first == 16) await(goOn);
            seen.put(Thread.currentThread(), List.of(first, chunkPos.getX()));
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(20, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Thread decorating(BiomeDecorator decorator, int x) {
        Thread t = new Thread(() -> decorator.decorate(null, new Random(1), null, new BlockPos(x, 0, 0)));
        t.setDaemon(true);
        t.start();
        return t;
    }

    @Test
    void theSecondChunkWaitsAndIsDecoratedToo() throws Exception {
        var decorator = new Noting();
        Thread a = decorating(decorator, 16);
        await(decorator.inside);
        Thread b = decorating(decorator, 32);
        b.join(200);
        decorator.goOn.countDown();
        a.join(20_000);
        b.join(20_000);
        assertEquals(Map.of(a, List.of(16, 16), b, List.of(32, 32)), decorator.seen);
    }

    @Test
    void aFirstOneThatDoesNotMoveOnHoldsNobodyUp() throws Exception {
        BiomeDecorator.mcc$patience = 50;
        var decorator = new Noting();
        Thread a = decorating(decorator, 16);
        await(decorator.inside);
        Thread b = decorating(decorator, 32);
        b.join(20_000);
        assertEquals(List.of(32, 32), decorator.seen.get(b));
        decorator.goOn.countDown();
        a.join(20_000);
        assertEquals(List.of(16, 16), decorator.seen.get(a));
    }

    @Test
    void theSharedPlantGeneratorPlacesWhatItsThreadChose() throws Exception {
        var chosen = WorldGenDoublePlant.class.getDeclaredMethod("mcc$chosen");
        chosen.setAccessible(true);
        var barrier = new CyclicBarrier(2);
        Map<String, Object> placed = new ConcurrentHashMap<>();
        Thread[] threads = new Thread[2];
        for (int i = 0; i < 2; i++) {
            String type = i == 0 ? "ROSE" : "FERN";
            threads[i] = new Thread(() -> {
                try {
                    Biome.DOUBLE_PLANT_GENERATOR.mcc$setPlantType(type);
                    barrier.await(20, TimeUnit.SECONDS);
                    placed.put(type, chosen.invoke(Biome.DOUBLE_PLANT_GENERATOR));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            threads[i].start();
        }
        for (Thread t : threads) t.join(20_000);
        assertEquals(Map.of("ROSE", net.minecraft.world.level.block.Blocks.ROSE_BUSH, "FERN", net.minecraft.world.level.block.Blocks.LARGE_FERN), placed);
    }
}
