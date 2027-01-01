package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.FutureTask;
import java.util.function.LongSupplier;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import testmod1122.Seeded1122;

/** Forge's GameRegistry.generateWorld starts every chunk from World.getSeed(), which asks the dimension's provider: not from the level's seed. */
class DimensionSeed1122Test {
    @TempDir
    static Path saves;
    private static LevelStorageSource.LevelStorageAccess access;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        access = LevelStorageSource.createDefault(saves).createAccess("a");
    }

    @AfterAll
    static void close() throws Exception {
        access.close();
    }

    private List<IWorldGenerator> before;
    private final IWorldGenerator generator = (random, x, z, world, made, provider) -> this.drawn.add(random.nextLong());

    @SuppressWarnings("unchecked")
    private static List<IWorldGenerator> generators() throws ReflectiveOperationException {
        var field = GameRegistry.class.getDeclaredField("WORLD_GENERATORS");
        field.setAccessible(true);
        return (List<IWorldGenerator>) field.get(null);
    }

    @BeforeEach
    void enter() throws Exception {
        before = List.copyOf(generators());
        generators().clear();
        GameRegistry.registerWorldGenerator(generator, 0);
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        Allocated.set(level.getServer(), MinecraftServer.class, "storageSource", access); // the generators get the chunk provider, which has a folder
        region = GenRegionForTests.empty().in(level);
        // the layer tells a mod's class from its own by the package
        World.mcc$set$provider(WorldBridge1122.wrap(region.getLevel()), new Seeded1122(() -> seed.getAsLong()));
    }

    @AfterEach
    void leave() throws Exception {
        generators().clear();
        generators().addAll(before);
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
        WorldGenBridge1122.decorateModDimension(region, x, z);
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

    /** A dimension whose generators run as placed features of their own (a mod's provider on the game's land), and the pass below y 0. */
    @Test
    void theOtherWaysAGeneratorRuns() throws Exception {
        var one = WorldGenBridge1122.class.getDeclaredMethod("generateOne", WorldGenLevel.class, int.class, int.class, IWorldGenerator.class, String.class);
        one.setAccessible(true);
        one.invoke(null, region, 3, -5, generator, "amod");
        var shifted = WorldGenBridge1122.class.getDeclaredMethod("generateShifted", WorldGenLevel.class, int.class, int.class, IWorldGenerator.class, int.class);
        shifted.setAccessible(true);
        shifted.invoke(null, region, 3, -5, generator, -64);
        assertEquals(List.of(first(4711, 3, -5), first(4711, 3, -5)), drawn);
    }
}
