package legacyconnector.v1_7_10.net.minecraft.client.gui.inventory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * 1.0 to 1.2.5's creative inventory: one list of every stack, eight columns of it shown in nine rows, and the hotbar. The game's own screen is the modern one; mods
 * make the container for its {@link #itemList}. The original listed the game's blocks from a fixed table and then the items; here the list is that of the creative tabs,
 * one after the other, so it holds what the game and the mods offer today.
 */
public class ContainerCreative extends Container {
    private static final int COLUMNS = 8, ROWS = 9;
    /** The stacks in view, shared by all containers as in the original. */
    private static final InventoryBasic SHOWN = new InventoryBasic("tmp", true, COLUMNS * ROWS);
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            for (int i = 0; i < SHOWN.getSizeInventory(); i++) SHOWN.getStackInSlotOnClosing(i);
        });
    }

    public List itemList = new ArrayList();

    public ContainerCreative(EntityPlayer player) {
        Set<List<Object>> seen = new HashSet<>();
        for (CreativeTabs tab : CreativeTabs.creativeTabArray) {
            if (tab == null || tab == CreativeTabs.tabAllSearch || tab == CreativeTabs.tabInventory) continue;
            List<Object> listed = new ArrayList<>();
            try {
                tab.displayAllReleventItems(listed);
            } catch (RuntimeException | LinkageError e) {
                // a mod's item that cannot list itself: what the tab gave so far counts
            }
            for (Object o : listed) {
                if (!(o instanceof ItemStack stack) || stack.getItem() == null) continue;
                // an item may name several tabs
                if (seen.add(java.util.Arrays.asList(stack.getItem(), stack.getItemDamage(), stack.getTagCompound()))) itemList.add(stack);
            }
        }
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) addSlotToContainer(new Slot(SHOWN, row * COLUMNS + column, 8 + column * 18, 18 + row * 18));
        }
        var inventory = player == null ? null : player.inventory;
        if (inventory != null) for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(inventory, i, 8 + i * 18, 184));
        scrollTo(0.0F);
    }

    /** For a view of the game's creative menu ({@code CreativeContainer1710}): the list and the slots are that menu's. */
    protected ContainerCreative() {
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return true;
    }

    /** Shows the part of the list at the scroll bar's position (0 top, 1 end). */
    public void scrollTo(float position) {
        int hidden = itemList.size() / COLUMNS - COLUMNS + 1; // the original counts one row too many here, so the end shows an empty one
        int first = Math.max(0, (int) (position * hidden + 0.5));
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            int at = first * COLUMNS + i;
            SHOWN.setInventorySlotContents(i, at < itemList.size() ? (ItemStack) itemList.get(at) : null);
        }
    }

    /** The original does nothing here: a click never moves on to another slot. */
    @Override
    public void retrySlotClick(int slotId, int mouseButton, boolean shift, EntityPlayer player) {
    }
}
