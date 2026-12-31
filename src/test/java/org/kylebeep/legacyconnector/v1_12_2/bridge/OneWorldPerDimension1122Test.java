package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.village.VillageCollection;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** 1.12.2 handed old generators the one World of their dimension for every chunk; mods keep it and empty what they worked out when they get another one. */
@Timeout(120)
class OneWorldPerDimension1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        access = LevelStorageSource.createDefault(saves).createAccess("one-world");
    }

    @AfterAll
    static void close() throws Exception {
        access.close();
    }

    @TempDir
    static Path saves;
    private static LevelStorageSource.LevelStorageAccess access;

    /** A region of a level that has a seed and a server with a save folder; the test's thread is one that generates, not the server's. */
    private static GenRegionForTests region() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty();
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END);
        Allocated.set(level.getServer(), MinecraftServer.class, "serverThread", null);
        Allocated.set(level.getServer(), MinecraftServer.class, "storageSource", access);
        Allocated.set(region, GenRegionForTests.class, "level", level);
        return region;
    }

    /** What CustomOreGen does: another world than last time means a new game, and everything worked out so far goes. */
    private static final class Keeps implements IWorldGenerator {
        final List<World> given = new ArrayList<>();
        int emptied;
        World last;

        @Override
        public void generate(java.util.Random random, int chunkX, int chunkZ, World world, legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator generator,
                legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider provider) {
            if (world != last) emptied++;
            last = world;
            given.add(world);
            world.setBlockState(new BlockPos(3, 60, 3), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2);
        }
    }

    private static void run(WorldGenLevel level, IWorldGenerator generator) throws ReflectiveOperationException {
        var one = WorldGenBridge1122.class.getDeclaredMethod("generateOne", WorldGenLevel.class, int.class, int.class, IWorldGenerator.class, String.class);
        one.setAccessible(true);
        one.invoke(null, level, 0, 0, generator, "test");
    }

    private static final net.minecraft.core.BlockPos PLACE = new net.minecraft.core.BlockPos(3, 60, 3);

    @Test
    void aGeneratorSeesOneWorldInAllRegions() throws Exception {
        var first = region();
        var second = region().beside(first);
        var other = region();
        var generator = new Keeps();
        run(first, generator);
        run(second, generator);
        assertEquals(2, generator.given.size(), "both chunks were generated");
        assertEquals(1, generator.emptied, "one world, so what the mod worked out stays");
        assertSame(WorldBridge1122.wrap(first.getLevel()), generator.last, "it is the dimension's own");
        assertTrue(first.getBlockState(PLACE).is(Blocks.STONE), "written into the first region");
        assertTrue(second.getBlockState(PLACE).is(Blocks.STONE), "written into the second region");
        run(other, generator);
        assertEquals(2, generator.emptied, "another dimension has another world");
    }

    @Test
    void whatIsReadAndWrittenGoesToTheRegionOnlyDuringTheStep() throws Exception {
        var region = region();
        World world;
        try (var step = WorldBridge1122.generation(region)) {
            world = step.world();
            assertSame(region, world.mcc$access());
            assertSame(world, WorldBridge1122.wrap(region), "whoever wraps the region in the step gets the same world");
            assertEquals(null, world.mcc$liveLevel(), "nothing reaches the level");
        }
        assertSame(region.getLevel(), world.mcc$access(), "after the step it is the level's world again");
        assertNotSame(world, WorldBridge1122.wrap(region), "outside a step a region has a view of its own: its writes must not reach the level");
        assertSame(region, WorldBridge1122.wrap(region).mcc$access());
        WorldBridge1122.mcc$releaseRegion();
    }

    @Test
    void aStepInsideAStepGivesTheOuterOneBack() throws Exception {
        var outer = region();
        var inner = region().beside(outer);
        try (var step = WorldBridge1122.generation(outer)) {
            try (var nested = WorldBridge1122.generation(inner)) {
                assertSame(step.world(), nested.world());
                assertSame(inner, nested.world().mcc$access());
            }
            assertSame(outer, step.world().mcc$access());
        }
        assertFalse(World.mcc$inRegion(outer));
        assertTrue(World.mcc$notGenerating());
    }

    /** A chunk past the region is a stand-in; what a generator writes into it is gone with its step, as with a world of its own. */
    @Test
    void aChunkPastTheRegionIsTheStepsOwn() throws Exception {
        var first = region();
        var second = region().beside(first);
        Object before;
        try (var step = WorldBridge1122.generation(first)) {
            before = step.world().getChunk(40, 40);
            assertSame(before, step.world().getChunk(40, 40), "in one step it is one chunk");
        }
        try (var step = WorldBridge1122.generation(second)) {
            assertNotSame(before, step.world().getChunk(40, 40));
        }
        try (var step = WorldBridge1122.generation(first)) {
            assertNotSame(before, step.world().getChunk(40, 40));
        }
    }

    @Test
    void aFailingGeneratorLeavesTheRegion() throws Exception {
        var region = region();
        run(region, (random, x, z, world, generator, provider) -> { throw new IllegalStateException("a mod's fault"); });
        assertTrue(World.mcc$notGenerating());
        assertSame(region.getLevel(), WorldBridge1122.wrap(region.getLevel()).mcc$access());
    }

    @Test
    void twoThreadsWriteEachIntoItsOwnRegion() throws Exception {
        var first = region();
        var second = region().beside(first);
        var both = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> fill(first, Blocks.STONE.defaultBlockState(), both));
            var b = pool.submit(() -> fill(second, Blocks.DIRT.defaultBlockState(), both));
            assertSame(a.get(60, TimeUnit.SECONDS), b.get(60, TimeUnit.SECONDS), "both threads have the same world");
        }
        for (int y = 40; y < 80; y++) {
            var p = new net.minecraft.core.BlockPos(5, y, 5);
            assertTrue(first.getBlockState(p).is(Blocks.STONE), "first region at " + y);
            assertTrue(second.getBlockState(p).is(Blocks.DIRT), "second region at " + y);
        }
    }

    private static World fill(GenRegionForTests region, net.minecraft.world.level.block.state.BlockState state, CyclicBarrier both) throws Exception {
        try (var step = WorldBridge1122.generation(region)) {
            var legacy = StatesBridge1122.toLegacy(state);
            for (int y = 40; y < 80; y++) {
                both.await(30, TimeUnit.SECONDS);
                step.world().setBlockState(new BlockPos(5, y, 5), legacy, 2);
                assertSame(legacy, step.world().getBlockState(new BlockPos(5, y, 5)));
            }
            return step.world();
        }
    }

    /** A generator that seeds the world's random and draws from the field, as the one thread of the old game let it, whatever the other threads draw. */
    @Test
    void eachThreadHasTheNumbersItSeeded() throws Exception {
        var first = region();
        var second = region().beside(first);
        var both = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> draws(first, 5, both));
            var b = pool.submit(() -> draws(second, 9, both));
            assertEquals(expected(5), a.get(60, TimeUnit.SECONDS));
            assertEquals(expected(9), b.get(60, TimeUnit.SECONDS));
        }
    }

    private static List<Object> draws(GenRegionForTests region, long seed, CyclicBarrier both) throws Exception {
        try (var step = WorldBridge1122.generation(region)) {
            List<Object> out = new ArrayList<>();
            step.world().rand.setSeed(seed);
            for (int i = 0; i < 20; i++) {
                both.await(30, TimeUnit.SECONDS);
                draw(step.world().rand, out);
            }
            return out;
        }
    }

    private static List<Object> expected(long seed) {
        List<Object> out = new ArrayList<>();
        var random = new java.util.Random(seed);
        for (int i = 0; i < 20; i++) draw(random, out);
        return out;
    }

    private static void draw(java.util.Random random, List<Object> out) {
        out.add(random.nextInt());
        out.add(random.nextInt(16));
        out.add(random.nextInt(100));
        out.add(random.nextLong());
        out.add(random.nextBoolean());
        out.add(random.nextFloat());
        out.add(random.nextDouble());
        out.add(random.nextGaussian());
        out.add(random.ints(2, 0, 50).sum());
        byte[] bytes = new byte[5];
        random.nextBytes(bytes);
        out.add(java.util.Arrays.toString(bytes));
    }

    @Test
    void aStepLeavesTheNumbersOutsideItAlone() throws Exception {
        var outer = region();
        var inner = region().beside(outer);
        World world = WorldBridge1122.wrap(outer.getLevel());
        world.rand.setSeed(7);
        var outside = new java.util.Random(7);
        try (var step = WorldBridge1122.generation(outer)) {
            assertSame(world.rand, step.world().rand, "a mod may keep it");
            step.world().rand.setSeed(5);
            var own = new java.util.Random(5);
            assertEquals(own.nextInt(100), step.world().rand.nextInt(100));
            try (var nested = WorldBridge1122.generation(inner)) {
                nested.world().rand.setSeed(1);
                assertEquals(new java.util.Random(1).nextInt(100), nested.world().rand.nextInt(100));
            }
            assertEquals(own.nextInt(100), step.world().rand.nextInt(100), "a step inside it has its own numbers");
            try (var again = WorldBridge1122.generation(outer)) {
                assertEquals(own.nextInt(100), again.world().rand.nextInt(100), "the same region goes on with the same");
            }
            assertEquals(own.nextInt(100), step.world().rand.nextInt(100));
            var previous = World.mcc$enterRegion(null); // terrain made in the middle of the step
            assertEquals(outside.nextInt(100), world.rand.nextInt(100));
            World.mcc$leaveRegion(previous);
            assertEquals(own.nextInt(100), step.world().rand.nextInt(100));
            assertSame(world.rand, step.world().setRandomSeed(1, 2, 3), "1.12.2 gave the world's random back");
        }
        assertEquals(outside.nextInt(100), world.rand.nextInt(100), "the world's own random goes on");
        assertFalse(org.kylebeep.legacyconnector.core.worldgen.StepRandom.inStep());
    }

    /** The delay of the one tick waiting at {@link #PLACE} in the level, or -1. */
    private static long delay(net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block> ticks) {
        var all = ticks.getAll().toList();
        return all.size() == 1 && all.getFirst().pos().equals(PLACE) ? all.getFirst().triggerTick() : -1;
    }

    /** The level's own list of waiting block ticks, with stone at {@link #PLACE}. */
    private static net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block> ticks(GenRegionForTests region) throws ReflectiveOperationException {
        var level = (BlocksLevel) region.getLevel();
        level.put(PLACE, Blocks.STONE.defaultBlockState());
        var all = new net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.block.Block>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        var here = new net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block>();
        all.addContainer(new net.minecraft.world.level.ChunkPos(PLACE), here);
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "blockTicks", all);
        return here;
    }

    private static void schedule(World world) {
        world.scheduleUpdate(new BlockPos(3, 60, 3), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, 5);
    }

    /** Generators turn immediate updates on while a liquid flows. One that fails there must not leave the dimension without delays. */
    @Test
    void aFailingGeneratorLeavesNoImmediateUpdatesBehind() throws Exception {
        var region = region();
        var ticks = ticks(region);
        World world = WorldBridge1122.wrap(region.getLevel());
        run(region, (random, x, z, w, generator, provider) -> {
            assertSame(world, w);
            World.mcc$set$scheduledUpdatesAreImmediate(w, true);
            throw new IllegalStateException("a mod's fault");
        });
        schedule(world);
        assertEquals(5, delay(ticks), "the update waits for its delay");
        try (var step = WorldBridge1122.generation(region)) {
            assertThrows(IllegalStateException.class, () -> step.world().mcc$building("a generator", () -> {
                World.mcc$set$scheduledUpdatesAreImmediate(step.world(), true);
                throw new IllegalStateException("a mod's fault");
            }));
            assertFalse(World.mcc$get$scheduledUpdatesAreImmediate(step.world()), "nor the next generator of the chunk");
        }
    }

    /** While a thread generates with immediate updates, the updates of the running world keep their delay. */
    @Test
    void anotherThreadsGeneratorDoesNotTakeTheDelayAway() throws Exception {
        var region = region();
        var ticks = ticks(region);
        World world = WorldBridge1122.wrap(region.getLevel());
        var on = new java.util.concurrent.CountDownLatch(1);
        var goOn = new java.util.concurrent.CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(1)) {
            var generating = pool.submit(() -> {
                try (var step = WorldBridge1122.generation(region)) {
                    World.mcc$set$scheduledUpdatesAreImmediate(step.world(), true);
                    World.mcc$set$captureBlockSnapshots(step.world(), true);
                    World.mcc$set$restoringBlockSnapshots(step.world(), true);
                    on.countDown();
                    assertTrue(goOn.await(30, TimeUnit.SECONDS));
                    return World.mcc$get$scheduledUpdatesAreImmediate(step.world()) && World.mcc$get$captureBlockSnapshots(step.world())
                            && World.mcc$get$restoringBlockSnapshots(step.world());
                }
            });
            try {
                assertTrue(on.await(30, TimeUnit.SECONDS));
                schedule(world);
                assertEquals(5, delay(ticks), "the update waits for its delay");
            } finally {
                goOn.countDown();
            }
            assertTrue(generating.get(60, TimeUnit.SECONDS), "the generator keeps what it set");
        }
    }

    /** Forge's snapshot switches too: a generator's stay with its step. */
    @Test
    void snapshotSwitchesStayWithTheStep() throws Exception {
        var first = region();
        var second = region().beside(first);
        try (var step = WorldBridge1122.generation(first)) {
            World world = step.world();
            World.mcc$set$captureBlockSnapshots(world, true);
            World.mcc$set$restoringBlockSnapshots(world, true);
            try (var again = WorldBridge1122.generation(first)) {
                assertTrue(World.mcc$get$captureBlockSnapshots(again.world()), "the same region goes on as it was");
                World.mcc$set$captureBlockSnapshots(world, false);
            }
            assertTrue(World.mcc$get$captureBlockSnapshots(world), "the outer step's own is back");
        }
        try (var step = WorldBridge1122.generation(second)) {
            assertFalse(World.mcc$get$captureBlockSnapshots(step.world()));
            assertFalse(World.mcc$get$restoringBlockSnapshots(step.world()));
        }
    }

    @Test
    void aThreadAskingForTheSpawnPointHidesItFromNoOther() throws Exception {
        World world = WorldBridge1122.wrap(region().getLevel());
        var provider = new oldmod.OwnSpawnProvider(world);
        World.mcc$set$provider(world, provider);
        try (var pool = Executors.newFixedThreadPool(1)) {
            var other = pool.submit(world::getSpawnPoint);
            try {
                assertTrue(provider.inside.await(30, TimeUnit.SECONDS));
                assertEquals(new BlockPos(9, 90, 9), world.getSpawnPoint(), "while the other thread is still in the provider");
            } finally {
                provider.goOn.countDown();
            }
            assertEquals(new BlockPos(9, 90, 9), other.get(60, TimeUnit.SECONDS));
        }
    }

    /** The villages saved with a dimension are read on the server thread only; a generator that asks first must not leave the world with empty ones. */
    @Test
    void aGeneratorAskingForTheVillagesFirstDoesNotHideTheSavedOnes() throws Exception {
        var level = region().getLevel();
        World world = WorldBridge1122.wrap(level);
        var storage = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage((legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveHandler) null);
        var saved = new VillageCollection(world);
        storage.setData(VillageCollection.fileNameForProvider(World.mcc$get$provider(world)), saved);
        World.mcc$set$perWorldStorage(world, storage);
        assertNotSame(saved, world.getVillageCollection(), "this thread is not the server's");
        try (var pool = Executors.newFixedThreadPool(1)) {
            var server = pool.submit(() -> {
                Allocated.set(level.getServer(), MinecraftServer.class, "serverThread", Thread.currentThread());
                return world.getVillageCollection();
            });
            assertSame(saved, server.get(60, TimeUnit.SECONDS));
        }
        assertSame(saved, world.getVillageCollection(), "from then on every thread has them");
    }

    /** The mobs generators spawn stand in the lists of the dimension's world until their chunk joins the level; those of a chunk that never does go in the end. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aMobWhoseChunkNeverComesIsForgottenByTheWorldToo() throws Exception {
        World world = WorldBridge1122.wrap(region().getLevel());
        var more = World.class.getDeclaredMethod("mcc$spawnedForMore");
        more.setAccessible(true);
        Object spawned = more.invoke(world);
        var modern = Allocated.of(net.minecraft.world.entity.animal.Pig.class);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "chunkPosition", new net.minecraft.world.level.ChunkPos(2, 3));
        var legacy = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig.class);
        var all = (java.util.Collection) field(spawned, "all");
        var byChunk = (java.util.Map) field(spawned, "byChunk");
        var at = (java.util.Map) field(spawned, "at");
        all.add(legacy);
        byChunk.put(net.minecraft.world.level.ChunkPos.asLong(2, 3), new java.util.concurrent.CopyOnWriteArrayList<>(List.of(modern)));
        long now = System.currentTimeMillis();
        var pending = Class.forName(World.class.getName() + "$Pending").getDeclaredConstructors()[0];
        pending.setAccessible(true);
        var table = World.class.getDeclaredField("PENDING");
        table.setAccessible(true);
        var id = UUID.randomUUID();
        ((java.util.Map) table.get(null)).put(id, pending.newInstance(world, spawned, legacy, modern, now));
        var expire = World.class.getDeclaredMethod("mcc$expirePending", long.class);
        expire.setAccessible(true);
        expire.invoke(null, now + 300_000L);
        assertEquals(1, all.size(), "its chunk may still come");
        expire.invoke(null, now + 700_000L);
        assertFalse(((java.util.Map) table.get(null)).containsKey(id));
        assertTrue(all.isEmpty(), "the list of the world");
        assertTrue(((List) byChunk.get(net.minecraft.world.level.ChunkPos.asLong(2, 3))).isEmpty(), "the list by chunk");
        assertTrue(at.isEmpty());
    }

    private static Object field(Object of, String name) throws ReflectiveOperationException {
        var f = of.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }
}
