package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.util.MergedHandlers;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard;

/**
 * In 1.12 every window with slots was a {@code GuiContainer}, the game's chest and inventory too: each slot was drawn by its {@code drawSlot}, and
 * {@code onGuiClosed} ran when it closed. A mod's mixin into those two reached them all. The game's own windows are screens of today, so they ask the old
 * methods of their stand-in here, and only when a mixin is in the class: without one the old methods have nothing to add.
 */
public final class WindowSlots1122 {
    /** Windows whose old slot drawing threw: drawn by the game alone from then on. */
    private static final Set<Screen> FAILED = Collections.newSetFromMap(new WeakHashMap<>());
    /** The stand-in of the window being drawn, brought up to date once a frame: at the window's first slot. */
    private static GuiContainer view;
    private static AbstractContainerScreen<?> viewed;

    private WindowSlots1122() {}

    /** Whether a mixin of a mod is in the old window class. */
    static boolean mixedInto() {
        return MergedHandlers.in(GuiContainer.class);
    }

    private static boolean ours(Screen screen) {
        return screen instanceof LegacyContainerScreen1122 || screen instanceof LegacyScreen1122;
    }

    /** Draws a slot of a window of the game: {@code game} is the game's own drawing of it. */
    public static void draw(AbstractContainerScreen<?> screen, GuiGraphics graphics, Slot slot, Runnable game) {
        if (!mixedInto() || ours(screen) || FAILED.contains(screen)) {
            game.run();
            return;
        }
        if (viewed != screen || slot.index == 0) {
            viewed = screen;
            view = ScreenEvents1122.legacyOf(screen) instanceof GuiContainer window ? window : null;
        }
        var slots = view == null ? null : view.inventorySlots;
        if (slots == null || slot.index < 0 || slot.index >= slots.inventorySlots.size()) {
            game.run();
            return;
        }
        through(screen, graphics, view, slots.inventorySlots.get(slot.index), game);
    }

    /** The old method draws the slot, and the base of it is the game's drawing. What it throws costs the mod its part, not the player the slot. */
    static void through(Screen screen, GuiGraphics graphics, GuiContainer window, legacyconnector.v1_12_2.net.minecraft.inventory.Slot slot, Runnable game) {
        boolean[] drawn = {false};
        var before = window.mcc$modernSlotDrawer;
        window.mcc$modernSlotDrawer = s -> {
            drawn[0] = true;
            game.run();
        };
        RenderContext.beginGui(graphics);
        try {
            window.mcc$drawSlot(slot);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            FAILED.add(screen);
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("A mod's code in the slot drawing of {} failed; drawing its slots without it", screen.getClass().getName(), e);
            if (drawn[0]) return;
            drawn[0] = true;
            game.run();
        } finally {
            RenderContext.end();
            window.mcc$modernSlotDrawer = before;
        }
    }

    /** A window of the game closes: {@code onGuiClosed} of its stand-in. A mod's own window hears it from its host. */
    static void onClosing(net.neoforged.neoforge.client.event.ScreenEvent.Closing e) {
        if (viewed == e.getScreen()) {
            viewed = null;
            view = null;
        }
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> screen) || ours(screen) || !mixedInto()) return;
        if (ScreenEvents1122.legacyOf(screen) instanceof GuiContainer window) ScreenGuard.runQuiet(screen, window::onGuiClosed);
    }
}
