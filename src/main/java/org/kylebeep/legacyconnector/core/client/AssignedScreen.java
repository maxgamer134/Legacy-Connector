package org.kylebeep.legacyconnector.core.client;

import java.lang.ref.WeakReference;
import net.minecraft.client.gui.screens.Screen;

/**
 * A legacy mod assigned the field of the open screen. A modern mod's screen is not the legacy mod's to close or to bring back: null leaves it open, and it
 * comes back only where the mod had put its own screen in its place.
 */
public final class AssignedScreen {
    /** The modern mod's screen a legacy mod last put its own in the place of. */
    private static WeakReference<Screen> replaced = new WeakReference<>(null);

    private AssignedScreen() {}

    /** Whether null, assigned while {@code open} is shown, closes it. */
    public static boolean closes(Screen open) {
        return !foreign(open);
    }

    /** Whether an assigned screen is shown; {@code viewed}: the modern screen it is only a view of, or null for a screen of the mod's own. */
    public static boolean shows(Screen open, Screen viewed) {
        if (foreign(viewed)) {
            if (viewed != replaced.get()) return false;
            replaced.clear();
        } else if (foreign(open)) {
            replaced = new WeakReference<>(open);
        }
        return true;
    }

    /** Whether a screen is another modern mod's, neither the game's nor this layer's. */
    private static boolean foreign(Screen screen) {
        if (screen == null) return false;
        String name = screen.getClass().getName();
        return !name.startsWith("net.minecraft.") && !name.startsWith("org.kylebeep.legacyconnector.");
    }
}
