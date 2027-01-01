package testentries;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ClickResult1165;

/** A menu of two slots; a shift click moves from the first into the second. */
public class OldChest1165 extends AbstractContainerMenu {
    public final SimpleContainer items = new SimpleContainer(2);

    public OldChest1165() {
        super(null, 0);
        addSlot(new Slot(items, 0, 0, 0));
        addSlot(new Slot(items, 1, 0, 0));
    }

    /** What the menu's own click makes of the game's answer. */
    public ItemStack answer(ItemStack game) {
        return own != null ? own : game;
    }

    public ItemStack own;

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        ItemStack moved = items.getItem(slot);
        if (slot != 0 || moved.isEmpty()) return ItemStack.EMPTY;
        items.setItem(1, moved.copy());
        items.setItem(0, ItemStack.EMPTY);
        ClickResult1165.quickMoved(items.getItem(1)); // the game's loop, through the layer's mixin
        return items.getItem(1);
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
