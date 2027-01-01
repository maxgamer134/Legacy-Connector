package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** Faces a renderer draws in one plane keep its order by a hair's lift (MineFactory Reloaded's stained glass: streaks and a wider border on them). */
class IsbrhStackedFacesTest {
    private static BakedQuad up(float y, float from, float to) {
        float[][] at = {{from, from}, {from, to}, {to, to}, {to, from}};
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            data[i * 8] = Float.floatToRawIntBits(at[i][0]);
            data[i * 8 + 1] = Float.floatToRawIntBits(y);
            data[i * 8 + 2] = Float.floatToRawIntBits(at[i][1]);
        }
        return new BakedQuad(data, -1, Direction.UP, null, true);
    }

    private static float y(BakedQuad quad) {
        return Float.intBitsToFloat(quad.getVertices()[1]);
    }

    @Test
    void theLaterFaceInThePlaneIsLifted() {
        BakedQuad tint = up(0.997F, 0, 1), streaks = up(1, 0, 1), border = up(1, -0.003F, 1.003F);
        List<BakedQuad> out = IsbrhQuads.stacked(List.of(), List.of(tint, streaks, border));
        assertSame(tint, out.get(0));
        assertSame(streaks, out.get(1));
        assertEquals(1.0004F, y(out.get(2)), 1.0E-6F);
        assertEquals(1.0F, y(border), "the renderer's own quad is left as it was");
    }

    @Test
    void aFaceOfTheEarlierPassCounts() {
        assertEquals(1.0004F, y(IsbrhQuads.stacked(List.of(up(1, 0, 1)), List.of(up(1, 0, 1))).get(0)), 1.0E-6F);
    }

    @Test
    void facesSideBySideOrApartStayWhereTheyAre() {
        List<BakedQuad> apart = List.of(up(1, 0, 0.5F), up(1, 0.5F, 1), up(0.997F, 0, 1));
        assertSame(apart, IsbrhQuads.stacked(List.of(), apart));
    }
}
