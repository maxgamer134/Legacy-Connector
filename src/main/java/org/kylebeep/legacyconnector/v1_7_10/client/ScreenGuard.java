package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A legacy GUI that throws (a tile entity that has not arrived yet, a missing API) is closed instead of crashing the game. */
public final class ScreenGuard {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Gui");

    /** Classes of the legacy screens that failed this session. */
    private static final java.util.Set<String> BROKEN = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static int failures;

    /** The screens mods' replacements stand in place of, opened again when a replacement fails. */
    public static final org.kylebeep.legacyconnector.core.client.ReplacedScreens<net.minecraft.client.gui.screens.Screen> REPLACED =
            new org.kylebeep.legacyconnector.core.client.ReplacedScreens<>();

    private ScreenGuard() {}

    /** A modern screen showing a legacy one. */
    public interface Host {
        Object mcc$hosted();
    }

    /**
     * Whether a screen of this class failed before. Such a screen no longer takes the place of the title screen or another screen of
     * the game: closing a broken main menu replacement opens the title screen, which the mod replaced again, until the stack ran out.
     */
    public static boolean broken(Object legacyScreen) {
        return legacyScreen != null && BROKEN.contains(legacyScreen.getClass().getName());
    }

    /** The legacy GUI a modern screen shows. */
    private static Object shown(Object screen) {
        return screen instanceof LegacyContainerScreen c ? c.legacy() : screen instanceof Host h ? h.mcc$hosted() : null;
    }

    /** {@link #run} for the player's input: what a single-world mod changes with it is changed on the server ({@code SingleWorldUse.input}). */
    public static boolean input(Object screen, Runnable code) {
        Object legacy = shown(screen);
        return run(screen, () -> org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse.input(legacy, code));
    }

    /** Like {@link #run} without closing the screen: for code that runs while the screen is being closed already. */
    public static boolean runQuiet(Object screen, Runnable code) {
        try {
            org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse.inGui(shown(screen), code);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The legacy GUI {} failed while closing", screen.getClass().getName(), e);
            return false;
        }
    }

    /** How many times a screen was closed because its code failed. */
    static int failures() {
        return failures;
    }

    /** The screen a failed one had replaced comes back, a window with its menu. */
    private static void restore(Minecraft mc, net.minecraft.client.gui.screens.Screen back) {
        if (back instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> window && mc.player != null) mc.player.containerMenu = window.getMenu();
        REPLACED.restore(back, mc::setScreen);
    }

    /**
     * Runs legacy GUI code; on failure logs it, closes the screen (showing the one it replaced, if a mod put it in another's place) and tells the
     * player. Returns false then.
     */
    public static boolean run(Object screen, Runnable code) {
        try {
            org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse.inGui(shown(screen), code);
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (e instanceof RuntimeException r && org.kylebeep.legacyconnector.compat.swiftboot.SwiftBootCompat.abortedFrame(r)) throw r;
            failures++;
            LOG.error("The legacy GUI {} failed and was closed", screen.getClass().getName(), e);
            if (screen instanceof Host host && host.mcc$hosted() != null) BROKEN.add(host.mcc$hosted().getClass().getName());
            var mc = Minecraft.getInstance();
            var back = screen instanceof net.minecraft.client.gui.screens.Screen failed ? REPLACED.failed(failed) : null;
            mc.execute(() -> {
                if (mc.screen == screen) {
                    if (back == null) mc.setScreen(null);
                    else restore(mc, back);
                }
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("A legacy GUI failed and was closed: " + e), false);
            });
            return false;
        }
    }
}
