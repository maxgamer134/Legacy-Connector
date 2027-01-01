package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.neoforged.neoforge.attachment.AttachmentType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A chunk populated with a neighbour still gets blocks at its own step: in the generator's turn, since the population of a chunk close by may write into it. */
class LateWritesTurnTest {
    private static MappedRegistry<Biome> biomes;

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements()
                .forEach(h -> biomes.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        biomes.freeze();
    }

    /** A chunk that was populated ahead of its own step. */
    private static final class Populated extends ProtoChunk implements ChunkMarks {
        Populated(int x) {
            super(new ChunkPos(x, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 16), biomes, null);
        }

        @Override public boolean legacyconnector$decorated() { return false; }
        @Override public void legacyconnector$setDecorated() {}
        @Override public boolean legacyconnector$populated() { return true; }
        @Override public void legacyconnector$setPopulated() {}
        @Override public boolean legacyconnector$populating() { return false; }
        @Override public void legacyconnector$setPopulating(boolean now) {}
        @Override public <T> boolean hasData(Supplier<AttachmentType<T>> type) { return false; }
    }

    @Test
    void lateWritesTakeTurns() throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        var region = (WorldGenRegion) ((sun.misc.Unsafe) f.get(null)).allocateInstance(WorldGenRegion.class);
        Object generator = new Object();
        AtomicInteger inside = new AtomicInteger(), most = new AtomicInteger(), ran = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        Thread[] workers = new Thread[4];
        for (int i = 0; i < workers.length; i++) {
            var chunk = new Populated(i);
            workers[i] = new Thread(() -> {
                try {
                    start.await();
                    PopulationOrder.populate(generator, PopulationOrder.Game.V1_7_10, region, chunk, (own, c) -> { throw new AssertionError("populated twice"); }, () -> {
                        most.accumulateAndGet(inside.incrementAndGet(), Math::max);
                        try {
                            Thread.sleep(50);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        inside.decrementAndGet();
                        ran.incrementAndGet();
                    });
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            workers[i].start();
        }
        start.countDown();
        for (Thread w : workers) w.join(20_000);
        assertEquals(4, ran.get(), "every chunk gets its late blocks");
        assertEquals(1, most.get(), "workers writing at the same time");
    }
}
