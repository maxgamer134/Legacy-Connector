package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;

/**
 * 1.12.2's shulker box: 27 slots kept when it is broken (saved into the dropped item), and its lid animation. A shulker box of the game
 * is seen through a view over its slots and animation.
 */
public class TileEntityShulkerBox extends TileEntityLockableLoot implements org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable,
        legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory, legacyconnector.v1_12_2.net.minecraft.util.ITickable {
    private static final int[] SLOTS = java.util.stream.IntStream.range(0, 27).toArray();

    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
    private boolean hasBeenCleared;
    private int openCount;
    private AnimationStatus animationStatus = AnimationStatus.CLOSED;
    private float progress;
    private float progressOld;
    private boolean destroyedByCreativePlayer;
    private net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity mcc$box;

    public TileEntityShulkerBox() {
        this.mcc$box = null;
    }

    private legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor mcc$color;

    /** 1.12 coloured constructor (a null colour is the uncoloured box). */
    public TileEntityShulkerBox(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor colorIn) {
        this.mcc$box = null;
        this.mcc$color = colorIn;
    }

    /** A view of a game shulker box. */
    public TileEntityShulkerBox(net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity box) {
        this.mcc$box = box;
        this.items = new org.kylebeep.legacyconnector.v1_12_2.bridge.ModernStackList1122(box);
        mcc$refresh();
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity box)) return;
        mcc$box = box;
        items = new org.kylebeep.legacyconnector.v1_12_2.bridge.ModernStackList1122(box);
        mcc$refresh();
    }

    @Override
    public void mcc$refresh() {
        if (mcc$box == null) return;
        animationStatus = AnimationStatus.valueOf(mcc$box.getAnimationStatus().name());
        progressOld = progress;
        progress = mcc$box.getProgress(1.0F);
    }

    /** Moves the lid, and whoever stands in its way. The game moves the lid of its own box. */
    @Override
    public void update() {
        if (mcc$box != null) return;
        updateAnimation();
        if (animationStatus == AnimationStatus.OPENING || animationStatus == AnimationStatus.CLOSING) moveCollidedEntities();
    }

    protected void updateAnimation() {
        progressOld = progress;
        switch (animationStatus) {
            case CLOSED -> progress = 0.0F;
            case OPENING -> {
                progress += 0.1F;
                if (progress >= 1.0F) {
                    moveCollidedEntities();
                    animationStatus = AnimationStatus.OPENED;
                    progress = 1.0F;
                }
            }
            case CLOSING -> {
                progress -= 0.1F;
                if (progress <= 0.0F) {
                    animationStatus = AnimationStatus.CLOSED;
                    progress = 0.0F;
                }
            }
            case OPENED -> progress = 1.0F;
        }
    }

    private void moveCollidedEntities() {
        if (world == null) return;
        var state = world.getBlockState(getPos());
        if (!(state.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox)) return;
        legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing = state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox.FACING);
        var back = facing.getOpposite();
        var lid = getBoundingBox(facing).contract(back.getXOffset(), back.getYOffset(), back.getZOffset()).offset(pos); // what the lid reaches beyond the block
        boolean positive = facing.getAxisDirection() == legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.AxisDirection.POSITIVE;
        for (Object found : world.getEntitiesWithinAABBExcludingEntity(null, lid)) {
            var entity = (legacyconnector.v1_12_2.net.minecraft.entity.Entity) found;
            if (entity.getPushReaction() == legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.IGNORE) continue;
            var box = entity.getEntityBoundingBox();
            double way = 0.01D + switch (facing.getAxis()) {
                case X -> positive ? lid.maxX - box.minX : box.maxX - lid.minX;
                case Y -> positive ? lid.maxY - box.minY : box.maxY - lid.minY;
                case Z -> positive ? lid.maxZ - box.minZ : box.maxZ - lid.minZ;
            };
            entity.move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SHULKER_BOX, way * facing.getXOffset(), way * facing.getYOffset(), way * facing.getZOffset());
        }
    }

    /** The colour it was made with, else its block's. */
    public legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor getColor() {
        if (mcc$color == null) mcc$color = legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox.getColorFromBlock(getBlockType());
        return mcc$color;
    }

    @Override
    public int getSizeInventory() {
        return items.size();
    }

    @Override
    public int getInventoryStackLimit() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.stackLimit(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.LIMIT_SHULKER_BOX, 64); // coremod hook site (no-op unless listed)
    }

    @Override
    public String getName() {
        return hasCustomName() ? customName : "container.shulkerBox";
    }

    public AnimationStatus getAnimationStatus() {
        return animationStatus;
    }

    /** The box the open lid reaches (1.12.2: the full cube stretched by half the progress towards the facing). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getBoundingBox(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        legacyconnector.v1_12_2.net.minecraft.util.EnumFacing f = state != null && state.getPropertyKeys().contains(legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox.FACING)
                ? state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox.FACING) : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
        return getBoundingBox(f);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getBoundingBox(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        float half = 0.5F * getProgress(1.0F);
        return legacyconnector.v1_12_2.net.minecraft.block.Block.FULL_BLOCK_AABB.expand(half * facing.getXOffset(), half * facing.getYOffset(), half * facing.getZOffset());
    }

    @Override
    public int[] getSlotsForFace(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side) {
        return SLOTS.clone();
    }

    @Override
    public boolean canInsertItem(int index, ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
        return !(legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromItem(stack.getItem()) instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox);
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
        return true;
    }

    public float getProgress(float p_190585_1_) {
        return progressOld + (progress - progressOld) * p_190585_1_;
    }

    @Override
    public boolean receiveClientEvent(int id, int type) {
        if (id == 1) {
            openCount = type;
            if (type == 0) animationStatus = AnimationStatus.CLOSING;
            if (type == 1) animationStatus = AnimationStatus.OPENING;
            return true;
        }
        return super.receiveClientEvent(id, type);
    }

    @Override
    public void openInventory(EntityPlayer player) {
        if (player == null || player.isSpectator()) return;
        if (mcc$box != null) {
            if (player.mcc$entity instanceof net.minecraft.world.entity.player.Player p) mcc$box.startOpen(p);
            return;
        }
        if (openCount < 0) openCount = 0;
        ++openCount;
        world.addBlockEvent(pos, getBlockType(), 1, openCount);
    }

    @Override
    public void closeInventory(EntityPlayer player) {
        if (player == null || player.isSpectator()) return;
        if (mcc$box != null) {
            if (player.mcc$entity instanceof net.minecraft.world.entity.player.Player p) mcc$box.stopOpen(p);
            return;
        }
        --openCount;
        world.addBlockEvent(pos, getBlockType(), 1, openCount);
    }

    @Override
    public String getGuiID() {
        return "minecraft:shulker_box";
    }

    @Override
    public Container createContainer(InventoryPlayer playerInventory, EntityPlayer playerIn) {
        return new legacyconnector.v1_12_2.net.minecraft.inventory.ContainerShulkerBox(playerInventory, this, playerIn);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        loadFromNbt(compound);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        return saveToNbt(compound);
    }

    public void loadFromNbt(NBTTagCompound compound) {
        if (mcc$box == null) items = NonNullList.withSize(getSizeInventory(), ItemStack.EMPTY);
        if (!checkLootAndRead(compound) && compound.hasKey("Items", 9)) ItemStackHelper.loadAllItems(compound, items);
        if (compound.hasKey("CustomName", 8)) customName = compound.getString("CustomName");
    }

    /** The contents as saved into the dropped box (empty slots left out). */
    public NBTTagCompound saveToNbt(NBTTagCompound compound) {
        if (!checkLootAndWrite(compound)) ItemStackHelper.saveAllItems(compound, items, false);
        if (hasCustomName()) compound.setString("CustomName", customName);
        if (!compound.hasKey("Lock") && isLocked()) compound.setString("Lock", "");
        return compound;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack s : items) if (!s.isEmpty()) return false;
        return true;
    }

    public boolean isCleared() {
        return hasBeenCleared;
    }

    public void setDestroyedByCreativePlayer(boolean p_190579_1_) {
        destroyedByCreativePlayer = p_190579_1_;
    }

    /** Whether breaking it drops the box (not when a creative player broke an empty one). */
    public boolean shouldDrop() {
        return !isDestroyedByCreativePlayer() || !isEmpty() || hasCustomName() || lootTable != null;
    }

    public boolean isDestroyedByCreativePlayer() {
        return destroyedByCreativePlayer;
    }

    @Override
    public void clear() {
        hasBeenCleared = true;
        super.clear();
    }

    public enum AnimationStatus {
        CLOSED,
        OPENING,
        OPENED,
        CLOSING
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 10, getUpdateTag());
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 10;
    }
}
