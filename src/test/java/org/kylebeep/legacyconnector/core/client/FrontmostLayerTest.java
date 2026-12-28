package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** A field of glass whose renderer puts an edge on every side of a face that no glass follows on, and draws the faces between two blocks too (#721). */
class FrontmostLayerTest {
    private static final float EDGE = 3 / 16.0F;

    /** A face on side {@code d} lifted by {@code lift}, from {@code from} to {@code to} on the two other axes. */
    private static BakedQuad quad(Direction d, float lift, float[] from, float[] to) {
        int axis = d.getAxis().ordinal(), across = (axis + 1) % 3, up = (axis + 2) % 3;
        float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 + lift : -lift;
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            data[i * 8 + axis] = Float.floatToRawIntBits(plane);
            data[i * 8 + across] = Float.floatToRawIntBits(i == 0 || i == 3 ? from[across] : to[across]);
            data[i * 8 + up] = Float.floatToRawIntBits(i < 2 ? from[up] : to[up]);
        }
        return new BakedQuad(data, -1, d, null, true);
    }

    /** What the mod's renderer draws for a block with glass on {@code glass}. */
    private static List<BakedQuad> block(int glass) {
        List<BakedQuad> out = new ArrayList<>();
        for (Direction face : Direction.values()) {
            out.add(quad(face, 0, new float[] {0, 0, 0}, new float[] {1, 1, 1}));
            for (Direction edge : Direction.values()) {
                if (edge.getAxis() == face.getAxis() || (glass & bit(edge)) != 0) continue;
                float[] from = {0, 0, 0}, to = {1, 1, 1};
                if (edge.getAxisDirection() == Direction.AxisDirection.POSITIVE) from[edge.getAxis().ordinal()] = 1 - EDGE;
                else to[edge.getAxis().ordinal()] = EDGE;
                out.add(quad(face, 0.001F * (edge.get3DDataValue() + 1), from, to));
            }
        }
        return out;
    }

    private static int bit(Direction d) {
        return 1 << d.get3DDataValue();
    }

    private static long on(List<BakedQuad> quads, Direction d) {
        return quads.stream().filter(q -> q.getDirection() == d).count();
    }

    @Test
    void aFieldOfThreeByThreeHasOneFrame() {
        int frames = 0;
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                int glass = (x > 0 ? bit(Direction.WEST) : 0) | (x < 2 ? bit(Direction.EAST) : 0) | (z > 0 ? bit(Direction.NORTH) : 0) | (z < 2 ? bit(Direction.SOUTH) : 0);
                List<BakedQuad> seen = FrontmostLayer.seen(block(glass), glass);
                for (Direction d : Direction.values()) if ((glass & bit(d)) != 0) assertEquals(0, on(seen, d), "nothing between two blocks: " + x + " " + z + " " + d);
                int outer = 4 - Integer.bitCount(glass);
                assertEquals(1 + outer, on(seen, Direction.UP), "the face and an edge on each outer side");
                frames += outer;
            }
        }
        assertEquals(12, frames, "one frame around the field");
    }

    @Test
    void aBlockAloneKeepsEverything() {
        List<BakedQuad> all = block(0);
        assertSame(all, FrontmostLayer.seen(all, 0));
    }

    /** What is beside a side no quad fills shows through it. */
    @Test
    void aSideThatIsNotFilledStays() {
        List<BakedQuad> pipe = List.of(quad(Direction.EAST, 0, new float[] {0, 0.25F, 0.25F}, new float[] {1, 0.75F, 0.75F}),
                quad(Direction.UP, 0, new float[] {0, 0, 0}, new float[] {1, 1, 1}));
        assertSame(pipe, FrontmostLayer.seen(pipe, bit(Direction.EAST)));
        assertEquals(List.of(pipe.get(0)), FrontmostLayer.seen(pipe, bit(Direction.EAST) | bit(Direction.UP)));
    }
}
