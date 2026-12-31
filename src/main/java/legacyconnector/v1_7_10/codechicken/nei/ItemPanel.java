package legacyconnector.v1_7_10.codechicken.nei;

import legacyconnector.v1_7_10.codechicken.lib.vec.Rectangle4i;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;

/**
 * NEI's item list panel. The recipe viewer's list is shown instead: a position is over the panel when it is over that list. The viewers do not say
 * where their cells are, only which item is under the mouse.
 */
public class ItemPanel extends Widget {
    public static class ItemPanelSlot {
        public ItemStack item;
        public int slotIndex;

        public ItemPanelSlot(ItemStack item, int slotIndex) {
            this.item = item;
            this.slotIndex = slotIndex;
        }
    }

    /** The items the panel lists (all of them: the viewer filters its own list). */
    public static java.util.ArrayList<ItemStack> items = new java.util.ArrayList<>();

    public ItemStack draggedStack;
    /** NEI's private count of the slots of a page; mods read it by reflection before they go through the slots. */
    private int itemsPerPage = 0;

    /** Over the viewer's list, and not where a GUI handler hides the panel ({@code hideItemPanelSlot}). */
    @Override
    public boolean contains(int px, int py) {
        if (NeiBridge.hidesPanel(NEIClientUtils.getGuiContainer(), px, py, 1, 1)) return false;
        var viewer = NeiBridge.viewer;
        return viewer == null ? super.contains(px, py) : viewer.overList(px, py);
    }

    /** The viewer's item at the position; its number is the place in {@link #items}, -1 for one that is not in it. */
    public ItemPanelSlot getSlotMouseOver(int mousex, int mousey) {
        var viewer = NeiBridge.viewer;
        if (viewer == null || !contains(mousex, mousey)) return null;
        var shown = viewer.listItem(mousex, mousey);
        if (shown == null || shown.isEmpty()) return null;
        ItemStack stack = ItemStack.mcc$wrap(shown.copy());
        for (int i = 0; i < items.size(); i++) {
            ItemStack listed = items.get(i);
            if (listed != null && net.minecraft.world.item.ItemStack.isSameItemSameComponents(listed.mcc$modern(), shown)) return new ItemPanelSlot(stack, i);
        }
        return new ItemPanelSlot(stack, -1);
    }

    /** An empty rectangle for every index: there are {@link #itemsPerPage} = 0 slots (NEI divided by its zero columns then). */
    public Rectangle4i getSlotRect(int slotIndex) {
        return new Rectangle4i(0, 0, 0, 0);
    }

    public ItemsGrid getGrid() {
        return GRID;
    }

    private static final ItemsGrid<Object, Object> GRID = new ItemsGrid<>();

    public int getPage() {
        return 0;
    }
}
