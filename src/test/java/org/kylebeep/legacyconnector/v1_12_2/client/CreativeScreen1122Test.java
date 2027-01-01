package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The tabs and keys of 1.12.2's creative screen on the game's own. */
class CreativeScreen1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    private static CreativeModeTab tab(ResourceKey<CreativeModeTab> key) {
        return BuiltInRegistries.CREATIVE_MODE_TAB.get(key);
    }

    @Test
    void theGamesTabsHaveTheirOldNumbersAndBack() {
        assertSame(tab(CreativeModeTabs.SEARCH), CreativeScreen1122.modern(CreativeTabs.SEARCH));
        assertSame(tab(CreativeModeTabs.INVENTORY), CreativeScreen1122.modern(CreativeTabs.INVENTORY));
        assertSame(tab(CreativeModeTabs.HOTBAR), CreativeScreen1122.modern(CreativeTabs.HOTBAR));
        assertSame(tab(CreativeModeTabs.FUNCTIONAL_BLOCKS), CreativeScreen1122.modern(CreativeTabs.DECORATIONS));
        for (CreativeTabs old : List.of(CreativeTabs.BUILDING_BLOCKS, CreativeTabs.DECORATIONS, CreativeTabs.REDSTONE, CreativeTabs.HOTBAR, CreativeTabs.SEARCH,
                CreativeTabs.MISC, CreativeTabs.FOOD, CreativeTabs.TOOLS, CreativeTabs.COMBAT, CreativeTabs.INVENTORY)) {
            assertEquals(old.getTabIndex(), ModernScreens1122.legacyIndex(CreativeScreen1122.modern(old)), old.getTabLabel());
        }
        assertEquals(null, CreativeScreen1122.modern(new CreativeTabs("tools")), "a mod's tab with the name of the game's");
    }

    @Test
    void oneOldKeyCallIsKeyDownCharacterAndKeyUp() {
        List<String> heard = new ArrayList<>();
        boolean[] open = {true};
        GuiEventListener screen = new GuiEventListener() {
            @Override public boolean keyPressed(int key, int scan, int mods) {
                heard.add("down " + key);
                if (key == 256) open[0] = false;
                return true;
            }
            @Override public boolean charTyped(char c, int mods) { return heard.add("" + c); }
            @Override public boolean keyReleased(int key, int scan, int mods) { return heard.add("up " + key); }
            @Override public void setFocused(boolean focused) {}
            @Override public boolean isFocused() { return false; }
        };
        CreativeScreen1122.type(screen, () -> open[0], 'd', 68);
        CreativeScreen1122.type(screen, () -> open[0], 'q', 0);
        CreativeScreen1122.type(screen, () -> open[0], '\b', 259);
        CreativeScreen1122.type(screen, () -> open[0], (char) 27, 256);
        assertEquals(List.of("down 68", "d", "up 68", "q", "down 259", "up 259", "down 256"), heard);
        assertFalse(open[0]);
    }
}
