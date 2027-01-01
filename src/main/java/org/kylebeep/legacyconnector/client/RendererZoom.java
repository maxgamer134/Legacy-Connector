package org.kylebeep.legacyconnector.client;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides;

/**
 * The eased zoom of the view ({@code fovModifierHand} and the tick before's) was a field of each {@code EntityRenderer}. A mod that puts a renderer of its own in the
 * game's place shows that one's: 0 while it has never ticked, then eased up to the player's, and later where it stood when it was taken out. The game's own stands still
 * meanwhile. The modern game has one counter; it is changed over with the renderer.
 *
 * <p>With both at 0 the angle of the view is 0, for which {@code gluPerspective} did nothing: the frame was drawn with no perspective at all ({@link #empty}).
 */
public final class RendererZoom {
    /** The counters of the renderers not in use, {now, the tick before}; the game's own is under {@link #GAMES}. */
    private static final Map<Object, float[]> KEPT = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Object GAMES = new Object();
    private static Object used = GAMES;

    private RendererZoom() {}

    private static Object installed() {
        Object renderer = LegacyRendererOverrides.replacedRenderer();
        if (renderer == null) renderer = RendererOverrides1122.replacedRenderer();
        return renderer == null ? GAMES : renderer;
    }

    /** The counters to go on with, {now, the tick before}, when another renderer has been put in since the last call; otherwise null. */
    public static float[] changed(float now, float before) {
        return change(installed(), now, before);
    }

    static float[] change(Object renderer, float now, float before) {
        if (renderer == used) return null;
        KEPT.put(used, new float[] {now, before});
        used = renderer;
        float[] own = KEPT.remove(renderer);
        return own == null ? new float[2] : own;
    }

    /** The counters of a renderer that is not in use, for old code that reads or writes them; null for the one in use. */
    public static float[] kept(Object renderer, boolean mods) {
        Object key = mods ? renderer : GAMES;
        return key == used ? null : KEPT.computeIfAbsent(key, k -> new float[2]);
    }

    /** Whether the frame is drawn without a perspective: a mod's renderer that has not ticked yet. */
    public static boolean empty(float now, float before) {
        return used != GAMES && now == 0.0F && before == 0.0F;
    }

    static void reset() {
        KEPT.clear();
        used = GAMES;
    }

    static Object games() {
        return GAMES;
    }
}
