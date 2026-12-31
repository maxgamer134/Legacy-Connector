package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Asked1710;

/** 1.7.10's ChunkProviderServer.unloadQueuedChunks ended with the generator's own, at every tick of the world. */
class UnloadQueued1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static LegacyChunkGenerator of(Object provider) throws Exception {
        var generator = new LegacyChunkGenerator(100, null);
        Allocated.set(generator, LegacyChunkGenerator.class, "legacy", provider);
        return generator;
    }

    @Test
    void aProviderThatDropsThingsIsAsked() throws Exception {
        var forgets = new Asked1710.Forgets();
        var generator = of(forgets);
        generator.unloadQueued(Runnable::run);
        generator.unloadQueued(Runnable::run);
        assertEquals(2, forgets.calls);
        forgets.fails = true;
        generator.unloadQueued(Runnable::run);
        forgets.fails = false;
        generator.unloadQueued(Runnable::run);
        assertEquals(4, forgets.calls, "a failure does not end it");
    }

    @Test
    void oneCallWaitsAtATimeAndAnIdleOneNever() throws Exception {
        List<Runnable> waiting = new ArrayList<>();
        var generator = of(new Asked1710.Forgets());
        generator.unloadQueued(waiting::add);
        generator.unloadQueued(waiting::add);
        assertEquals(1, waiting.size());
        waiting.remove(0).run();
        generator.unloadQueued(waiting::add);
        assertEquals(1, waiting.size());
        waiting.clear();
        of(new Asked1710.Idle()).unloadQueued(waiting::add);
        of(null).unloadQueued(waiting::add);
        assertEquals(0, waiting.size());
    }
}
