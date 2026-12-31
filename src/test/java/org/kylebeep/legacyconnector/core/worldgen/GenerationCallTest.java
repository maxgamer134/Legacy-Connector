package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.worldgen.GenerationCall.Kind;

class GenerationCallTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        OldLandTest.bootstrap();
    }

    @Test
    void aCallIsMarkedOnTheThreadThatRunsIt() throws Exception {
        assertFalse(GenerationCall.running());
        GenerationCall.run(Kind.DECORATION, () -> {
            assertTrue(GenerationCall.running());
            assertFalse(CompletableFuture.supplyAsync(GenerationCall::running).join(), "another thread is no part of it");
        });
        assertFalse(GenerationCall.running());
        assertThrows(IllegalStateException.class, () -> GenerationCall.run(Kind.DECORATION, () -> {
            throw new IllegalStateException();
        }));
        assertFalse(GenerationCall.running(), "a call that failed is over");
    }

    @Test
    void aCallWithinACallGivesTheOuterOneBack() {
        GenerationCall.run(Kind.DECORATION, () -> {
            GenerationCall.run(Kind.TERRAIN, () -> assertTrue(GenerationCall.running(), "still inside the decoration"));
            GenerationCall.run(Kind.DECORATION, () -> { });
            assertTrue(GenerationCall.running());
        });
        GenerationCall.run(Kind.TERRAIN, () -> assertFalse(GenerationCall.running(), "bare terrain alone is no decoration"));
    }

    /** What the lock said before: a generator that runs without one must get the same answer. */
    @Test
    void aGeneratorWithoutALockReadsTheGamesOwnHeight() {
        var land = new OldLand.Land(new OldLandTest.Cliff());
        assertNotNull(land.column(3, 5), "the old mod's cliff, for everybody else");
        GenerationCall.run(Kind.DECORATION, () -> {
            assertFalse(LegacyModLocks.holdsAny());
            assertNull(land.column(3, 5), "the game's own, for a running generator");
        });
        LegacyModLocks.generation(LegacyModLocks.of(GenerationCallTest.class), () -> assertNull(land.column(3, 5)));
        assertNotNull(land.column(3, 5));
    }

    @Test
    void theMostCallsAtOnceAreCounted() throws Exception {
        var together = new CyclicBarrier(3);
        Runnable body = () -> GenerationCall.run(Kind.TERRAIN, () -> GenerationCall.run(Kind.TERRAIN, () -> {
            try {
                together.await(20, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }));
        Thread[] threads = {new Thread(body), new Thread(body), new Thread(body)};
        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();
        assertEquals(3, GenerationCall.most(Kind.TERRAIN), "a call within a call is no further one");
    }
}
