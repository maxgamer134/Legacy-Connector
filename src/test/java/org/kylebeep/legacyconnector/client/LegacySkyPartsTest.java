package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The sky meshes against values worked out apart from the code, from 1.12.2's {@code RenderGlobal.renderSky(BufferBuilder, float, boolean)} and {@code renderStars}. */
class LegacySkyPartsTest {
    private final List<double[]> got = new ArrayList<>();

    @Test
    void theUpperPlaneIsSeenFromBelow() {
        LegacySkyParts.plane(16.0F, false, (x, y, z) -> got.add(new double[] {x, y, z}));
        // the original's 13 by 13 quads of 64 blocks, each cut into 4 by 4
        assertEquals(13 * 13 * 16 * 4, got.size());
        assertArrayEquals(new double[] {-384, 16, -384}, got.get(0));
        assertArrayEquals(new double[] {-368, 16, -384}, got.get(1));
        assertArrayEquals(new double[] {-368, 16, -368}, got.get(2));
        assertArrayEquals(new double[] {432, 16, 448}, got.get(got.size() - 1));
    }

    /**
     * 1.12.2 worked the fog out per pixel, this game's sky shader does at the corners of each triangle and blends between them. In the middle of the
     * original's quads the blended distance is up to 18 blocks too long, a dark star with four points above the player; here it stays within 3.
     */
    @Test
    void theFogsDistanceIsRightBetweenTheCorners() {
        LegacySkyParts.plane(16.0F, false, (x, y, z) -> got.add(new double[] {x, y, z}));
        double worst = 0;
        for (int quad = 0; quad < got.size(); quad += 4) {
            for (int[] corners : new int[][] {{0, 1, 2}, {2, 3, 0}}) {
                double[] a = got.get(quad + corners[0]), b = got.get(quad + corners[1]), c = got.get(quad + corners[2]);
                for (int i = 0; i <= 8; i++) {
                    for (int j = 0; j + i <= 8; j++) {
                        double u = i / 8.0, v = j / 8.0, w = 1 - u - v;
                        double blended = u * length(a[0], a[2]) + v * length(b[0], b[2]) + w * length(c[0], c[2]);
                        worst = Math.max(worst, Math.abs(blended - length(u * a[0] + v * b[0] + w * c[0], u * a[2] + v * b[2] + w * c[2])));
                    }
                }
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(worst < 3.1, "the distance is off by " + worst + " blocks");
    }

    private static double length(double x, double z) {
        return Math.sqrt(x * x + 16.0 * 16.0 + z * z);
    }

    @Test
    void theLowerPlaneIsSeenFromAbove() {
        LegacySkyParts.plane(-16.0F, true, (x, y, z) -> got.add(new double[] {x, y, z}));
        assertEquals(13 * 13 * 16 * 4, got.size());
        assertArrayEquals(new double[] {-368, -16, -384}, got.get(0));
        assertArrayEquals(new double[] {-384, -16, -384}, got.get(1));
    }

    @Test
    void theStarsAreTheOriginals() {
        LegacySkyParts.stars((x, y, z) -> got.add(new double[] {x, y, z}));
        assertEquals(780 * 4, got.size());
        assertArrayEquals(new double[] {-53.42527643392977, 69.84777225290135, 47.61379694886983}, got.get(0), 1.0E-9);
        assertArrayEquals(new double[] {-53.06845677969113, 70.00370777262579, 47.783521257124406}, got.get(2), 1.0E-9);
        assertArrayEquals(new double[] {-19.4096891073779, 92.14289481921426, -33.66044943249118}, got.get(got.size() - 1), 1.0E-9);
    }
}
