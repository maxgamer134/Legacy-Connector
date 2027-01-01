package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.AnchoredChunks;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** One legacy chunk per chunk, from its generator to its unload ({@link ChunkViewAnchor}): mods keep maps by it. */
class OneChunkObjectTest {
    /** The two shims with a chunk of their own. */
    enum Shim {
        V1_7_10(ChunkViewAnchor.V1_7_10) {
            @Override
            Object world(LevelAccessor level) {
                return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            }

            @Override
            Object of(Object world, ChunkAccess chunk) {
                return legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$of((legacyconnector.v1_7_10.net.minecraft.world.World) world, chunk);
            }

            @Override
            Object worldOf(Object chunk) {
                return legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$get$worldObj((legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk) chunk);
            }

            @Override
            Object homeOf(Object chunk) {
                return ((legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk) chunk).mcc$home();
            }

            @Override
            ChunkAccess modern(Object chunk) {
                return ((legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk) chunk).mcc$modern();
            }
        },
        V1_12_2(ChunkViewAnchor.V1_12_2) {
            @Override
            Object world(LevelAccessor level) {
                return WorldBridge1122.wrap(level);
            }

            @Override
            Object of(Object world, ChunkAccess chunk) {
                return legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of((legacyconnector.v1_12_2.net.minecraft.world.World) world, chunk);
            }

            @Override
            Object worldOf(Object chunk) {
                return ((legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk) chunk).getWorld();
            }

            @Override
            Object homeOf(Object chunk) {
                return ((legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk) chunk).mcc$home();
            }

            @Override
            ChunkAccess modern(Object chunk) {
                return ((legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk) chunk).mcc$access();
            }
        };

        final int version;

        Shim(int version) {
            this.version = version;
        }

        abstract Object world(LevelAccessor level);

        abstract Object of(Object world, ChunkAccess chunk);

        /** What a mod reads: inside a generation step the world of its region. */
        abstract Object worldOf(Object chunk);

        abstract Object homeOf(Object chunk);

        abstract ChunkAccess modern(Object chunk);
    }

    private static BlocksLevel level;
    private static WorldGenRegion region;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer(); // its server's thread is this one
        region = Allocated.of(WorldGenRegion.class);
        Allocated.set(region, WorldGenRegion.class, "level", level);
    }

    private static AnchoredChunks.Generated generated() throws ReflectiveOperationException {
        return AnchoredChunks.generated(level, ChunkStatus.FEATURES);
    }

    private static AnchoredChunks.Loaded loaded() throws ReflectiveOperationException {
        return AnchoredChunks.loaded(level);
    }

    /** What a generator's thread does, on a thread that is not the server's. */
    private static void onAWorker(Executable work) throws Exception {
        var failed = new Throwable[1];
        var worker = new Thread(() -> {
            ServerWork.enter();
            try {
                work.execute();
            } catch (Throwable t) {
                failed[0] = t;
            } finally {
                ServerWork.exit();
            }
        });
        worker.setDaemon(true);
        worker.start();
        worker.join(30_000);
        assertFalse(worker.isAlive(), "the worker does not come to an end");
        if (failed[0] != null) throw new AssertionError(failed[0]);
    }

    @ParameterizedTest
    @EnumSource
    void theGeneratorsChunkIsTheLoadedOne(Shim shim) throws Exception {
        var home = shim.world(level);
        var proto = generated();
        var seen = new Object[1];
        onAWorker(() -> {
            var view = shim.world(region);
            seen[0] = shim.of(view, proto);
            assertSame(view, shim.worldOf(seen[0]), "a generator reaches the chunk's world through its region");
            assertSame(home, shim.homeOf(seen[0]));
        });
        assertSame(home, shim.worldOf(seen[0]), "the region is not kept");
        assertSame(seen[0], shim.of(home, proto));
        var full = loaded();
        ChunkViewAnchor.promoted(proto, full);
        assertSame(seen[0], shim.of(home, full), "unload and save name the generator's chunk");
        assertSame(full, shim.modern(seen[0]), "the half made chunk is let go");
    }

    /** As in the original, which compared the objects: an entry of a mod's map is the old chunk's. */
    @ParameterizedTest
    @EnumSource
    void aChunkLoadedAgainIsNotTheOldOne(Shim shim) throws Exception {
        var home = shim.world(level);
        var first = shim.of(home, loaded());
        var kept = new HashMap<Object, String>();
        kept.put(first, "first");
        var second = shim.of(home, loaded());
        assertNotEquals(first, second);
        assertNull(kept.get(second));
        assertEquals("first", kept.get(first));
    }

    /** The map's entry made by a generator is found with the loaded chunk: the promotion changes neither the comparison nor the number it is filed under. */
    @ParameterizedTest
    @EnumSource
    void aMapFindsItAfterThePromotion(Shim shim) throws Exception {
        var home = shim.world(level);
        var proto = generated();
        var kept = new HashMap<Object, String>();
        kept.put(shim.of(home, proto), "ore");
        var full = loaded();
        ChunkViewAnchor.promoted(proto, full);
        assertEquals("ore", kept.remove(shim.of(home, full)));
    }

    /** A neighbour's generator still holds the generated chunk when it has become a loaded one, and is the first to ask for its object. */
    @ParameterizedTest
    @EnumSource
    void whoAsksTheGeneratedChunkLateGetsTheLoadedOnes(Shim shim) throws Exception {
        var home = shim.world(level);
        var proto = generated();
        var full = loaded();
        ChunkViewAnchor.promoted(proto, full);
        var late = shim.of(home, proto);
        assertSame(late, shim.of(home, full));
        assertSame(late, ChunkViewAnchor.view(proto, shim.version, of -> fail("made a second one")), "also when the caller had looked before it was loaded");
        assertNull(proto.mcc$anchoredView(shim.version), "nothing is kept on the generated chunk");
    }

    /** The game hands a loaded chunk to the generators of its neighbours in a wrapping. */
    @ParameterizedTest
    @EnumSource
    void theWrappingOfALoadedChunkHasTheSame(Shim shim) throws Exception {
        var home = shim.world(level);
        var full = loaded();
        var wrapping = Allocated.of(ImposterProtoChunk.class);
        Allocated.set(wrapping, ImposterProtoChunk.class, "wrapped", full);
        assertSame(full, ChunkViewAnchor.chunkOf(wrapping));
        assertSame(shim.of(home, full), shim.of(home, wrapping));
    }

    /** Land made for a picture is a copy: what a mod keeps for its chunk is not the real chunk's, before and after that one is loaded. */
    @ParameterizedTest
    @EnumSource
    void aPreviewsCopyStaysApart(Shim shim) throws Exception {
        var home = shim.world(level);
        var proto = generated();
        var copy = generated();
        var real = shim.of(home, proto);
        var picture = shim.of(home, copy);
        assertNotSame(real, picture);
        assertNotEquals(real, picture);
        var full = loaded();
        ChunkViewAnchor.promoted(proto, full);
        assertSame(real, shim.of(home, full));
        assertSame(picture, shim.of(home, copy));
        assertSame(copy, shim.modern(picture));
        assertNotEquals(real, picture);
    }

    /** Generators of several neighbours ask for the chunk while the server thread makes the loaded one out of it. */
    @ParameterizedTest
    @EnumSource
    void askedDuringThePromotionItIsOneObject(Shim shim) throws Exception {
        var home = shim.world(level);
        int askers = 3;
        for (int round = 0; round < 300; round++) {
            var proto = generated();
            var full = loaded();
            var got = new Object[askers];
            var failed = new Throwable[1];
            var start = new CyclicBarrier(askers + 1);
            var threads = new Thread[askers];
            for (int i = 0; i < askers; i++) {
                int at = i;
                threads[i] = new Thread(() -> {
                    try {
                        start.await(30, TimeUnit.SECONDS);
                        got[at] = shim.of(home, proto);
                    } catch (Throwable t) {
                        failed[0] = t;
                    }
                });
                threads[i].setDaemon(true);
                threads[i].start();
            }
            start.await(30, TimeUnit.SECONDS);
            ChunkViewAnchor.promoted(proto, full);
            for (var thread : threads) {
                thread.join(30_000);
                assertFalse(thread.isAlive(), "stands still");
            }
            if (failed[0] != null) throw new AssertionError(failed[0]);
            var one = shim.of(home, full);
            for (var asked : got) assertSame(one, asked, "round " + round);
            assertSame(full, shim.modern(one));
        }
    }

    private static boolean collected(WeakReference<?> ref) throws InterruptedException {
        for (int i = 0; i < 100 && ref.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        return ref.get() == null;
    }

    /** In a method of its own: no variable of the test holds the generated chunk. */
    private static WeakReference<?> promoted(Shim shim, Object[] kept) throws Exception {
        var proto = generated();
        kept[0] = shim.of(shim.world(level), proto);
        kept[1] = loaded();
        ChunkViewAnchor.promoted(proto, (ChunkAccess) kept[1]);
        return new WeakReference<>(proto);
    }

    /** A mod that keeps the chunk for as long as it is loaded does not keep the generated one with it. */
    @ParameterizedTest
    @EnumSource
    void theGeneratedChunkIsLetGo(Shim shim) throws Exception {
        var kept = new Object[2];
        var proto = promoted(shim, kept);
        assertSame(kept[1], shim.modern(kept[0]));
        assertTrue(collected(proto), "something still holds the generated chunk");
        Reference.reachabilityFence(kept);
    }

    private static WeakReference<?> unloaded(Shim shim) throws Exception {
        var proto = generated();
        var full = loaded();
        shim.of(shim.world(level), proto);
        ChunkViewAnchor.promoted(proto, full);
        return new WeakReference<>(shim.of(shim.world(level), full));
    }

    /** The chunk and its legacy object hold each other and nobody else of the layer holds them: when the game and the mods let go, both go. */
    @ParameterizedTest
    @EnumSource
    void anUnloadedChunkIsLetGo(Shim shim) throws Exception {
        var chunk = unloaded(shim);
        assertTrue(collected(chunk), "something still holds the unloaded chunk");
    }

    /** The mark that the chunk has to be saved is the loaded chunk's own, and what was said of its land while that was made is over. */
    @Test
    void theFlagsAreTheLoadedChunks1710() throws Exception {
        var home = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var proto = generated();
        var chunk = legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$of(home, proto);
        legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$set$isTerrainPopulated(chunk, false);
        var full = loaded();
        ChunkViewAnchor.promoted(proto, full);
        assertTrue(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$get$isTerrainPopulated(chunk));
        full.setUnsaved(true);
        assertTrue(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$get$isModified(chunk));
        full.setUnsaved(false);
        assertFalse(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$get$isModified(chunk), "saved");
    }
}
