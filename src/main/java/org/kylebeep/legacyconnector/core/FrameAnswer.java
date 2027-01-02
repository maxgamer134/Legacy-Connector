package org.kylebeep.legacyconnector.core;

import java.util.function.Supplier;

/**
 * One answer per drawn frame. The game asks a dimension for its fog colour once for every biome sample around the camera (216 times a frame), a legacy
 * world provider was asked once a frame and may do real work there: averaging the biome colours around the player is thousands of biome lookups.
 * A frame is told by what the answer can depend on: who is asked, the partial tick, the game time and where the camera is. For one thread.
 */
public final class FrameAnswer<V> {
    private Object owner;
    private float partial;
    private long time;
    private double x, y, z;
    private V answer;

    /** The answer for this frame, asked of {@code source} when it is the first question of the frame. A source that throws is not remembered. */
    public V get(Object owner, float partial, long time, double x, double y, double z, Supplier<V> source) {
        if (this.owner != owner || this.partial != partial || this.time != time || this.x != x || this.y != y || this.z != z) {
            this.owner = null;
            answer = source.get();
            this.owner = owner;
            this.partial = partial;
            this.time = time;
            this.x = x;
            this.y = y;
            this.z = z;
        }
        return answer;
    }
}
