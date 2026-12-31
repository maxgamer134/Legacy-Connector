package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;

/** A mod's window that notes the slot clicks it sends and presses its own mouse methods. */
public class ClickedGui1710 extends GuiContainer {
    public final List<String> sent = new ArrayList<>();
    public final List<String> drawn = new ArrayList<>();

    public ClickedGui1710() {
        super(new Box());
        xSize = 100;
        ySize = 100;
    }

    public static class Box extends Container {
        public final InventoryBasic inside = new InventoryBasic("box", false, 3);

        public Box() {
            for (int i = 0; i < 3; i++) addSlotToContainer(new Slot(inside, i, 8 + 18 * i, 18));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    /** A slot without light and tooltip. */
    public static class DarkSlot extends Slot {
        public boolean dark = true;

        public DarkSlot(InventoryBasic inventory, int index) {
            super(inventory, index, 0, 0);
        }

        @Override
        public boolean canBeHovered() {
            return !dark;
        }
    }

    public void press(int slot, int button) {
        mouseClicked(16 + 18 * slot, 26, button);
    }

    public void drag(int slot, int button) {
        mouseClickMove(16 + 18 * slot, 26, button, 10L);
    }

    public void release(int slot, int button) {
        mouseMovedOrUp(16 + 18 * slot, 26, button);
    }

    @Override
    public void handleMouseClick(Slot slot, int id, int button, int mode) {
        sent.add((slot == null ? id : slot.slotNumber) + " " + button + " " + mode);
    }

    @Override
    public void drawGradientRect(int x1, int y1, int x2, int y2, int top, int bottom) {
        drawn.add("gradient " + x1 + " " + y1 + " " + x2 + " " + y2 + " " + Integer.toHexString(top));
    }

    @Override
    public void drawDefaultBackground() {
        drawn.add("background");
    }

    @Override
    public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}
}
