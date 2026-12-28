package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A side drawn as a rough surface (ChromatiCraft's geode ores: 8 by 8 slanted pieces, none in the plane of the face) is drawn: no flat face goes over it. */
class IsbrhCoveredSideTest {
    private static final int CELLS = 8;

    /** The block model class needs the game's registries: without this the test only passed after another one had started them. */
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The height under the face at a corner of the grid: 0 to {@code rough}, never the same for a whole cell. */
    private static float depth(int a, int b, float from, float rough) {
        return from + rough * ((a * 3 + b * 5) % 4) / 3;
    }

    private static List<BakedQuad> relief(Direction d, float from, float rough, int without) {
        int axis = d.getAxis().ordinal();
        boolean high = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        List<BakedQuad> out = new ArrayList<>();
        for (int cell = 0; cell < CELLS * CELLS; cell++) {
            if (cell == without) continue;
            int a = cell % CELLS, b = cell / CELLS;
            int[][] corners = {{a, b}, {a + 1, b}, {a + 1, b + 1}, {a, b + 1}};
            int[] data = new int[32];
            for (int i = 0; i < 4; i++) {
                float deep = depth(corners[i][0], corners[i][1], from, rough);
                data[i * 8 + axis] = Float.floatToRawIntBits(high ? 1 - deep : deep);
                data[i * 8 + (axis + 1) % 3] = Float.floatToRawIntBits(corners[i][0] / (float) CELLS);
                data[i * 8 + (axis + 2) % 3] = Float.floatToRawIntBits(corners[i][1] / (float) CELLS);
            }
            out.add(new BakedQuad(data, -1, d, null, true));
        }
        return out;
    }

    @Test
    void aRoughSideIsCovered() {
        for (Direction d : Direction.values()) {
            assertTrue(IsbrhBlockModel.covers(relief(d, 0.05F, 0.2F, -1), d), d.toString());
            assertTrue(IsbrhBlockModel.covers(relief(d, -0.1F, 0.2F, -1), d), d + " standing out of the block");
        }
    }

    @Test
    void aGapOrAModelFurtherInsideIsNot() {
        for (Direction d : Direction.values()) {
            assertFalse(IsbrhBlockModel.covers(relief(d, 0.05F, 0.2F, 27), d), d + " with a hole");
            assertFalse(IsbrhBlockModel.covers(relief(d, 0.6F, 0.2F, -1), d), d + " deep inside");
            assertFalse(IsbrhBlockModel.covers(relief(d.getOpposite(), 0.05F, 0.2F, -1), d), d + " drawn on the other side only");
            assertFalse(IsbrhBlockModel.covers(List.of(), d));
        }
    }
}
