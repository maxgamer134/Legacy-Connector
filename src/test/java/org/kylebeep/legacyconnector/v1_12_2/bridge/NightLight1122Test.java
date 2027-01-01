package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code World.getLight(pos, checkNeighbors)} takes the night off the sky's light in both forms, {@code getLight(pos)} does not (1.12.2). */
class NightLight1122Test {
    /** Open sky over x 0, a lamp's 13 at x 1. */
    private static final class Night extends ServerLevel {
        private Night() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override
        public int getRawBrightness(net.minecraft.core.BlockPos pos, int darker) {
            return Math.max(pos.getX() == 1 ? 13 : 0, 15 - darker);
        }

        @Override
        public int getSeaLevel() {
            return 63;
        }

        @Override
        public int getSkyDarken() {
            return 11;
        }
    }

    private static final class Seen extends World {
        Seen(ServerLevel level) {
            super(level);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Blood Magic's night sight works where this is 9 or less: outside it never did. */
    @Test
    void theNightIsDarkToTheOneWhoAsksForThePlaceOnly() throws Exception {
        var night = Allocated.of(Night.class);
        // a server on another thread: nothing is loaded for this read
        Allocated.set(night, ServerLevel.class, "server", Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class));
        var world = new Seen(night);
        var outside = new BlockPos(0, 64, 0);
        assertEquals(4, world.getLight(outside, false));
        assertEquals(13, world.getLight(new BlockPos(1, 64, 0), false));
        assertEquals(15, world.getLight(outside), "plants ask this one");
    }
}
