package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.SavedLand;

/** A mod asks the world that was open before for a block: its server has ended, and the question must not wait for it. */
class StoppedWorldLandTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void onlyAnEndedServerDoesNotAnswer() throws InterruptedException {
        assertFalse(StoppedWorldLand.nobodyAnswers(Thread.currentThread()), "the server that runs");
        assertFalse(StoppedWorldLand.nobodyAnswers(null), "a level made without a server");
        var server = new Thread(() -> {}, "Server thread");
        assertFalse(StoppedWorldLand.nobodyAnswers(server), "a server that has not begun yet takes the question and answers later");
        server.start();
        server.join();
        assertTrue(StoppedWorldLand.nobodyAnswers(server));
    }

    @Test
    void itsLandIsEmpty() throws ReflectiveOperationException {
        var chunk = StoppedWorldLand.at(SavedLand.level(), 250, -3, true);
        assertEquals(new ChunkPos(250, -3), chunk.getPos());
        var at = new BlockPos(4001, 70, -40);
        assertTrue(chunk.getBlockState(at).isAir());
        assertNull(chunk.setBlockState(at, Blocks.STONE.defaultBlockState(), false), "nothing is built in a world that is gone");
        assertTrue(chunk.getBlockState(at).isAir());
    }

    @Test
    void whoDoesNotWantAChunkMadeGetsNone() throws ReflectiveOperationException {
        assertNull(StoppedWorldLand.at(SavedLand.level(), 0, 0, false));
    }
}
