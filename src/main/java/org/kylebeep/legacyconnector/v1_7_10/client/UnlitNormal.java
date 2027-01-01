package org.kylebeep.legacyconnector.v1_7_10.client;

import org.joml.Vector3f;

/**
 * The normal that gives a surface drawn with GL lighting off its full colour from the game's lit entity shaders: 0.4, plus 0.6 for each light by the
 * angle to it. Straight up is that normal under the lights of the level. The lights of the figure in the inventory point the other way in its space
 * (the figure is drawn head down there), and straight up took only the 0.4: the lamps and glow layers of a suit were dark in the inventory alone.
 */
final class UnlitNormal {
    static final float[] UP = {0.0F, 1.0F, 0.0F};
    private static final float FULL = 0.999F;

    private record Known(float x0, float y0, float z0, float x1, float y1, float z1, float[] normal) {}

    private static volatile Known known;

    private UnlitNormal() {}

    /** Light directions under which {@link #UP} has its full colour, for a mesh that was made with it and is drawn turned. */
    static Vector3f[] lights() {
        return new Vector3f[] {new Vector3f(UP), new Vector3f(UP)};
    }

    /** For the light directions in force; asked for each vertex, so the last answer is kept. */
    static float[] of(Vector3f a, Vector3f b) {
        Known k = known;
        if (k != null && k.x0 == a.x && k.y0 == a.y && k.z0 == a.z && k.x1 == b.x && k.y1 == b.y && k.z1 == b.z) return k.normal;
        float[] normal = find(a, b);
        known = new Known(a.x, a.y, a.z, b.x, b.y, b.z, normal);
        return normal;
    }

    /** Straight up when that is fully lit, else the best of the middle between the lights and the two lights themselves. */
    private static float[] find(Vector3f a, Vector3f b) {
        Vector3f best = new Vector3f(0.0F, 1.0F, 0.0F);
        float most = light(best, a, b);
        if (most >= FULL) return UP;
        for (Vector3f v : new Vector3f[] {new Vector3f(a).add(b), new Vector3f(a), new Vector3f(b)}) {
            if (v.lengthSquared() < 1.0E-6F) continue;
            v.normalize();
            float light = light(v, a, b);
            if (light > most + 1.0E-3F) {
                most = light;
                best = v;
            }
        }
        return new float[] {best.x, best.y, best.z};
    }

    /** The shader's {@code minecraft_mix_light}. */
    static float light(Vector3f normal, Vector3f a, Vector3f b) {
        return Math.min(1.0F, 0.4F + 0.6F * (Math.max(0.0F, normal.dot(a)) + Math.max(0.0F, normal.dot(b))));
    }
}
