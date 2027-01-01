package org.kylebeep.legacyconnector.core.swap;

/** The HUD while it asks the client player for the sleep timer: old code drew in that call, so the old drawing state is set up for it. Render thread only. */
public final class HudAsks {
    private HudAsks() {}

    /** The modern {@code GuiGraphics} of the HUD that asks, else null (typed loosely: a server has no such class). */
    private static Object graphics;

    public static Object graphics() {
        return graphics;
    }

    /** {@code ask} with {@code hud} as the HUD that asks. */
    public static int with(Object hud, java.util.function.IntSupplier ask) {
        Object before = graphics;
        graphics = hud;
        try {
            return ask.getAsInt();
        } finally {
            graphics = before;
        }
    }
}
