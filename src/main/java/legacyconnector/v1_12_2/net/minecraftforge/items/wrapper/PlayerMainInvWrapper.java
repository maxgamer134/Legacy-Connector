package legacyconnector.v1_12_2.net.minecraftforge.items.wrapper;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** Forge: the 36 main slots of a player's inventory (hotbar first) as an item handler. */
public class PlayerMainInvWrapper extends RangedWrapper {
    private final InventoryPlayer inventoryPlayer;

    public PlayerMainInvWrapper(InventoryPlayer inv) {
        super(new InvWrapper(inv), 0, 36);
        this.inventoryPlayer = inv;
    }

    /** What goes in is animated on the client; on the server the open container tells its listeners at once. */
    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack rest = super.insertItem(slot, stack, simulate);
        EntityPlayer player = inventoryPlayer.player;
        if (player == null || rest.getCount() == stack.getCount()) return rest;
        ItemStack inSlot = getStackInSlot(slot);
        if (inSlot.isEmpty()) return rest;
        var world = Entity.mcc$get$world(player);
        if (world != null && world.isRemote) {
            inSlot.setAnimationsToGo(5);
        } else if (player instanceof EntityPlayerMP) {
            var open = EntityPlayer.mcc$get$openContainer(player);
            if (open != null) open.detectAndSendChanges();
        }
        return rest;
    }

    public InventoryPlayer getInventoryPlayer() {
        return inventoryPlayer;
    }
}
