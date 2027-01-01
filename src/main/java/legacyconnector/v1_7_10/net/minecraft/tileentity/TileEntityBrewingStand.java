package legacyconnector.v1_7_10.net.minecraft.tileentity;

import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInventoryTile;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps;

/** View of a vanilla brewing stand: its slots through the inventory view (sided like the modern stand), plus the brew time. */
public class TileEntityBrewingStand extends VanillaInventoryTile implements legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory {
    private net.minecraft.world.level.block.entity.BrewingStandBlockEntity mcc$stand;

    /** Own brew time when this is a mod's subclass (no vanilla stand behind it). */
    private int mcc$ownBrewTime;

    /** A mod's subclass (custom brewing stands): four slots of its own, no vanilla block entity behind it. */
    public TileEntityBrewingStand() {
        super(new net.minecraft.world.SimpleContainer(4));
        this.mcc$stand = null;
    }

    public TileEntityBrewingStand(net.minecraft.world.level.block.entity.BrewingStandBlockEntity stand) {
        super(stand);
        this.mcc$stand = stand;
    }

    /** A brewing stand gives the whole slot, however little is asked for. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.ItemStack decrStackSize(int slot, int amount) {
        if (slot < 0 || slot >= getSizeInventory()) return null;
        if (slot > 3) return super.decrStackSize(slot, amount); // the fuel, which 1.7.10 had not
        var taken = getStackInSlotOnClosing(slot);
        if (taken != null && mcc$stand != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$stand);
        return taken;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity stand)) return;
        mcc$stand = stand;
    }

    /** Ticks left of the brew (400 at the start, 0 when idle). */
    public int getBrewTime() {
        if (mcc$stand == null) return mcc$ownBrewTime;
        return VanillaOps.getInt(mcc$stand, net.minecraft.world.level.block.entity.BrewingStandBlockEntity.class, "brewTime", 0);
    }

    public void setBrewTime(int ticks) {
        if (mcc$stand == null) {
            mcc$ownBrewTime = ticks;
            return;
        }
        VanillaOps.setInt(mcc$stand, net.minecraft.world.level.block.entity.BrewingStandBlockEntity.class, "brewTime", ticks);
    }

    /** The SRG name of {@link #setBrewTime}. */
    public void func_145938_d(int ticks) {
        setBrewTime(ticks);
    }

    /** The potion value after the ingredient in {@code stack} is added to {@code meta}: unchanged when the item is no ingredient. */
    public int func_145936_c(int meta, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (stack == null) return meta;
        return stack.getItem().isPotionIngredient(stack) ? legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.applyIngredient(meta, stack.getItem().getPotionEffect(stack)) : meta;
    }

    @Override
    public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag.hasKey("BrewTime")) setBrewTime(tag.getShort("BrewTime"));
        if (mcc$stand == null && tag.hasKey("CustomName", 8)) field_145942_n = tag.getString("CustomName");
    }

    @Override
    public void writeToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setShort("BrewTime", (short) getBrewTime());
        if (mcc$stand == null && hasCustomInventoryName()) tag.setString("CustomName", field_145942_n);
    }

    /** MCP name of {@link #getBrewTime}. */
    public int func_145935_i() {
        return getBrewTime();
    }

    @Override
    public String getInventoryName() {
        String name = mcc$stand == null ? (hasCustomInventoryName() ? field_145942_n : null) : org.kylebeep.legacyconnector.core.TileNames.get(mcc$stand);
        return name != null ? name : "container.brewing";
    }

    /** 1.7.10's rule for a mod's subclass: an ingredient in slot 3, potions and glass bottles in the others; the modern stand answers its own. */
    @Override
    public boolean isItemValidForSlot(int slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (mcc$stand != null) return super.isItemValidForSlot(slot, stack);
        if (stack == null || stack.getItem() == null) return false;
        if (slot == 3) return stack.getItem().isPotionIngredient(stack);
        return stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemPotion
                || stack.getItem() == legacyconnector.v1_7_10.net.minecraft.init.Items.glass_bottle;
    }

    /** 1.7.10's faces for a mod's subclass: the top reaches the ingredient, every other side the three bottles; the modern stand answers its own. */
    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        if (mcc$stand != null) return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSidedInventoryTile.slots(mcc$stand, side);
        return side == 1 ? new int[] {3} : new int[] {0, 1, 2};
    }

    @Override
    public boolean canInsertItem(int slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int side) {
        if (mcc$stand != null) return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSidedInventoryTile.insert(mcc$stand, slot, stack, side);
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int side) {
        if (mcc$stand != null) return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSidedInventoryTile.extract(mcc$stand, slot, stack, side);
        return true;
    }

    /** Own item the brew was started with, bottles last shown in the block's metadata, and name (a mod's subclass). */
    private legacyconnector.v1_7_10.net.minecraft.item.Item mcc$ingredient;
    private int mcc$shownSlots;
    private String field_145942_n;

    /** {@code func_145937_a}: the name of a renamed stand. */
    public void func_145937_a(String name) {
        this.field_145942_n = name;
    }

    @Override
    public boolean hasCustomInventoryName() {
        return mcc$stand != null ? super.hasCustomInventoryName() : field_145942_n != null && !field_145942_n.isEmpty();
    }

    @Override
    public boolean isUseableByPlayer(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$stand != null) return super.isUseableByPlayer(player);
        return worldObj != null && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
                && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    /** 1.7.10's brewing for a mod's subclass: 400 ticks, stopped when the ingredient is taken or changed. The game's own stand runs its own. */
    @Override
    public void updateEntity() {
        if (mcc$stand != null) {
            super.updateEntity();
            return;
        }
        if (mcc$ownBrewTime > 0) {
            --mcc$ownBrewTime;
            if (mcc$ownBrewTime == 0) {
                mcc$brew();
                markDirty();
            } else if (!mcc$canBrew() || mcc$ingredient != getStackInSlot(3).getItem()) {
                mcc$ownBrewTime = 0;
                markDirty();
            }
        } else if (mcc$canBrew()) {
            mcc$ownBrewTime = 400;
            mcc$ingredient = getStackInSlot(3).getItem();
        }
        int filled = getFilledSlots();
        if (filled != mcc$shownSlots) {
            mcc$shownSlots = filled;
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, filled, 2);
        }
        super.updateEntity();
    }

    /** One bit for each of the three bottles. */
    public int getFilledSlots() {
        int filled = 0;
        for (int slot = 0; slot < 3; ++slot) if (getStackInSlot(slot) != null) filled |= 1 << slot;
        return filled;
    }

    /** The potion a bottle becomes, or its own value when the ingredient does nothing for it. */
    private int mcc$becomes(legacyconnector.v1_7_10.net.minecraft.item.ItemStack bottle, legacyconnector.v1_7_10.net.minecraft.item.ItemStack ingredient) {
        if (bottle == null || !(bottle.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemPotion)) return -1;
        int now = bottle.getItemDamage();
        int then = func_145936_c(now, ingredient);
        var had = legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem.getEffects(now);
        var gets = legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem.getEffects(then);
        boolean other = (now <= 0 || had != gets) && (had == null || !had.equals(gets) && gets != null);
        if (other) return then;
        return !legacyconnector.v1_7_10.net.minecraft.item.ItemPotion.isSplash(now) && legacyconnector.v1_7_10.net.minecraft.item.ItemPotion.isSplash(then) ? then : now;
    }

    private boolean mcc$canBrew() {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack ingredient = getStackInSlot(3);
        if (ingredient == null || ingredient.mcc$count() <= 0 || !ingredient.getItem().isPotionIngredient(ingredient)) return false;
        for (int slot = 0; slot < 3; ++slot) {
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack bottle = getStackInSlot(slot);
            int then = mcc$becomes(bottle, ingredient);
            if (then != -1 && then != bottle.getItemDamage()) return true;
        }
        return false;
    }

    private void mcc$brew() {
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack[] stacks = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack[4];
        for (int slot = 0; slot < 4; ++slot) stacks[slot] = getStackInSlot(slot);
        if (legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.onPotionAttemptBreaw(stacks)) {
            for (int slot = 0; slot < 4; ++slot) setInventorySlotContents(slot, stacks[slot]); // what the handler brewed instead
            return;
        }
        if (!mcc$canBrew()) return;
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack ingredient = stacks[3];
        for (int slot = 0; slot < 3; ++slot) {
            int then = mcc$becomes(stacks[slot], ingredient);
            if (then != -1) stacks[slot].setItemDamage(then);
        }
        if (ingredient.getItem().hasContainerItem(ingredient)) {
            stacks[3] = ingredient.getItem().getContainerItem(ingredient);
        } else {
            ingredient.mcc$setCount(ingredient.mcc$count() - 1);
            if (ingredient.mcc$count() <= 0) stacks[3] = null;
        }
        legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.onPotionBrewed(stacks);
        for (int slot = 0; slot < 4; ++slot) setInventorySlotContents(slot, stacks[slot]);
    }
}
