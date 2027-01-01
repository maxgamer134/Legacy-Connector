package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBrewingStand;
import legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryHelper;
import legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.SidedInvWrapper;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

/**
 * 1.12.2's brewing stand: three bottles, the ingredient, the blaze powder, and 400 ticks for a brew by {@link BrewingRecipeRegistry}. Mods' stands extend
 * it; a stand of the game is seen through a view over the modern block entity (its slots, its brewing time and its fuel).
 */
public class TileEntityBrewingStand extends TileEntityLockable implements ITickable, ISidedInventory {
    private static final int[] SLOTS_FOR_UP = {3};
    private static final int[] SLOTS_FOR_DOWN = {0, 1, 2, 3};
    private static final int[] OUTPUT_SLOTS = {0, 1, 2, 4};
    private NonNullList<ItemStack> brewingItemStacks = NonNullList.withSize(5, ItemStack.EMPTY);
    private int brewTime;
    private boolean[] filledSlots;
    private int fuel;
    private Item ingredientID;
    private String customName;
    private BrewingStandBlockEntity mcc$stand;
    private net.minecraft.world.inventory.ContainerData mcc$data;
    IItemHandler handlerInput = new SidedInvWrapper(this, EnumFacing.UP);
    IItemHandler handlerOutput = new SidedInvWrapper(this, EnumFacing.DOWN);
    IItemHandler handlerSides = new SidedInvWrapper(this, EnumFacing.NORTH);

    public TileEntityBrewingStand() {
        this.mcc$stand = null;
    }

    /** A view of a game brewing stand. */
    public TileEntityBrewingStand(BrewingStandBlockEntity stand) {
        mcc$stand(stand);
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof BrewingStandBlockEntity stand)) return;
        mcc$stand(stand);
    }

    private void mcc$stand(BrewingStandBlockEntity stand) {
        this.mcc$stand = stand;
        this.brewingItemStacks = new org.kylebeep.legacyconnector.v1_12_2.bridge.ModernStackList1122(stand);
        try {
            var f = BrewingStandBlockEntity.class.getDeclaredField("dataAccess");
            f.setAccessible(true);
            mcc$data = (net.minecraft.world.inventory.ContainerData) f.get(stand);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mcc$data = null;
        }
        mcc$refresh();
    }

    /** Copies a view's progress values from the modern stand. */
    public void mcc$refresh() {
        if (mcc$data == null) return;
        brewTime = mcc$data.get(0);
        fuel = mcc$data.get(1);
    }

    @Override
    public String getName() {
        if (mcc$stand != null && mcc$stand.hasCustomName()) return org.kylebeep.legacyconnector.core.LegacyText.of(mcc$stand.getCustomName());
        return hasCustomName() ? customName : "container.brewing";
    }

    @Override
    public boolean hasCustomName() {
        return mcc$stand != null && mcc$stand.hasCustomName() || customName != null && !customName.isEmpty();
    }

    /** The name the GUI shows; a view names the game's stand. */
    public void setName(String name) {
        this.customName = name;
        org.kylebeep.legacyconnector.core.TileNames.set(mcc$stand, name);
    }

    @Override
    public int getSizeInventory() {
        return brewingItemStacks.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack s : brewingItemStacks) if (!s.isEmpty()) return false;
        return true;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < brewingItemStacks.size() ? brewingItemStacks.get(index) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        return ItemStackHelper.getAndSplit(brewingItemStacks, index, count);
    }

    @Override
    public ItemStack removeStackFromSlot(int index) {
        return ItemStackHelper.getAndRemove(brewingItemStacks, index);
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index >= 0 && index < brewingItemStacks.size()) brewingItemStacks.set(index, stack == null ? ItemStack.EMPTY : stack);
    }

    @Override
    public void update() {
        if (mcc$stand != null) return; // the game ticks its own stands
        ItemStack powder = brewingItemStacks.get(4);
        if (fuel <= 0 && powder.getItem() == Items.BLAZE_POWDER) {
            fuel = 20;
            powder.shrink(1);
            markDirty();
        }
        ItemStack ingredient = brewingItemStacks.get(3);
        boolean can = canBrew();
        if (brewTime > 0) {
            brewTime--;
            if (brewTime == 0 && can) {
                brewPotions();
                markDirty();
            } else if (!can || ingredientID != ingredient.getItem()) {
                brewTime = 0;
                markDirty();
            }
        } else if (can && fuel > 0) {
            fuel--;
            brewTime = 400;
            ingredientID = ingredient.getItem();
            markDirty();
        }
        if (world != null && !world.isRemote) {
            boolean[] filled = createFilledSlotsArray();
            if (!java.util.Arrays.equals(filled, filledSlots)) filledSlots = filled;
            // the original then showed the bottles in the state of the game's own brewing stand block, which only the game's stand has
        }
    }

    /** Which of the three bottle places hold something: what the block shows. */
    public boolean[] createFilledSlotsArray() {
        boolean[] filled = new boolean[3];
        for (int i = 0; i < filled.length; i++) filled[i] = !brewingItemStacks.get(i).isEmpty();
        return filled;
    }

    private boolean canBrew() {
        return BrewingRecipeRegistry.canBrew(brewingItemStacks, brewingItemStacks.get(3), OUTPUT_SLOTS);
    }

    private void brewPotions() {
        if (legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onPotionAttemptBrew(brewingItemStacks)) return;
        ItemStack ingredient = brewingItemStacks.get(3);
        BrewingRecipeRegistry.brewPotions(brewingItemStacks, ingredient, OUTPUT_SLOTS);
        ingredient.shrink(1);
        if (ingredient.getItem().hasContainerItem(ingredient)) {
            ItemStack container = ingredient.getItem().getContainerItem(ingredient);
            if (ingredient.isEmpty()) ingredient = container;
            else InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), container);
        }
        brewingItemStacks.set(3, ingredient);
        world.playEvent(1035, pos, 0);
        legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onPotionBrewed(brewingItemStacks);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (mcc$stand == null) brewingItemStacks = NonNullList.withSize(getSizeInventory(), ItemStack.EMPTY);
        org.kylebeep.legacyconnector.v1_12_2.bridge.ModernStackList1122.load(compound, brewingItemStacks);
        if (mcc$stand == null || compound.hasKey("BrewTime")) setField(0, compound.getShort("BrewTime"));
        if (compound.hasKey("CustomName", 8)) setName(compound.getString("CustomName"));
        if (mcc$stand == null || compound.hasKey("Fuel")) setField(1, compound.getByte("Fuel"));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setShort("BrewTime", (short) getField(0));
        ItemStackHelper.saveAllItems(compound, brewingItemStacks);
        if (hasCustomName()) compound.setString("CustomName", getName());
        compound.setByte("Fuel", (byte) getField(1));
        return compound;
    }

    @Override
    public int getInventoryStackLimit() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b.brewingStandLimit(64); // coremod hook site (no-op unless listed)
    }

    @Override
    public boolean isUsableByPlayer(EntityPlayer player) {
        if (world == null || world.getTileEntity(pos) != this) return false;
        return player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory(EntityPlayer player) {
    }

    @Override
    public void closeInventory(EntityPlayer player) {
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        // the game's stand knows the recipes of today's mods too
        if (mcc$stand != null) return mcc$stand.canPlaceItem(index, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack));
        if (index == 3) return BrewingRecipeRegistry.isValidIngredient(stack);
        if (index == 4) return stack.getItem() == Items.BLAZE_POWDER;
        return BrewingRecipeRegistry.isValidInput(stack) && getStackInSlot(index).isEmpty();
    }

    @Override
    public int[] getSlotsForFace(EnumFacing side) {
        if (side == EnumFacing.UP) return SLOTS_FOR_UP;
        return side == EnumFacing.DOWN ? SLOTS_FOR_DOWN : OUTPUT_SLOTS;
    }

    @Override
    public boolean canInsertItem(int index, ItemStack itemStackIn, EnumFacing direction) {
        return isItemValidForSlot(index, itemStackIn);
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, EnumFacing direction) {
        return index != 3 || stack.getItem() == Items.GLASS_BOTTLE;
    }

    @Override
    public String getGuiID() {
        return "minecraft:brewing_stand";
    }

    @Override
    public Container createContainer(InventoryPlayer playerInventory, EntityPlayer playerIn) {
        return new ContainerBrewingStand(playerInventory, this);
    }

    @Override
    public int getField(int id) {
        if (mcc$data != null) return id == 0 || id == 1 ? mcc$data.get(id) : 0;
        return id == 0 ? brewTime : id == 1 ? fuel : 0;
    }

    @Override
    public void setField(int id, int value) {
        if (id == 0) brewTime = value;
        else if (id == 1) fuel = value;
        else return;
        if (mcc$data != null) mcc$data.set(id, value);
    }

    @Override
    public int getFieldCount() {
        return 2;
    }

    @Override
    public void clear() {
        for (int i = 0; i < brewingItemStacks.size(); i++) brewingItemStacks.set(i, ItemStack.EMPTY);
    }

    @Override
    public void markDirty() {
        if (mcc$stand != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$stand);
        else super.markDirty();
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return mcc$stand != null && mcc$modernCapability(capability, facing) != null || super.hasCapability(capability, facing);
    }

    /** What today's mods offer on the game's stand (items of a side, energy, a fluid), null for nothing. */
    private <T> T mcc$modernCapability(Capability<T> capability, EnumFacing facing) {
        T found = org.kylebeep.legacyconnector.v1_12_2.bridge.ModernEnergy1122.capability(mcc$stand, capability, facing);
        if (found == null) found = org.kylebeep.legacyconnector.v1_12_2.bridge.ModernItems1122.capability(mcc$stand, capability, facing);
        return found != null ? found : org.kylebeep.legacyconnector.v1_12_2.bridge.ModernFluids1122.capability(mcc$stand, capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        T modern = mcc$stand == null ? null : mcc$modernCapability(capability, facing);
        if (modern != null) return modern;
        if (facing != null && capability != null && capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            if (facing == EnumFacing.UP) return (T) handlerInput;
            return (T) (facing == EnumFacing.DOWN ? handlerOutput : handlerSides);
        }
        return super.getCapability(capability, facing);
    }
}
