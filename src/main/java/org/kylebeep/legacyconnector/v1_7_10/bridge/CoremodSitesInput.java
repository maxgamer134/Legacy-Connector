package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * The two calls in 1.7.10's {@code GuiScreen.handleInput}: one {@code handleMouseInput} for each waiting mouse event, one {@code handleKeyboardInput} for each
 * waiting key. Newer Forge versions have an event there, and mods for 1.7.10 that need one redirect the calls: their screens are clicked and typed into from
 * that hook alone. The shim's screen sends every modern event through here ({@code GuiScreen.mcc$dispatchMouse}, {@code mcc$dispatchKey}).
 */
public final class CoremodSitesInput {
    private CoremodSitesInput() {}

    public static final Site MOUSE = CoremodSites.site("mouse event of a screen", new Class<?>[] {GuiScreen.class, GuiScreen.class},
            "net/minecraft/client/gui/GuiScreen.func_146269_k()V#replace:func_146274_d()V");

    public static final Site KEY = CoremodSites.site("key event of a screen", new Class<?>[] {GuiScreen.class, GuiScreen.class},
            "net/minecraft/client/gui/GuiScreen.func_146269_k()V#replace:func_146282_l()V");

    /** Initialises the class (the start report counts these places). */
    public static void touch() {}

    /** Whether a hook took the event; it calls the screen's own method itself when it lets the event through. */
    public static boolean takes(Site place, GuiScreen screen) {
        return place.active() && place.standsOrThrows(screen, screen);
    }
}
