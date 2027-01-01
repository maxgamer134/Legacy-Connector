package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;

/** Faces an old mod drew over each other in one plane of the see-through terrain layer. */
public final class SeeThroughLayers {
    private SeeThroughLayers() {}

    /** How far apart two layers lie afterwards: the distance old renderers themselves put between two layers they did not draw in one plane. */
    private static final float STEP = 0.003F;
    private static final float SAME = 1.0E-4F;

    /**
     * The faces of one block's see-through layer, with each face that was drawn over another one in the same plane lifted off it.
     *
     * <p>Old versions wrote no depth while they drew the see-through terrain layer ({@code glDepthMask(false)} before that pass, 1.7.10 and 1.12.2
     * alike), so of two faces in one plane the later one was simply drawn over the earlier. The modern layer writes depth. Two faces with the same
     * corners still come out at the same depth everywhere and stay as they are; two of different size (a pane, and its frame that reaches a little
     * further) differ by a rounding, and flicker in dots and stripes.
     *
     * <p>Only for the see-through layer: the solid and cut-out layers wrote depth in the old versions too.
     *
     * @param quads in the order the mod drew them; not changed
     * @return the same list when there is nothing to lift
     */
    public static List<BakedQuad> apart(List<BakedQuad> quads) {
        int size = quads.size();
        if (size < 2) return quads;
        List<BakedQuad> out = null;
        float[][] boxes = new float[size][];
        int[] steps = new int[size];
        for (int i = 0; i < size; i++) {
            BakedQuad over = quads.get(i);
            float[] box = boxes[i] = box(over);
            if (box == null) continue;
            for (int k = 0; k < i; k++) {
                float[] under = boxes[k];
                if (under == null || quads.get(k).getDirection() != over.getDirection() || !(Math.abs(under[0] - box[0]) < SAME) || !overlap(under, box)) continue;
                steps[i] = Math.max(steps[i], steps[k] + (sameCorners(under, box) ? 0 : 1));
            }
            if (steps[i] == 0) continue;
            if (out == null) out = new ArrayList<>(quads);
            out.set(i, lifted(over, steps[i] * STEP));
        }
        return out == null ? quads : out;
    }

    /** {place on the axis, min and max along the two others} of a face that lies along its axis; null for a slanted one. */
    private static float[] box(BakedQuad quad) {
        int[] data = quad.getVertices();
        int axis = quad.getDirection().getAxis().ordinal();
        float[] min = new float[3], max = new float[3];
        for (int a = 0; a < 3; a++) {
            min[a] = Float.POSITIVE_INFINITY;
            max[a] = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < 4; i++) {
                float at = Float.intBitsToFloat(data[i * (data.length / 4) + a]);
                min[a] = Math.min(min[a], at);
                max[a] = Math.max(max[a], at);
            }
        }
        if (!(max[axis] - min[axis] < SAME)) return null;
        int u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2;
        return new float[] {(min[axis] + max[axis]) / 2, min[u], max[u], min[v], max[v]};
    }

    private static boolean overlap(float[] a, float[] b) {
        return Math.min(a[2], b[2]) - Math.max(a[1], b[1]) > SAME && Math.min(a[4], b[4]) - Math.max(a[3], b[3]) > SAME;
    }

    private static boolean sameCorners(float[] a, float[] b) {
        for (int i = 1; i < 5; i++) if (Math.abs(a[i] - b[i]) >= SAME) return false;
        return true;
    }

    private static BakedQuad lifted(BakedQuad quad, float by) {
        Direction dir = quad.getDirection();
        int axis = dir.getAxis().ordinal();
        int[] data = quad.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int at = i * (data.length / 4) + axis;
            data[at] = Float.floatToRawIntBits(Float.intBitsToFloat(data[at]) + dir.getAxisDirection().getStep() * by);
        }
        return new BakedQuad(data, quad.getTintIndex(), dir, quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }
}
