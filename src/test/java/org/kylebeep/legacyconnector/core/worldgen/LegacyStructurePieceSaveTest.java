package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModLocks;

/** The server thread saves a mod's structure piece while a worker may be building it: the old game did both on one thread, one after the other. */
@Timeout(30)
class LegacyStructurePieceSaveTest {
    private static final String KEY = "structure-piece-save-test";
    private static final BoundingBox BOX = new BoundingBox(0, 60, 0, 15, 70, 15);

    /** A component that marks two chests as made, one after the other, and stops in between. */
    private static final class Component {
        volatile int left, right;
    }

    private static final class Source implements LegacyStructureSource {
        final CountDownLatch between = new CountDownLatch(1);
        final CountDownLatch goOn = new CountDownLatch(1);
        final CountDownLatch reading = new CountDownLatch(1);
        volatile boolean stops;
        volatile boolean givesUp;
        volatile boolean saveFailsWhileBuilding;
        volatile boolean building;

        @Override
        public String key() {
            return KEY;
        }

        @Override
        public ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath("test", KEY);
        }

        @Override
        public List<ResourceLocation> biomes() {
            return List.of();
        }

        @Override
        public ReentrantLock lock() {
            return LegacyModLocks.of(Source.class);
        }

        @Override
        public List<Part> start(ServerLevel level, long seed, int chunkX, int chunkZ) {
            return List.of(new Part(new Component(), BOX, 0));
        }

        @Override
        public boolean place(Object handle, WorldGenLevel level, BoundingBox box, long seed) {
            Component c = (Component) handle;
            building = true;
            c.left++;
            between.countDown();
            if (stops) {
                try {
                    goOn.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
            c.right++;
            building = false;
            return !givesUp;
        }

        @Override
        public CompoundTag save(Object handle, int startX, int startZ) {
            if (building && saveFailsWhileBuilding) throw new java.util.ConcurrentModificationException();
            CompoundTag tag = new CompoundTag();
            tag.putInt("left", ((Component) handle).left);
            tag.putInt("right", ((Component) handle).right);
            return tag;
        }

        @Override
        public Object load(WorldGenLevel level, CompoundTag legacy) {
            reading.countDown();
            LegacyModLocks.generation(lock(), () -> { }); // as laying out a start does
            Component c = new Component();
            c.left = legacy.getInt("left");
            c.right = legacy.getInt("right");
            return c;
        }
    }

    private final Source source = new Source();
    /** A level without chunks: the source below writes no blocks. */
    private final WorldGenLevel level = (WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class},
            (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        sources().put(KEY, source);
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        sources().remove(KEY);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, LegacyStructureSource> sources() throws ReflectiveOperationException {
        var field = LegacyStructureRegistry.class.getDeclaredField("SOURCES");
        field.setAccessible(true);
        return (Map<String, LegacyStructureSource>) field.get(null);
    }

    private static LegacyStructurePiece piece() {
        return new LegacyStructurePiece(KEY, 0, 0, 0, new Component(), BOX, 0);
    }

    private static CompoundTag save(LegacyStructurePiece piece) {
        CompoundTag tag = new CompoundTag();
        piece.addAdditionalSaveData(null, tag);
        return tag.getCompound("L");
    }

    private static CompoundTag marks(int left, int right) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("left", left);
        tag.putInt("right", right);
        return tag;
    }

    /** What the server thread saves while a worker is in the middle of the piece's second chunk. */
    private CompoundTag savedWhileBuilding(LegacyStructurePiece piece) throws InterruptedException {
        source.stops = true;
        Thread worker = new Thread(() -> piece.placeNow(level, BOX, 1));
        worker.start();
        assertTrue(source.between.await(10, TimeUnit.SECONDS));
        try {
            return save(piece);
        } finally {
            source.goOn.countDown();
            worker.join(10_000);
            assertFalse(worker.isAlive());
        }
    }

    @Test
    void aPieceBeingBuiltIsSavedAsItWasBefore() throws InterruptedException {
        var piece = piece();
        assertEquals(marks(0, 0), savedWhileBuilding(piece));
        assertEquals(marks(1, 1), save(piece), "after the chunk its marks are saved");
    }

    @Test
    void aSaveThatFailsMeanwhileLosesNothing() throws InterruptedException {
        source.saveFailsWhileBuilding = true;
        assertEquals(marks(0, 0), savedWhileBuilding(piece()));
    }

    @Test
    void aPieceReadBackGoesOnFromItsMarks() throws InterruptedException {
        CompoundTag tag = new CompoundTag();
        tag.putString("Src", KEY);
        tag.put("L", marks(3, 3));
        tag.putIntArray("BB", new int[] {0, 60, 0, 15, 70, 15});
        var piece = new LegacyStructurePiece(tag);
        assertEquals(marks(3, 3), save(piece));
        source.saveFailsWhileBuilding = true;
        assertEquals(marks(3, 3), savedWhileBuilding(piece));
        assertEquals(marks(4, 4), save(piece));
    }

    /** Two workers have neighbouring chunks of one piece. The mod's own lock may be passed by when the server thread keeps it, the piece's is not. */
    @Test
    void aChunkIsBuiltAfterTheOtherIsDone() throws InterruptedException {
        assertEquals(marks(2, 2), twoChunksAtOnce(700));
    }

    /** How long the first chunk takes does not let the second into the middle of it. */
    @Test
    void aSlowChunkIsWaitedForAsWell() throws InterruptedException {
        assertEquals(marks(2, 2), twoChunksAtOnce(6_000));
    }

    /** {@code addComponentParts} answered false: the old game took the component out of its start. */
    @Test
    void aChunkThatWaitedBuildsNothingWhenTheComponentGaveUp() throws InterruptedException {
        source.givesUp = true;
        assertEquals(marks(1, 1), twoChunksAtOnce(700));
    }

    private CompoundTag twoChunksAtOnce(int millis) throws InterruptedException {
        var piece = piece();
        ReentrantLock kept = source.lock();
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch holds = new CountDownLatch(1);
        Thread server = new Thread(() -> {
            kept.lock();
            holds.countDown();
            try {
                release.await(15, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                kept.unlock();
            }
        });
        server.start();
        assertTrue(holds.await(10, TimeUnit.SECONDS));
        LegacyModLocksForTests.server(server);
        try {
            source.stops = true;
            Thread first = new Thread(() -> piece.placeNow(level, BOX, 1)), second = new Thread(() -> piece.placeNow(level, BOX, 2));
            first.start();
            assertTrue(source.between.await(10, TimeUnit.SECONDS));
            second.start();
            second.join(millis); // long enough to find the mod's lock kept and go on without it
            assertEquals(1, ((Component) handle(piece)).left, "the second chunk has begun in the middle of the first");
            source.goOn.countDown();
            first.join(10_000);
            second.join(10_000);
            return save(piece);
        } finally {
            LegacyModLocksForTests.server(null);
            source.goOn.countDown();
            release.countDown();
            server.join(10_000);
        }
    }

    /** The mod's generator asks for its structures while the game places the same piece, which was read from a save: both need the mod's lock and the piece. */
    @Test
    void aPieceReachedFromInsideTheModsLockIsReadBackOnce() throws InterruptedException {
        CompoundTag tag = new CompoundTag();
        tag.putString("Src", KEY);
        tag.put("L", marks(3, 3));
        tag.putIntArray("BB", new int[] {0, 60, 0, 15, 70, 15});
        var piece = new LegacyStructurePiece(tag);
        CountDownLatch holds = new CountDownLatch(1);
        Thread generator = new Thread(() -> LegacyModLocks.generation(source.lock(), () -> {
            holds.countDown();
            try {
                source.reading.await(700, TimeUnit.MILLISECONDS); // the other thread is in the piece by then, or waits for the mod's lock
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            piece.placeNow(level, BOX, 1);
        }));
        generator.setDaemon(true);
        generator.start();
        assertTrue(holds.await(10, TimeUnit.SECONDS));
        Thread game = new Thread(() -> piece.placeNow(level, BOX, 2));
        game.setDaemon(true);
        game.start();
        generator.join(4000);
        game.join(4000);
        assertFalse(generator.isAlive() || game.isAlive(), "the two wait for each other");
        assertEquals(marks(5, 5), save(piece));
    }

    private static Object handle(LegacyStructurePiece piece) {
        try {
            var field = LegacyStructurePiece.class.getDeclaredField("handle");
            field.setAccessible(true);
            return field.get(piece);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static final class LegacyModLocksForTests {
        static void server(Thread thread) {
            try {
                var field = LegacyModLocks.class.getDeclaredField("serverForTests");
                field.setAccessible(true);
                field.set(null, thread);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }
}
