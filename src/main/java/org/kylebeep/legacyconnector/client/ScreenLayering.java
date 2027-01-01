package org.kylebeep.legacyconnector.client;

import org.joml.Matrix4f;

/**
 * The game's armour render types put what they draw "a little nearer" by shrinking it towards the origin of the view
 * ({@code VIEW_OFFSET_Z_LAYERING}). In the world the origin is the camera, so that is nearer. A screen has no camera there: its
 * figure (the inventory's) is shrunk towards the screen's upper left corner and the far plane, which puts the faces turned down or
 * to the right BEHIND the body they lie on. Armour that sits exactly on the body, as many mods' suit models do, showed the skin
 * there (the game's own armour is a pixel larger and does not).
 */
public final class ScreenLayering {
    /** The factor of {@code RenderStateShard.VIEW_OFFSET_Z_LAYERING}. */
    static final float SCALE = 0.99975586F;
    /** How far nearer to the viewer, in the units of a screen (a pixel of the scaled interface). */
    static final float NEARER = 0.05F;

    private ScreenLayering() {
    }

    /** Whether the projection is a screen's (parallel), not a camera's. */
    public static boolean parallel(Matrix4f projection) {
        return projection.m23() == 0.0F;
    }

    /**
     * For a pose that is drawn with the layering on: in a screen, takes the shrinking back and moves it towards the viewer instead.
     * In the world the pose is left alone.
     */
    public static void armor(Matrix4f pose, Matrix4f projection) {
        if (parallel(projection)) pose.translateLocal(0.0F, 0.0F, NEARER).scaleLocal(1.0F / SCALE);
    }
}
