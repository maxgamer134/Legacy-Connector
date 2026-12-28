package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Predicate;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Direction;

/**
 * The star field of an end portal or gateway in the block of a mod. The old games drew it in up to 16 passes with generated texture coordinates; the
 * game's shader does the same passes in one, so the faces are handed to it, with the corners in the order the old renderers used.
 */
public final class PortalFaces {
    /** Corners of the sides (x, y, z): of 1.12.2's renderer; the upper face lies at {@code top}. */
    private static final int[][][] CORNERS = {
            {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}}, // down
            {{0, 1, 1}, {1, 1, 1}, {1, 1, 0}, {0, 1, 0}}, // up
            {{0, 1, 0}, {1, 1, 0}, {1, 0, 0}, {0, 0, 0}}, // north
            {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}}, // south
            {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}}, // west
            {{1, 1, 0}, {1, 1, 1}, {1, 0, 1}, {1, 0, 0}}}; // east

    private PortalFaces() {}

    public static void draw(PoseStack pose, MultiBufferSource buffers, RenderType type, double x, double y, double z, float top, Predicate<Direction> shown) {
        if (pose == null || buffers == null) return;
        var out = buffers.getBuffer(type);
        var matrix = pose.last().pose();
        for (Direction side : Direction.values()) {
            if (!shown.test(side)) continue;
            for (float[] corner : corners(side, top)) out.addVertex(matrix, (float) x + corner[0], (float) y + corner[1], (float) z + corner[2]);
        }
    }

    static float[][] corners(Direction side, float top) {
        float[][] out = new float[4][];
        int[][] corners = CORNERS[side.get3DDataValue()];
        for (int i = 0; i < 4; i++) out[i] = new float[] {corners[i][0], side == Direction.UP ? top : corners[i][1], corners[i][2]};
        return out;
    }
}
