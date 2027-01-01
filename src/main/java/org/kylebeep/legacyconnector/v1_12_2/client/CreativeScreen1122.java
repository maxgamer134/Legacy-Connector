package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainerCreative;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CreativeTabBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui;

/** What 1.12.2 mods do to the creative screen through {@link GuiContainerCreative} (its selected tab and its keys), done to the game's own screen. */
public final class CreativeScreen1122 {
    private CreativeScreen1122() {}

    /** The game's screen shows this tab. */
    public static void shown(CreativeModeTab tab) {
        if (Client1122.present()) GuiContainerCreative.mcc$shown(ModernScreens1122.shownIndex(tab));
    }

    /** The modern tab of the index a mod wrote since a tab was shown last, or null. */
    public static CreativeModeTab chosen() {
        if (!Client1122.present()) return null;
        int index = GuiContainerCreative.mcc$chosen();
        CreativeTabs tab;
        synchronized (CreativeTabs.mcc$TABS) {
            tab = index >= 0 && index < CreativeTabs.mcc$TABS.size() ? CreativeTabs.mcc$TABS.get(index) : null;
        }
        return tab == null ? null : modern(tab);
    }

    /** The modern tab that stands for a tab of 1.12.2's or a mod's, or null. */
    static CreativeModeTab modern(CreativeTabs tab) {
        // a mod's tab may have the name of one of the game's
        var game = tab.getTabIndex() > CreativeTabs.INVENTORY.getTabIndex() ? null : switch (tab.getTabLabel()) {
            case "search" -> net.minecraft.world.item.CreativeModeTabs.SEARCH;
            case "inventory" -> net.minecraft.world.item.CreativeModeTabs.INVENTORY;
            case "hotbar" -> net.minecraft.world.item.CreativeModeTabs.HOTBAR;
            default -> CreativeTabBridge1122.vanillaKey(tab.getTabLabel());
        };
        if (game != null) return BuiltInRegistries.CREATIVE_MODE_TAB.get(game);
        for (CreativeModeTab made : BuiltInRegistries.CREATIVE_MODE_TAB) {
            if (ModernScreens1122.legacyIndex(made) == tab.getTabIndex()) return made;
        }
        return null;
    }

    private static CreativeModeInventoryScreen screen(GuiContainerCreative gui) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        Screen open = mc == null ? null : mc.screen;
        return open instanceof CreativeModeInventoryScreen creative && ScreenEvents1122.standsFor(gui, creative) ? creative : null;
    }

    /** {@code setCurrentCreativeTab} of an object that stands for the game's screen: that one shows the tab. False when it stands for none, or has no such tab. */
    public static boolean select(GuiContainerCreative gui, CreativeTabs tab) {
        CreativeModeInventoryScreen screen = screen(gui);
        CreativeModeTab modern = screen == null ? null : modern(tab);
        if (modern == null) return false;
        CoremodSitesClientGui.selectCreativeTab(screen, modern);
        return true;
    }

    /** {@code keyTyped} of an object that stands for the game's screen. False when it stands for none. */
    public static boolean type(GuiContainerCreative gui, char typed, int key) {
        CreativeModeInventoryScreen screen = screen(gui);
        if (screen == null) return false;
        type(screen, () -> net.minecraft.client.Minecraft.getInstance().screen == screen, typed, key > 0 ? org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.toGlfw(key) : 0);
        return true;
    }

    /** 1.12.2's one call for a key and its character, as the key down, character and key up the game's screens hear; a key that closes the screen ends it. */
    static void type(net.minecraft.client.gui.components.events.GuiEventListener screen, java.util.function.BooleanSupplier open, char typed, int glfw) {
        if (glfw > 0) screen.keyPressed(glfw, 0, 0);
        if (open.getAsBoolean() && typed >= ' ') screen.charTyped(typed, 0);
        if (glfw > 0 && open.getAsBoolean()) screen.keyReleased(glfw, 0, 0);
    }
}
