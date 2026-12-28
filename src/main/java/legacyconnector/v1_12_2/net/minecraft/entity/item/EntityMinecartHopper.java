package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 hopper minecart (5 slots). */
public class EntityMinecartHopper extends EntityMinecartContainer implements legacyconnector.v1_12_2.net.minecraft.tileentity.IHopper {
    /** Whether it moves items; the name is the original's. */
    private boolean isBlocked = true;
    private int transferTicker = -1;
    private legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos lastPosition = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN;

    public EntityMinecartHopper(World world) {
        super(world);
    }

    public EntityMinecartHopper(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    protected EntityMinecartHopper(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getDefaultDisplayTile() {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.HOPPER.getDefaultState();
    }

    @Override
    public int getDefaultDisplayTileOffset() {
        return 1;
    }

    @Override
    public Type getType() {
        return Type.HOPPER;
    }

    @Override
    public int getSizeInventory() {
        return 5;
    }

    private net.minecraft.world.entity.vehicle.minecart.MinecartHopper mcc$hopper() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.vehicle.minecart.MinecartHopper h ? h : null;
    }

    /** Whether it moves items: true unless a powered activator rail stopped it. */
    public boolean getBlocked() {
        var h = mcc$hopper();
        return h != null ? h.isEnabled() : isBlocked;
    }

    public void setBlocked(boolean enabled) {
        var h = mcc$hopper();
        if (h != null) h.setEnabled(enabled);
        else isBlocked = enabled;
    }

    @Override
    public void onActivatorRailPass(int x, int y, int z, boolean receivingPower) {
        if (!receivingPower != getBlocked()) setBlocked(!receivingPower);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$hopper() != null || mcc$get$world(this) == null || mcc$get$world(this).isRemote || !isEntityAlive() || !getBlocked()) return;
        // lastPosition is never written, there as here: the wait only counts for a cart in the block at 0, 0, 0
        if (new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this).equals(lastPosition)) --transferTicker;
        else setTransferTicker(0);
        if (canTransfer()) return;
        setTransferTicker(0);
        if (captureDroppedItems()) {
            setTransferTicker(4);
            markDirty();
        }
    }

    /** Takes from the container above, else from the items lying around the cart. */
    public boolean captureDroppedItems() {
        if (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper.pullItems(this)) return true;
        var items = mcc$get$world(this).getEntitiesWithinAABB(EntityItem.class, getEntityBoundingBox().grow(0.25D, 0.0D, 0.25D), legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.IS_ALIVE);
        if (!items.isEmpty()) legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper.putDropInInventoryAllSlots(null, this, (EntityItem) items.get(0));
        return false;
    }

    public void setTransferTicker(int ticks) {
        transferTicker = ticks;
    }

    /** Whether it still waits, whatever the name says. */
    public boolean canTransfer() {
        return transferTicker > 0;
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$hopper() != null && mcc$ownTag(tag)) return;
        tag.setInteger("TransferCooldown", transferTicker);
        tag.setBoolean("Enabled", getBlocked());
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$hopper() != null && mcc$ownTag(tag)) return;
        transferTicker = tag.getInteger("TransferCooldown");
        setBlocked(!tag.hasKey("Enabled") || tag.getBoolean("Enabled"));
    }

    @Override
    public World getWorld() {
        return mcc$get$world(this);
    }

    @Override
    public double getXPos() {
        return mcc$get$posX(this);
    }

    @Override
    public double getYPos() {
        return mcc$get$posY(this) + 0.5D;
    }

    @Override
    public double getZPos() {
        return mcc$get$posZ(this);
    }

    @Override
    public String getGuiID() {
        return "minecraft:hopper";
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.inventory.Container createContainer(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer playerInventory,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn) {
        return new legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHopper(playerInventory, this, playerIn);
    }
}
