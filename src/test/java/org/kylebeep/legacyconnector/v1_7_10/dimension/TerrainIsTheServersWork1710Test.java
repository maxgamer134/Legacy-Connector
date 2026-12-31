package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.chunk.ChunkAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.ServerWork;

/** A mod's chunk provider runs on a worker of its own after the game's step has returned; it is the server's side there, and known as a thread that generates. */
class TerrainIsTheServersWork1710Test {
    private static volatile boolean marked;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Provider extends LegacyChunkGenerator {
        private Provider() {
            super(0, null);
        }

        @Override
        ChunkAccess fill(ChunkAccess chunk, boolean additive) {
            marked = ServerWork.serverSide();
            return chunk;
        }
    }

    @Test
    void theProviderIsMarked() throws Exception {
        marked = false;
        Allocated.of(Provider.class).fillFromNoise(null, null, null, null).get();
        assertTrue(marked);
        assertFalse(ServerWork.serverSide());
    }
}
