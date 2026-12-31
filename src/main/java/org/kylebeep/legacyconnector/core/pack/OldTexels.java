package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.JsonArray;

/**
 * The part of a texture the games up to 1.7.10 put on a side of a box (RenderBlocks.renderFaceYNeg to renderFaceXPos): the texels of the box's own
 * bounds, on sides 2 and 5 (north, east) mirrored within them, on the bottom running the same way as on the top. A model that names none takes the opposite
 * end of the texture on sides 2 and 5 and turns the bottom.
 */
public final class OldTexels {
    private OldTexels() {
    }

    /** A model face's {@code uv} for a side (0 to 5: down, up, north, south, west, east) of a box (min x, y, z, max x, y, z in blocks). */
    public static JsonArray uv(int side, double[] box) {
        int across = side < 4 ? 0 : 2;
        double[] u = range(box[across], box[across + 3]), v = side < 2 ? range(box[2], box[5]) : range(box[1], box[4]);
        double top = side < 2 ? v[0] : 16 - v[1], bottom = side < 2 ? v[1] : 16 - v[0];
        JsonArray uv = new JsonArray();
        for (double d : new double[] {u[0], side == 0 ? bottom : top, u[1], side == 0 ? top : bottom}) uv.add(Math.round(d * 100) / 100.0);
        return uv;
    }

    /** The whole texture along an axis where the box leaves the block's place. */
    private static double[] range(double min, double max) {
        return min < 0 || max > 1 ? new double[] {0, 16} : new double[] {min * 16, max * 16};
    }
}
