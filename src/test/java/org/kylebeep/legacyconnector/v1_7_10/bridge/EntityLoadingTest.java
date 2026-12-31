package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.util.thread.ProcessorMailbox;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.LevelCallback;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The entities of a chunk are read on another thread and made on the server thread, which waits for them here. */
class EntityLoadingTest {
    private static final ChunkPos CHUNK = new ChunkPos(3, 4);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private record Thing(UUID getUUID, int getId) implements EntityAccess {
        @Override public BlockPos blockPosition() { return new BlockPos(50, 64, 70); }
        @Override public AABB getBoundingBox() { return new AABB(blockPosition()); }
        @Override public void setLevelCallback(EntityInLevelCallback callback) {}
        @Override public Stream<? extends EntityAccess> getSelfAndPassengers() { return Stream.of(this); }
        @Override public Stream<? extends EntityAccess> getPassengersAndSelf() { return Stream.of(this); }
        @Override public void setRemoved(Entity.RemovalReason reason) {}
        @Override public boolean shouldBeSaved() { return true; }
        @Override public boolean isAlwaysTicking() { return false; }
    }

    /** As the game's own: read elsewhere, 30 ms, then handed to a mailbox of the server's queue. */
    private static final class Files implements EntityPersistentStorage<Thing> {
        final ConcurrentLinkedQueue<Runnable> serverQueue = new ConcurrentLinkedQueue<>();
        final ProcessorMailbox<Runnable> deserializer = ProcessorMailbox.create(serverQueue::add, "test");
        volatile Thread madeOn;

        @Override
        public CompletableFuture<ChunkEntities<Thing>> loadEntities(ChunkPos pos) {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    Thread.sleep(30);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return pos;
            }).thenApplyAsync(p -> {
                madeOn = Thread.currentThread();
                return new ChunkEntities<>(p, List.of(new Thing(UUID.randomUUID(), 1)));
            }, deserializer::tell);
        }

        @Override public void storeEntities(ChunkEntities<Thing> entities) {}
        @Override public void flush(boolean synchronize) {}
    }

    private static final class Nothing implements LevelCallback<Thing> {
        @Override public void onCreated(Thing t) {}
        @Override public void onDestroyed(Thing t) {}
        @Override public void onTickingStart(Thing t) {}
        @Override public void onTickingEnd(Thing t) {}
        @Override public void onTrackingStart(Thing t) {}
        @Override public void onTrackingEnd(Thing t) {}
        @Override public void onSectionChange(Thing t) {}
    }

    private static long count(PersistentEntitySectionManager<Thing> manager) {
        long n = 0;
        for (var ignored : manager.getEntityGetter().getAll()) n++;
        return n;
    }

    @Test
    void whatWasReadIsThereAfterTheWait() {
        var files = new Files();
        var manager = new PersistentEntitySectionManager<>(Thing.class, new Nothing(), files);
        manager.updateChunkStatus(CHUNK, FullChunkStatus.ENTITY_TICKING);
        // the wait alone, as it was: the entities are to be made by the thread that waits
        assertTrue(EntityLoading.await(manager, () -> {}, CHUNK.toLong(), System.currentTimeMillis() + 250));
        assertEquals(0, count(manager));

        var second = new PersistentEntitySectionManager<>(Thing.class, new Nothing(), files);
        second.updateChunkStatus(CHUNK, FullChunkStatus.ENTITY_TICKING);
        long start = System.nanoTime();
        assertTrue(EntityLoading.await(second, files.deserializer::runAll, CHUNK.toLong(), System.currentTimeMillis() + 10_000));
        assertEquals(1, count(second));
        assertTrue(System.nanoTime() - start < 5_000_000_000L);
        assertEquals(Thread.currentThread(), files.madeOn);
    }
}
