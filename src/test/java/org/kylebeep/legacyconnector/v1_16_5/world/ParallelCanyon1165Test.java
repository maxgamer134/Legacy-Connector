package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** One canyon carver object carves two chunks at once: each canyon keeps the widths it drew. */
class ParallelCanyon1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Starts a canyon too far away to carve anything: only its widths are drawn. */
    private static void draw(CanyonWorldCarver1165 carver, long seed) {
        carver.carve(null, null, new Random(seed), 63, 0, 0, 100_000, 100_000, null, null);
    }

    private static boolean[] skips(CanyonWorldCarver1165 carver) {
        boolean[] out = new boolean[256];
        for (int y = 1; y <= 256; y++) out[y - 1] = carver.skip(0.8, 0, 0, y);
        return out;
    }

    @Test
    void aSecondCanyonDoesNotChangeTheWidthsOfTheFirst() throws Exception {
        var carver = new CanyonWorldCarver1165(null);
        draw(carver, 5);
        boolean[] mine = skips(carver);
        Thread other = new Thread(() -> draw(carver, 6));
        other.start();
        other.join(20_000);
        assertArrayEquals(mine, skips(carver));
    }
}
