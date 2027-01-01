package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.FutureTask;
import java.util.function.LongSupplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.level.WorldGenLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import testmod1710.Seeded1710;

/** Forge's GameRegistry.generateWorld starts every chunk from World.getSeed(), which asks the dimension's provider: not from the level's seed. */
class DimensionSeed1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private List<Object> normal, deep;

    @SuppressWarnings("unchecked")
    private static List<Object> list(Class<?> owner) throws ReflectiveOperationException {
        var field = owner.getDeclaredField("GENERATORS");
        field.setAccessible(true);
        return (List<Object>) field.get(null);
    }

    @BeforeEach
    void enter() throws Exception {
        normal = List.copyOf(list(WorldGenBridge.class));
        deep = List.copyOf(list(DeepLayer1710.class));
        list(WorldGenBridge.class).clear();
        list(DeepLayer1710.class).clear();
        WorldGenBridge.register((IWorldGenerator) (random, x, z, world, made, provider) -> drawn.add(random.nextLong()), 0);
        region = GenRegionForTests.empty();
    }

    @AfterEach
    void leave() throws Exception {
        list(WorldGenBridge.class).clear();
        list(WorldGenBridge.class).addAll(normal);
        list(DeepLayer1710.class).clear();
        list(DeepLayer1710.class).addAll(deep);
    }

    /** This thread's view of the region with the mod's provider. */
    private void provider() {
        try {
            Allocated.set(World.mcc$wrap(region), World.class, "mcc$provider", new Seeded1710(() -> seed.getAsLong()));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static long first(long seed, int x, int z) {
        Random random = new Random(seed);
        long a = random.nextLong() >> 2 + 1L, b = random.nextLong() >> 2 + 1L;
        return new Random((a * x + b * z) ^ seed).nextLong();
    }

    private final List<Long> drawn = new ArrayList<>();
    private LongSupplier seed = () -> 4711L;
    private GenRegionForTests region;

    private long decorated(int x, int z) {
        drawn.clear();
        provider();
        WorldGenBridge.decorateModDimension(region, x, z, null);
        return drawn.get(0);
    }

    @Test
    void aModsDimensionStartsFromItsOwnSeed() throws Exception {
        assertEquals(first(4711, 3, -5), decorated(3, -5));
        assertNotEquals(first(region.getSeed(), 3, -5), drawn.get(0));
        var worker = new FutureTask<>(() -> decorated(3, -5));
        new Thread(worker, "a worker").start();
        assertEquals(first(4711, 3, -5), worker.get());
    }

    @Test
    void itIsAskedForEveryChunk() {
        decorated(1, 2);
        seed = () -> 4712L; // a provider that counts something
        assertEquals(first(4712, 1, 2), decorated(1, 2));
    }

    @Test
    void theLevelsSeedWhenTheProviderFails() {
        seed = () -> {
            throw new IllegalStateException("not ready");
        };
        assertEquals(first(region.getSeed(), 3, -5), decorated(3, -5));
        seed = () -> 4711L;
        assertEquals(first(4711, 3, -5), decorated(3, -5));
    }

    /** A generator that runs as a placed feature of its own. */
    @Test
    void theOtherWayAGeneratorRuns() throws Exception {
        provider();
        var entry = list(WorldGenBridge.class).get(0);
        var one = WorldGenBridge.class.getDeclaredMethod("generateOne", WorldGenLevel.class, int.class, int.class, entry.getClass());
        one.setAccessible(true);
        one.invoke(null, region, 3, -5, entry);
        assertEquals(List.of(first(4711, 3, -5)), drawn);
    }
}
