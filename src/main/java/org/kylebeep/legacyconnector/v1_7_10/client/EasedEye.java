package org.kylebeep.legacyconnector.v1_7_10.client;

/**
 * How much of a legacy mod's {@code eyeHeight} change one of the game's cameras holds. The camera follows the eye softly: each tick it goes half of
 * what is left ({@code Camera.tick}) and a frame lies between two ticks. A change taken off in full while the camera held a part of it left the
 * view beside the mod's own height, by a step at every tick, for as long as the mod moved the eye. The change goes the same way here.
 */
public final class EasedEye {
    /** A camera that keeps its {@link EasedEye}. */
    public interface Holder {
        EasedEye legacyconnector$easedEye();
    }

    private float old, now;
    private boolean ticked;
    /** A mod's renderer placed this camera, and the game's easing has not caught up with the eye since. */
    private boolean placed;

    /**
     * With each {@code Camera.tick}: {@code change} is what the eye height the camera read there holds of the mod's, {@code renderer} whether a mod's
     * renderer places the camera now.
     */
    public void tick(float change, boolean renderer) {
        ticked = true;
        old = now;
        now += (change - now) * 0.5F;
        placed = renderer || placed && (Math.abs(now - change) > 1.0E-4F || Math.abs(old - change) > 1.0E-4F);
    }

    /**
     * How far the camera lags behind the eye after the mod took its renderer out (when the player has the normal size again): under that
     * renderer the view stood at the eye, so it stays there and does not ease from a height nobody saw. 0 for a camera no mod placed.
     */
    public float lag(float partialTick, float change) {
        return placed ? held(partialTick, change) - change : 0.0F;
    }

    /** What the camera holds in a frame; all of {@code change} in a camera that never ticked, which was put at the eye itself. */
    public float held(float partialTick, float change) {
        return ticked ? net.minecraft.util.Mth.lerp(partialTick, old, now) : change;
    }
}
