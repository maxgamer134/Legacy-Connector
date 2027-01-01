package org.kylebeep.legacyconnector.v1_18_2.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * {@code Minecraft.screen} for mods of 1.18.2 and older. Up to 1.18.2 the world list opened the screen for a new world itself, so a handler of the opening
 * event found the world list in {@code Minecraft.screen} (and chose the mod's world type then). Today the game shows its "Preparing" message in
 * between; with no world yet the empty list opens the screen by itself, naming no screen before it. A world made again from an old one had a message in between in those versions too, so nothing changes there. Render thread only.
 */
public final class ScreenBefore1182 {
    /** What was open as the game began to open the screen for a new world. */
    private static Screen left;
    private static Screen from;

    private ScreenBefore1182() {
    }

    /** The game begins to open the screen for a new world, from {@code asked} when it names one. */
    public static void leaving(Minecraft mc, Screen asked) {
        left = asked != null ? asked : mc.screen;
    }

    /** Runs {@code opens}, which shows that screen. */
    public static void opening(Runnable opens) {
        from = left;
        left = null;
        try {
            opens.run();
        } finally {
            from = null;
        }
    }

    /** {@code minecraft.screen}. */
    public static Screen screen(Minecraft mc) {
        Screen now = mc.screen, asked = from;
        return asked != null && now instanceof GenericMessageScreen ? asked : now;
    }
}
