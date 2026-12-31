package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;

/** A mod's window that notes what is drawn when: its own drawing around the super call, its layers and its button. */
public class OrderGui1710 extends GuiContainer {
    public final List<String> drawn = new ArrayList<>();
    /** Where each part was told the pointer is. */
    public final List<String> pointers = new ArrayList<>();
    public boolean popup;

    @SuppressWarnings("unchecked")
    public OrderGui1710() {
        super(null);
        buttonList.add(new GuiButton(0, 0, 0, 20, 20, "?") {
            @Override
            public void drawButton(Minecraft mc, int mouseX, int mouseY) {
                drawn.add("button");
                pointers.add("button " + mouseX + "," + mouseY);
            }
        });
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawn.add("before");
        super.drawScreen(popup ? -1000 : mouseX, popup ? -1000 : mouseY, partialTicks);
        drawn.add("after");
    }

    @Override
    public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        drawn.add("background");
        pointers.add("background " + mouseX + "," + mouseY);
    }

    @Override
    public void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        drawn.add("foreground");
        pointers.add("foreground " + mouseX + "," + mouseY);
    }

    /** One that never calls the super method. */
    public static class Alone extends OrderGui1710 {
        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawn.add("alone");
        }
    }
}
