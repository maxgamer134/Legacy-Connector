package org.kylebeep.legacyconnector.core.input;

/**
 * LWJGL 2's {@code Mouse.getEventDX}/{@code getEventDY} while a screen handles one mouse event: how far the pointer went since the event before it, the
 * same at every call, and apart from {@code getDX}/{@code getDY}, which count from their own last call.
 */
public final class EventMotion {
    private boolean known;
    private int lastX, lastY, dx, dy, depth;

    /** An event at this place, in window pixels (an event sent on inside another one is the same event). */
    public void begin(int x, int y) {
        if (depth++ > 0) return;
        dx = known ? x - lastX : 0;
        dy = known ? y - lastY : 0;
        known = true;
        lastX = x;
        lastY = y;
    }

    public void end() {
        depth--;
    }

    /** The pointer was let go for a screen: the next event has nothing before it. */
    public void reset() {
        known = false;
    }

    public boolean active() {
        return depth > 0;
    }

    public int dx() {
        return dx;
    }

    public int dy() {
        return dy;
    }
}
