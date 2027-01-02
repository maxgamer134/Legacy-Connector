package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.codechicken.nei.api.INEIGuiAdapter;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.Test;

class NeiDropsTest {
    @Test
    void onlyAHandlerWithItsOwnDragAndDropOffersTargets() {
        NeiBridge.registerGuiHandler(new INEIGuiAdapter() { // a mod that only keeps the panel off its tabs
            @Override
            public boolean hideItemPanelSlot(GuiContainer gui, int x, int y, int w, int h) {
                return false;
            }
        });
        assertFalse(NeiBridge.takesDrops());
        NeiBridge.registerGuiHandler(new INEIGuiAdapter() {
            @Override
            public boolean handleDragNDrop(GuiContainer gui, int mouseX, int mouseY, ItemStack dragged, int button) {
                return mouseX == 10;
            }
        });
        assertTrue(NeiBridge.takesDrops());
    }
}
