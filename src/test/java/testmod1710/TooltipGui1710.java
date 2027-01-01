package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** A mod's window that draws its tooltip and its pictures itself. */
public class TooltipGui1710 extends GuiContainer {
    public final List<String> asked = new ArrayList<>();

    public TooltipGui1710() {
        super(new ClickedGui1710.Box());
    }

    @Override
    public void renderToolTip(ItemStack stack, int x, int y) {
        asked.add("tip " + ItemStack.mcc$get$stackSize(stack) + " " + x + " " + y);
    }

    @Override
    public void drawTexturedModelRectFromIcon(int x, int y, IIcon icon, int width, int height) {
        asked.add("picture " + x + " " + y + " " + width + " " + height + " at " + zLevel);
    }

    @Override
    public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}
}
