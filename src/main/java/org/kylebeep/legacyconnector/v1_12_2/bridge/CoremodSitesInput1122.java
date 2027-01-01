package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/** The two calls in 1.12.2's {@code GuiScreen.handleInput}, between Forge's events before and after them (see {@code CoremodSitesInput} for 1.7.10). */
public final class CoremodSitesInput1122 {
    private CoremodSitesInput1122() {}

    public static final Site MOUSE = CoremodSites.site("mouse event of a screen (1.12.2)", new Class<?>[] {GuiScreen.class, GuiScreen.class},
            "net/minecraft/client/gui/GuiScreen.func_146269_k()V#replace:func_146274_d()V");

    public static final Site KEY = CoremodSites.site("key event of a screen (1.12.2)", new Class<?>[] {GuiScreen.class, GuiScreen.class},
            "net/minecraft/client/gui/GuiScreen.func_146269_k()V#replace:func_146282_l()V");

    /** Initialises the class (the start report counts these places). */
    public static void touch() {}

    /** Whether a hook took the event; it calls the screen's own method itself when it lets the event through. */
    public static boolean takes(Site place, GuiScreen screen) {
        return place.active() && place.standsOrThrows(screen, screen);
    }
}
