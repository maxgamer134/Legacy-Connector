package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** Faces drawn over each other in one plane of the see-through layer: the old games wrote no depth there, the modern one does. */
class SeeThroughLayersTest {
    /** A face looking to {@code dir} at {@code at} on its axis, from {@code min} to {@code max} along both others. */
    private static BakedQuad face(Direction dir, float at, float min, float max) {
        float[][] corners = {{min, min}, {min, max}, {max, max}, {max, min}};
        int axis = dir.getAxis().ordinal(), u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2;
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            data[i * 8 + axis] = Float.floatToRawIntBits(at);
            data[i * 8 + u] = Float.floatToRawIntBits(corners[i][0]);
            data[i * 8 + v] = Float.floatToRawIntBits(corners[i][1]);
            data[i * 8 + 3] = 0x80000000 | i;
            data[i * 8 + 4] = i;
        }
        return new BakedQuad(data, 3, dir, null, false, false);
    }

    private static float at(BakedQuad quad) {
        return Float.intBitsToFloat(quad.getVertices()[quad.getDirection().getAxis().ordinal()]);
    }

    @Test
    void aLargerFaceOverAnotherIsLiftedOffIt() {
        for (Direction dir : Direction.values()) {
            float side = dir.getAxisDirection().getStep() > 0 ? 1 : 0, out = dir.getAxisDirection().getStep();
            BakedQuad tint = face(dir, side - out * 0.003F, 0, 1), pane = face(dir, side, 0, 1), frame = face(dir, side, -0.003F, 1.003F);
            List<BakedQuad> drawn = List.of(tint, pane, frame), got = SeeThroughLayers.apart(drawn);
            assertSame(tint, got.get(0), "already apart: " + dir);
            assertSame(pane, got.get(1), "the lowest stays: " + dir);
            assertEquals(side + out * 0.003F, at(got.get(2)), 1.0E-6F, "outwards: " + dir);
        }
    }

    /** Only the place on the axis changes: size, colour, texture, tint and shading are the mod's. */
    @Test
    void theRestOfTheFaceStays() {
        BakedQuad pane = face(Direction.UP, 1, 0, 1), frame = face(Direction.UP, 1, 0.25F, 0.75F);
        int[] before = frame.getVertices().clone();
        BakedQuad got = SeeThroughLayers.apart(List.of(pane, frame)).get(1);
        assertNotSame(frame, got);
        assertArrayEquals(before, frame.getVertices(), "the mod's own face is not written to");
        int[] after = got.getVertices().clone();
        for (int i = 0; i < 4; i++) after[i * 8 + 1] = before[i * 8 + 1];
        assertArrayEquals(before, after);
        assertEquals(List.of(3, false, false, Direction.UP), List.of(got.getTintIndex(), got.isShade(), got.hasAmbientOcclusion(), got.getDirection()));
    }

    @Test
    void theOrderTheModDrewInDecides() {
        BakedQuad small = face(Direction.NORTH, 0, 0.25F, 0.75F), large = face(Direction.NORTH, 0, 0, 1), top = face(Direction.NORTH, 0, 0, 1);
        List<BakedQuad> got = SeeThroughLayers.apart(List.of(large, small, top));
        assertEquals(0, at(got.get(0)));
        assertEquals(-0.003F, at(got.get(1)), 1.0E-6F);
        assertEquals(-0.006F, at(got.get(2)), 1.0E-6F, "over the small one, which was lifted itself");
    }

    @Test
    void whatCannotFlickerStays() {
        BakedQuad pane = face(Direction.UP, 1, 0, 1), same = face(Direction.UP, 1, 0, 1), lower = face(Direction.UP, 0.5F, -1, 2), back = face(Direction.DOWN, 1, -1, 2);
        List<BakedQuad> drawn = List.of(pane, same, lower, back);
        assertSame(drawn, SeeThroughLayers.apart(drawn), "the same corners, another plane, the other side");
        List<BakedQuad> tiles = List.of(face(Direction.UP, 1, 0, 0.5F), face(Direction.UP, 1, 0.5F, 1));
        assertSame(tiles, SeeThroughLayers.apart(tiles), "side by side");
        BakedQuad slope = face(Direction.UP, 1, -1, 2);
        slope.getVertices()[1] = Float.floatToRawIntBits(0.5F);
        List<BakedQuad> slanted = List.of(pane, slope);
        assertSame(slanted, SeeThroughLayers.apart(slanted), "a slope lies in no plane");
        assertSame(List.of(), SeeThroughLayers.apart(List.of()));
    }
}
