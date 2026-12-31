package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.ServerWork;
import org.kylebeep.legacyconnector.mixin.ChunkStructuresAccess;

/** What the layer does while another mod runs the steps of chunk generation on several threads. */
class ParallelStepsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void nobodyListens() {
        GenerationHolds.listen(null);
    }

    /** The two maps of a chunk, as the game makes them. */
    private static final class Maps implements ChunkStructuresAccess {
        private Map<Structure, StructureStart> starts = new HashMap<>();
        private Map<Structure, LongSet> references = new HashMap<>();

        @Override
        public Map<Structure, StructureStart> legacyconnector$starts() {
            return starts;
        }

        @Override
        public void legacyconnector$setStarts(Map<Structure, StructureStart> starts) {
            this.starts = starts;
        }

        @Override
        public Map<Structure, LongSet> legacyconnector$references() {
            return references;
        }

        @Override
        public void legacyconnector$setReferences(Map<Structure, LongSet> references) {
            this.references = references;
        }
    }

    private static Structure structure() throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (Structure) ((sun.misc.Unsafe) f.get(null)).allocateInstance(net.minecraft.world.level.levelgen.structure.structures.IglooStructure.class);
    }

    /** The map somebody walks through when an old structure is noted does not change under them. */
    @Test
    void whoReadsTheStartsOfAChunkKeepsTheMapTheyHave() throws Exception {
        var chunk = new Maps();
        for (int i = 0; i < 3; i++) StructureMarks.putStart(chunk, structure(), StructureStart.INVALID_START);
        var reader = chunk.legacyconnector$starts().entrySet().iterator();
        reader.next();
        Structure late = structure();
        StructureMarks.putStart(chunk, late, StructureStart.INVALID_START);
        reader.next();
        reader.next();
        assertFalse(reader.hasNext());
        assertEquals(4, chunk.legacyconnector$starts().size());
        assertTrue(chunk.legacyconnector$starts().containsKey(late));

        StructureMarks.putReference(chunk, late, 1);
        LongSet before = chunk.legacyconnector$references().get(late);
        StructureMarks.putReference(chunk, late, 2);
        assertEquals(LongSet.of(1), before);
        assertEquals(new LongOpenHashSet(new long[] {1, 2}), chunk.legacyconnector$references().get(late));
    }

    @Test
    void noStartIsLostBetweenThreads() throws Exception {
        var chunk = new Maps();
        Structure[] structures = new Structure[2000];
        for (int i = 0; i < structures.length; i++) structures[i] = structure();
        AtomicBoolean done = new AtomicBoolean();
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread reader = new Thread(() -> {
            try {
                while (!done.get()) for (var start : chunk.legacyconnector$starts().values()) assertNotNull(start);
            } catch (Throwable t) {
                failed.set(t);
            }
        });
        Thread[] writers = new Thread[2];
        for (int w = 0; w < 2; w++) {
            int from = w;
            writers[w] = new Thread(() -> {
                for (int i = from; i < structures.length; i += 2) StructureMarks.putStart(chunk, structures[i], StructureStart.INVALID_START);
            });
        }
        reader.start();
        for (Thread t : writers) t.start();
        for (Thread t : writers) t.join(60_000);
        done.set(true);
        reader.join(20_000);
        assertEquals(null, failed.get());
        assertEquals(structures.length, chunk.legacyconnector$starts().size());
    }

    /** The fields the accessor names, in the game's class. */
    @Test
    void theChunkKeepsItsStructuresInTheTwoMaps() throws Exception {
        assertEquals(Map.class, ChunkAccess.class.getDeclaredField("structureStarts").getType());
        assertEquals(Map.class, ChunkAccess.class.getDeclaredField("structuresRefences").getType());
    }

    /** Nothing another mod wraps around the game's method stands around the features that take their own mods' turns. */
    @Test
    void theLayersFeaturesArePlacedByTheirOwnMethod() throws Exception {
        for (Class<?> type : new Class<?>[] {LegacyGeneratorFeature.class, LegacyWorldGenFeature.class, LegacyBiomeFeature.class, LegacyFlowerFeature.class,
                LegacyGeneratorDeepFeature.class, org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyDeepWorldGenFeature.class}) {
            var place = type.getMethod("place", net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration.class,
                    net.minecraft.world.level.WorldGenLevel.class, net.minecraft.world.level.chunk.ChunkGenerator.class, net.minecraft.util.RandomSource.class,
                    net.minecraft.core.BlockPos.class);
            assertEquals(OwnTurnFeature.class, place.getDeclaringClass(), type.getName());
            assertTrue(Feature.class.isAssignableFrom(type));
        }
    }

    @Test
    void aTurnIsToldWhenItStartsAndWhenItEnds() {
        int[] held = {0};
        GenerationHolds.listen(change -> held[0] += change);
        ReentrantLock lock = LegacyModLocks.of(ParallelStepsTest.class);
        LegacyModLocks.generation(lock, () -> assertTrue(held[0] > 0));
        assertEquals(0, held[0]);
        assertThrows(IllegalStateException.class, () -> LegacyModLocks.generation(lock, () -> {
            throw new IllegalStateException("an old generator");
        }));
        assertEquals(0, held[0]);
    }

    /** The step's mark goes with the generator's call, which may run on another thread than the step began on. */
    @Test
    void theGeneratorsCallIsTheServersWorkOnAnyThread() throws Exception {
        boolean[] server = new boolean[2];
        Thread worker = new Thread(() -> {
            LegacyGeneratorSteps.run(null, "buildSurface", () -> server[0] = ServerWork.serverSide());
            LegacyGeneratorSteps.future(null, "createBiomes", "chunk", () -> {
                server[1] = ServerWork.serverSide();
                return java.util.concurrent.CompletableFuture.completedFuture("chunk");
            });
        });
        worker.start();
        worker.join(20_000);
        assertTrue(server[0]);
        assertTrue(server[1]);
        assertFalse(ServerWork.serverSide());
    }

    @Test
    void oneLayoutAtATime() throws Exception {
        int[] inside = {0, 0};
        Thread[] threads = new Thread[8];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                for (int n = 0; n < 1000; n++) PieceLayouts.alone(() -> {
                    inside[0]++;
                    if (inside[0] != 1) inside[1]++;
                    inside[0]--;
                });
            });
        }
        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join(20_000);
        assertEquals(0, inside[1]);
    }
}
