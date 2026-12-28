package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** Which faces of a translucent pass are the opaque base of a see-through face over them (the MalisisDoors mixed block's planks under fading gold). */
class IsbrhUnderlayTest {
    private static BakedQuad up(float y, int alphaA, int alphaB) {
        float[][] at = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            data[i * 8] = Float.floatToRawIntBits(at[i][0]);
            data[i * 8 + 1] = Float.floatToRawIntBits(y);
            data[i * 8 + 2] = Float.floatToRawIntBits(at[i][1]);
            data[i * 8 + 3] = (i < 2 ? alphaA : alphaB) << 24 | 0xFFFFFF;
        }
        return new BakedQuad(data, -1, Direction.UP, null, true);
    }

    @Test
    void theOpaqueFaceUnderAFadingOneIsAnUnderlay() {
        BakedQuad planks = up(1, 255, 255), fading = up(1, 255, 0), lifted = up(1.002F, 0, 255);
        assertEquals(List.of(planks), IsbrhQuads.underlays(List.of(planks, fading), s -> true));
        assertEquals(List.of(planks), IsbrhQuads.underlays(List.of(planks, lifted), s -> true));
    }

    /** The measured base of the mixed block: two corners pulled in by 0.0005, so that the gold over it wins. */
    @Test
    void aBasePulledInAtSomeCornersIsStillOne() {
        BakedQuad planks = up(1, 255, 255), fading = up(1, 0, 255), slanted = up(1, 255, 255);
        planks.getVertices()[1] = planks.getVertices()[9] = Float.floatToRawIntBits(0.9995F);
        slanted.getVertices()[1] = slanted.getVertices()[9] = Float.floatToRawIntBits(0.5F);
        assertEquals(List.of(planks), IsbrhQuads.underlays(List.of(planks, fading), s -> true));
        assertEquals(List.of(), IsbrhQuads.underlays(List.of(slanted, fading), s -> true), "a slope lies in no plane");
    }

    @Test
    void everythingElseStaysInItsLayer() {
        BakedQuad planks = up(1, 255, 255), fading = up(1, 255, 0), lower = up(0.5F, 255, 0);
        assertEquals(List.of(), IsbrhQuads.underlays(List.of(fading, planks), s -> true), "drawn over the see-through face, not under it");
        assertEquals(List.of(), IsbrhQuads.underlays(List.of(planks, lower), s -> true), "another plane");
        assertEquals(List.of(), IsbrhQuads.underlays(List.of(planks, planks), s -> true), "two opaque faces");
        assertEquals(List.of(), IsbrhQuads.underlays(List.of(planks, fading), s -> false), "a see-through texture is no opaque base");
        assertEquals(List.of(), IsbrhQuads.underlays(List.of(planks), s -> true));
    }
}
