package legacyconnector.v1_7_10.codechicken.nei.guihook;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * Adds lines to tooltips in container GUIs. Every method returns the tooltip unchanged by default, as in later NEI (GTNH): handlers built
 * against it implement only the ones they need.
 */
public interface IContainerTooltipHandler {
    default List<String> handleTooltip(GuiContainer gui, int mousex, int mousey, List<String> currenttip) {
        return currenttip;
    }

    default List<String> handleItemDisplayName(GuiContainer gui, ItemStack itemstack, List<String> currenttip) {
        return currenttip;
    }

    default List<String> handleItemTooltip(GuiContainer gui, ItemStack itemstack, int mousex, int mousey, List<String> currenttip) {
        return currenttip;
    }
}
