package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import net.minecraft.world.Container;

/** Legacy view of any modern block entity that is a {@link Container} (furnaces, hoppers, barrels, modern mods). */
public class VanillaInventoryTile extends TileEntity implements IInventory {
    private Container inv;

    public VanillaInventoryTile(Container inv) {
        this.inv = inv;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof Container container)) return;
        inv = container;
    }

    @Override
    public void writeToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (inv instanceof net.minecraft.world.level.block.entity.BlockEntity be) org.kylebeep.legacyconnector.core.MovedBlockEntities.write(be, tag.mcc$modern());
        ViewItems1710.write(this, tag);
    }

    @Override
    public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (inv instanceof net.minecraft.world.level.block.entity.BlockEntity be) org.kylebeep.legacyconnector.core.MovedBlockEntities.readItems(be, inv, tag.mcc$modern());
        ViewItems1710.read(this, inv, tag);
    }

    @Override
    public int getSizeInventory() {
        return org.kylebeep.legacyconnector.core.inventory.Slotless.slots(inv);
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return ItemStack.mcc$wrap(inv.getItem(slot));
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        return ItemStack.mcc$take(inv, slot, amount);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return ItemStack.mcc$wrap(inv.removeItemNoUpdate(slot));
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        var modern = ItemStack.mcc$toModern(stack);
        org.kylebeep.legacyconnector.core.BlockEntitiesInGeneration.slot(inv, slot, modern);
        org.kylebeep.legacyconnector.core.FreeBrew.fed(inv, slot, modern); // every mod on this shim is from before 1.9
    }

    @Override
    public String getInventoryName() {
        String name = org.kylebeep.legacyconnector.core.TileNames.get(inv);
        return name != null ? name : "container.inventory";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return org.kylebeep.legacyconnector.core.TileNames.get(inv) != null;
    }

    @Override
    public int getInventoryStackLimit() {
        // 99 is the modern default ("whatever the item allows"); legacy code reads it as the stack size it may make, which was 64
        int max = inv.getMaxStackSize();
        return max == net.minecraft.world.item.Item.ABSOLUTE_MAX_STACK_SIZE ? 64 : max;
    }

    @Override
    public void markDirty() {
        if (inv instanceof net.minecraft.world.level.block.entity.BlockEntity entity) {
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(entity);
            return;
        }
        inv.setChanged();
        super.markDirty(); // slots of a mod's own tile entity, which nothing else tells the chunk and the comparators about
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return inv.stillValid(player.mcc$player());
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return inv.canPlaceItem(slot, ItemStack.mcc$toModern(stack));
    }
}
