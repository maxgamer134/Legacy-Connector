package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.ClientPauseChangeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A mod's own picture in place of "loading terrain", on joining a world and on every change of dimension. Up to Minecraft 1.18.1 the client closed whatever
 * screen was up when the player's position arrived ({@code ClientPacketListener.handleMovePlayer}: {@code setScreen(null)}), so such a screen never closed
 * itself. Since 1.18.2 the game's loading screen does that, and a screen in its place stayed for ever. It now goes when the one it stands for would have gone:
 * the ground is there, or 30 seconds have passed.
 *
 * <p>The game does not pause behind it. The game's own loading screen does not pause either, and a paused server sends no ground.
 */
public final class LoadingStandIn {
    private static final long LONGEST = 30_000L;
    private static boolean listening;
    private static Screen shown;
    private static ReceivingLevelScreen meant;
    private static long since;

    private LoadingStandIn() {}

    /** A mod's listener answered {@code event} with {@code screen}. */
    public static void answered(ScreenEvent.Opening event, Screen screen) {
        // the event a closing screen is announced with names that screen twice: what a mod opens after the loading screen stays
        if (event.getScreen() == event.getCurrentScreen() || !(event.getScreen() instanceof ReceivingLevelScreen loading)) return;
        if (screen == null || screen instanceof ReceivingLevelScreen) return;
        shown = screen;
        meant = loading;
        since = System.currentTimeMillis();
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientPauseChangeEvent.Pre e) -> {
            if (e.isPaused() && isUp(Minecraft.getInstance().screen)) e.setCanceled(true);
        });
    }

    /** Whether {@code screen} is a mod's picture the game is still loading behind. */
    public static boolean isUp(Screen screen) {
        return screen != null && screen == shown;
    }

    private static void tick(Minecraft mc) {
        if (shown == null) return;
        boolean up = isUp(mc.screen);
        if (up && !over(meant.levelReceived.getAsBoolean(), System.currentTimeMillis() - since)) return;
        shown = null;
        meant = null;
        if (up) mc.setScreen(null);
    }

    static boolean over(boolean received, long millis) {
        return received || millis > LONGEST;
    }
}
