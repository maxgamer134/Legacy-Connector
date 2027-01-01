package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.forestry.api.core.ForestryAPI;
import legacyconnector.v1_7_10.forestry.api.core.IErrorLogic;
import legacyconnector.v1_7_10.forestry.api.core.IErrorLogicSource;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import org.kylebeep.legacyconnector.compat.forestry.housing.Errors;

/** What Forestry 4's {@code TileForestry} and {@code TileBase} did for the machines Forestry CE no longer has. */
public abstract class MachineTile extends TileEntity implements ISidedInventory, IErrorLogicSource {
    private static final ForgeDirection[] YAW = {ForgeDirection.NORTH, ForgeDirection.EAST, ForgeDirection.SOUTH, ForgeDirection.WEST};

    private final String itemsName;
    final ItemStack[] slots;
    private final int[] all;
    private final IErrorLogic errors = new Errors.LegacyLogic();
    private ForgeDirection orientation = ForgeDirection.WEST;
    /** Who placed it and who may use it. */
    final MachineAccess access = new MachineAccess();
    private int ticks;
    private boolean tell;

    MachineTile(String itemsName, int size) {
        this.itemsName = itemsName;
        slots = new ItemStack[size];
        all = new int[size];
        for (int i = 0; i < size; i++) all[i] = i;
    }

    /** The name of its block in the language files. */
    abstract String title();

    abstract void serverTick();

    void clientTick() {}

    /** Whether the slot takes the item, by hand or from a pipe. */
    abstract boolean accepts(int slot, ItemStack stack);

    boolean gives(int slot) {
        return false;
    }

    /** What the window shows, sent while it is open. */
    abstract int[] shown();

    abstract void show(int what, int value);

    @Override
    public final void updateEntity() {
        ticks++;
        if (worldObj.isRemote) {
            clientTick();
            return;
        }
        serverTick();
        if (tell) {
            tell = false;
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    final boolean every(int interval) {
        return ticks % interval == 0;
    }

    /** The players near it are told with the next tick. */
    final void tell() {
        tell = true;
    }

    final boolean redstone() {
        return worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
    }

    /** Sets or clears one of Forestry's error states; returns {@code bad}. */
    final boolean error(boolean bad, String state) {
        var known = ForestryAPI.errorStateRegistry == null ? null : ForestryAPI.errorStateRegistry.getErrorState("Forestry:" + state);
        if (known != null) errors.setCondition(bad, known);
        return bad;
    }

    @Override
    public final IErrorLogic getErrorLogic() {
        return errors;
    }

    public final ForgeDirection getOrientation() {
        return orientation;
    }

    final void setOrientation(ForgeDirection to) {
        if (to == orientation || to == null) return;
        orientation = to;
        tell();
        if (worldObj == null) return;
        worldObj.notifyBlocksOfNeighborChange(xCoord, yCoord, zCoord, getBlockType());
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
    }

    /** The owner's click on the lock; pipes beside it look again when it opens to them or closes. */
    final void switchAccess(EntityPlayer player) {
        boolean pipes = access.allowsPipes();
        if (!access.change(player.getGameProfile())) return;
        tell();
        markDirty();
        if (pipes != access.allowsPipes()) worldObj.notifyBlocksOfNeighborChange(xCoord, yCoord, zCoord, getBlockType());
    }

    void placed(EntityPlayer player, int side) {
        faceBy(player);
    }

    final void faceBy(EntityPlayer player) {
        setOrientation(YAW[(int) Math.floor(EntityPlayer.mcc$get$rotationYaw(player) * 4.0F / 360.0F + 0.5) & 3]);
    }

    /** A wrench. */
    boolean turn(ForgeDirection axis) {
        if (axis != ForgeDirection.DOWN && axis != ForgeDirection.UP) return false;
        setOrientation(orientation.getRotation(axis));
        return true;
    }

    /** What falls out when it is broken. */
    java.util.List<ItemStack> contents() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (ItemStack stack : slots) if (stack != null) out.add(stack);
        return out;
    }

    // ---- saved as Forestry 4 saved it ----

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        Parts.readItems(tag, itemsName, slots);
        orientation = tag.hasKey("Orientation") ? ForgeDirection.getOrientation(tag.getInteger("Orientation")) : ForgeDirection.WEST;
        access.read(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        Parts.writeItems(tag, itemsName, slots);
        tag.setInteger("Orientation", orientation.ordinal());
        access.write(tag);
    }

    /** What the client has to know to draw it. */
    void writeLook(NBTTagCompound tag) {
        tag.setByte("o", (byte) orientation.ordinal());
        access.write(tag);
    }

    void readLook(NBTTagCompound tag) {
        orientation = ForgeDirection.getOrientation(tag.getByte("o"));
        access.read(tag);
    }

    @Override
    public final Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeLook(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, tag);
    }

    @Override
    public final void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        readLook(packet.getNbtCompound());
        if (worldObj != null) worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
    }

    // ---- inventory ----

    @Override
    public final int getSizeInventory() {
        return slots.length;
    }

    @Override
    public final ItemStack getStackInSlot(int slot) {
        return slots[slot];
    }

    @Override
    public final ItemStack decrStackSize(int slot, int amount) {
        ItemStack there = slots[slot];
        if (there == null) return null;
        ItemStack out;
        if (Containers.size(there) <= amount) {
            out = there;
            slots[slot] = null;
        } else {
            out = there.splitStack(amount);
            if (Containers.size(there) == 0) slots[slot] = null;
        }
        markDirty();
        return out;
    }

    @Override
    public final ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack there = slots[slot];
        slots[slot] = null;
        return there;
    }

    @Override
    public final void setInventorySlotContents(int slot, ItemStack stack) {
        slots[slot] = stack;
        if (Containers.size(stack) > getInventoryStackLimit()) ItemStack.mcc$set$stackSize(stack, getInventoryStackLimit());
        markDirty();
    }

    @Override
    public final String getInventoryName() {
        return title();
    }

    @Override
    public final boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public final int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public final boolean isUseableByPlayer(EntityPlayer player) {
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this && player.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64.0;
    }

    @Override
    public final void openInventory() {}

    @Override
    public final void closeInventory() {}

    @Override
    public final boolean isItemValidForSlot(int slot, ItemStack stack) {
        return access.allowsPipes() && takes(slot, stack);
    }

    /** By hand, whoever may reach into it. */
    final boolean takes(int slot, ItemStack stack) {
        return stack != null && slot >= 0 && slot < slots.length && accepts(slot, stack);
    }

    @Override
    public final int[] getAccessibleSlotsFromSide(int side) {
        return access.allowsPipes() ? all.clone() : new int[0];
    }

    @Override
    public final boolean canInsertItem(int slot, ItemStack stack, int side) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public final boolean canExtractItem(int slot, ItemStack stack, int side) {
        return access.allowsPipes() && gives(slot);
    }
}
