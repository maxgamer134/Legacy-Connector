package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** A worker thread that lives longer than a world must not keep the world's server through the region it generated last. */
class ThreadRegionTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static WorldGenRegion region(MinecraftServer server) throws ReflectiveOperationException {
        var level = Allocated.of(ServerLevel.class);
        Allocated.set(level, ServerLevel.class, "server", server);
        var region = Allocated.of(WorldGenRegion.class);
        Allocated.set(region, WorldGenRegion.class, "level", level);
        return region;
    }

    private static boolean collected(WeakReference<?> ref) throws InterruptedException {
        for (int i = 0; i < 50 && ref.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        return ref.get() == null;
    }

    private static void aWorkerLetsGo(Function<LevelAccessor, Object> wrap) throws Exception {
        var server = Allocated.of(DedicatedServer.class);
        var other = Allocated.of(DedicatedServer.class);
        try (var worker = Executors.newSingleThreadExecutor()) {
            WorldGenRegion region = region(server);
            var ref = new WeakReference<>(region);
            WorldGenRegion in = region;
            Object view = worker.submit(() -> wrap.apply(in)).get();
            assertSame(view, worker.submit(() -> wrap.apply(ref.get())).get(), "one view per region");
            ThreadRegion.release(other);
            assertSame(view, worker.submit(() -> wrap.apply(ref.get())).get(), "another server stopped");
            ThreadRegion.release(server);
            region = null;
            assertNotNull(view);
        }
    }

    /** The worker still runs when the region is looked for. */
    private static void nothingIsKept(Function<LevelAccessor, Object> wrap) throws Exception {
        var server = Allocated.of(DedicatedServer.class);
        try (var worker = Executors.newSingleThreadExecutor()) {
            var ref = generate(worker, wrap, server);
            System.gc();
            assertNotNull(ref.get(), "the generating thread keeps its region");
            ThreadRegion.release(server);
            assertTrue(collected(ref), "the region of a stopped server");
        }
    }

    private static WeakReference<WorldGenRegion> generate(java.util.concurrent.ExecutorService worker, Function<LevelAccessor, Object> wrap, MinecraftServer server) throws Exception {
        WorldGenRegion region = region(server);
        worker.submit(() -> {
            wrap.apply(region);
        }).get();
        return new WeakReference<>(region);
    }

    @Test
    void stopDuringConstructionCannotRepopulateAnIdleWorker() throws Exception {
        var server = Allocated.of(DedicatedServer.class);
        var old = region(server);
        var next = region(Allocated.of(DedicatedServer.class));
        var views = new ThreadRegion<Object>();
        var started = new java.util.concurrent.CountDownLatch(1);
        var resume = new java.util.concurrent.CompletableFuture<Void>();
        try (var worker = Executors.newSingleThreadExecutor()) {
            var work = worker.submit(() -> views.view(old, r -> {
                started.countDown();
                resume.join();
                return r;
            }));
            try {
                assertTrue(started.await(10, java.util.concurrent.TimeUnit.SECONDS));
                ThreadRegion.release(server);
            } finally {
                resume.complete(null);
            }
            assertSame(old, work.get());
            assertSame(null, worker.submit(views::region).get());
            assertSame(next, worker.submit(() -> views.view(next, r -> r)).get());
            assertSame(next, worker.submit(views::region).get());
        }
    }

    @Test
    void of1710() throws Exception {
        aWorkerLetsGo(legacyconnector.v1_7_10.net.minecraft.world.World::mcc$wrap);
        nothingIsKept(legacyconnector.v1_7_10.net.minecraft.world.World::mcc$wrap);
    }

    @Test
    void of1122() throws Exception {
        aWorkerLetsGo(a -> WorldBridge1122.wrap(a));
        nothingIsKept(a -> WorldBridge1122.wrap(a));
    }

    /** The client's thread goes on after the world: the stacks it drew last must not keep it. */
    @Test
    void recentStacksOfTheClientGo() throws Exception {
        var ref = wrapped();
        System.gc();
        assertNotNull(ref.get(), "kept for the next frame");
        org.kylebeep.legacyconnector.core.WorldStateReset.clientLoggedOut();
        assertTrue(collected(ref));
    }

    private static WeakReference<Object> wrapped() {
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        assertNotNull(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack));
        return new WeakReference<>(stack);
    }

    @Test
    void theLevelAskedForGravityLastGoes() throws Exception {
        var physics = org.kylebeep.legacyconnector.v1_12_2.bridge.DimensionPhysics1122.class;
        var last = physics.getDeclaredField("cachedLevel");
        var forget = physics.getDeclaredMethod("forget", LevelAccessor.class);
        last.setAccessible(true);
        forget.setAccessible(true);
        var level = Allocated.of(ServerLevel.class);
        last.set(null, level);
        forget.invoke(null, Allocated.of(ServerLevel.class));
        assertSame(level, last.get(null), "another level unloaded");
        forget.invoke(null, level);
        assertSame(null, last.get(null));
    }
}
