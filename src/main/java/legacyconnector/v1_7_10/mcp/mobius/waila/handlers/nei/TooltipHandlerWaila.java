package legacyconnector.v1_7_10.mcp.mobius.waila.handlers.nei;

import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.guihook.IContainerTooltipHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * Waila's tooltip handler, which wrote the name of an item's mod under it. Jade does that for every item, so this one adds nothing; mods extend it to
 * name the mod of what an item stands for (a fluid).
 */
public class TooltipHandlerWaila implements IContainerTooltipHandler {
    @Override
    public List<String> handleTooltip(GuiContainer gui, int mousex, int mousey, List<String> currenttip) {
        return currenttip;
    }

    @Override
    public List<String> handleItemDisplayName(GuiContainer gui, ItemStack itemstack, List<String> currenttip) {
        return currenttip;
    }

    @Override
    public List<String> handleItemTooltip(GuiContainer gui, ItemStack itemstack, int mousex, int mousey, List<String> currenttip) {
        return currenttip;
    }
}
