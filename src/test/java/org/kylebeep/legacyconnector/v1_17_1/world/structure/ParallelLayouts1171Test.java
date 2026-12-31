package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Fortresses of old mods laid out on several threads are the ones a single thread lays out: the game's pieces count themselves in static fields. */
class ParallelLayouts1171Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static String fortress(int chunk) {
        var start = new NetherFortressFeature1171.NetherBridgeStart(null, new ChunkPos(chunk, -chunk), 0, 1711L);
        start.generatePieces(null, null, null, chunk, -chunk, null, NoneFeatureConfiguration.INSTANCE);
        StringBuilder out = new StringBuilder();
        for (var piece : start.pieces) out.append(piece.getClass().getSimpleName()).append(piece.getBoundingBox()).append('\n');
        return out.toString();
    }

    @Test
    void fortressesDoNotShareTheirRooms() throws Exception {
        List<String> alone = new ArrayList<>();
        for (int i = 0; i < 200; i++) alone.add(fortress(i));
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<String>> asked = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                int chunk = i;
                asked.add(pool.submit(() -> fortress(chunk)));
            }
            for (int i = 0; i < 200; i++) assertEquals(alone.get(i), asked.get(i).get(60, TimeUnit.SECONDS), "fortress " + i);
        } finally {
            pool.shutdownNow();
        }
    }
}
