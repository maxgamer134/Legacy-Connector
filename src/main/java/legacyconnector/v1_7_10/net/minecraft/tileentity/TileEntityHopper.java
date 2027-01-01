package legacyconnector.v1_7_10.net.minecraft.tileentity;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.BlockHopper;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.Facing;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps;

/**
 * The hopper's tile entity: five slots and a transfer cooldown. A view of a vanilla hopper reads and writes the modern hopper (its
 * slots and cooldown); the static helpers are 1.7.10's item-transfer rules, which mods use to push items into any inventory.
 */
public class TileEntityHopper extends TileEntity implements IHopper {
    private ItemStack[] field_145900_a = new ItemStack[5];
    private String field_145902_i;
    private int transferCooldown = -1;
    private net.minecraft.world.level.block.entity.HopperBlockEntity mcc$hopper;

    public TileEntityHopper() {
        this.mcc$hopper = null;
    }

    /** View of a vanilla hopper. */
    public TileEntityHopper(net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
        this.mcc$hopper = hopper;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper)) return;
        mcc$hopper = hopper;
    }

    /** The vanilla hopper this is a view of, or null for a mod's own hopper. */
    public net.minecraft.world.level.block.entity.HopperBlockEntity mcc$modernHopper() {
        return mcc$hopper;
    }

    // ------------------------------------------------------------------ cooldown

    /** {@code func_145896_c}: the ticks until the hopper moves items again. */
    public void setTransferCooldown(int ticks) {
        if (mcc$hopper != null) VanillaOps.setInt(mcc$hopper, net.minecraft.world.level.block.entity.HopperBlockEntity.class, "cooldownTime", ticks);
        else transferCooldown = ticks;
    }

    /** {@code func_145888_j}. */
    public boolean isOnTransferCooldown() {
        if (mcc$hopper != null) return VanillaOps.getInt(mcc$hopper, net.minecraft.world.level.block.entity.HopperBlockEntity.class, "cooldownTime", 0) > 0;
        return transferCooldown > 0;
    }

    // ------------------------------------------------------------------ inventory

    @Override
    public int getSizeInventory() {
        return mcc$hopper != null ? mcc$hopper.getContainerSize() : field_145900_a.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (mcc$hopper != null) return ItemStack.mcc$wrap(mcc$hopper.getItem(slot));
        return slot >= 0 && slot < field_145900_a.length ? field_145900_a[slot] : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (mcc$hopper != null) return ItemStack.mcc$wrap(mcc$hopper.removeItem(slot, amount));
        ItemStack stack = field_145900_a[slot];
        if (stack == null) return null;
        if (stack.mcc$count() <= amount) {
            field_145900_a[slot] = null;
            return stack;
        }
        ItemStack split = stack.splitStack(amount);
        if (stack.mcc$count() == 0) field_145900_a[slot] = null;
        return split;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        if (mcc$hopper != null) return ItemStack.mcc$wrap(mcc$hopper.removeItemNoUpdate(slot));
        ItemStack stack = field_145900_a[slot];
        field_145900_a[slot] = null;
        return stack;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (mcc$hopper != null) {
            mcc$hopper.setItem(slot, ItemStack.mcc$toModern(stack));
            return;
        }
        field_145900_a[slot] = stack;
        if (stack != null && stack.mcc$count() > getInventoryStackLimit()) stack.mcc$setCount(getInventoryStackLimit());
    }

    @Override
    public String getInventoryName() {
        return hasCustomInventoryName() ? field_145902_i : "container.hopper";
    }

    @Override
    public boolean hasCustomInventoryName() {
        if (mcc$hopper != null) field_145902_i = org.kylebeep.legacyconnector.core.TileNames.get(mcc$hopper);
        return field_145902_i != null && !field_145902_i.isEmpty();
    }

    public void func_145886_a(String name) {
        this.field_145902_i = name;
        org.kylebeep.legacyconnector.core.TileNames.set(mcc$hopper, name);
    }

    @Override
    public int getInventoryStackLimit() {
        return mcc$hopper != null ? Math.min(64, mcc$hopper.getMaxStackSize()) : 64;
    }

    @Override
    public void markDirty() {
        if (mcc$hopper != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$hopper);
        else super.markDirty();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (mcc$hopper != null) return mcc$hopper.stillValid(player.mcc$player());
        return worldObj != null && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }

    @Override
    public double getXPos() {
        return xCoord;
    }

    @Override
    public double getYPos() {
        return yCoord;
    }

    @Override
    public double getZPos() {
        return zCoord;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (mcc$hopper != null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.ViewItems1710.read(this, mcc$hopper, tag);
            if (tag.hasKey("TransferCooldown")) setTransferCooldown(tag.getInteger("TransferCooldown"));
            return;
        }
        NBTTagList items = tag.getTagList("Items", 10);
        field_145900_a = new ItemStack[getSizeInventory()];
        if (tag.hasKey("CustomName", 8)) field_145902_i = tag.getString("CustomName");
        transferCooldown = tag.getInteger("TransferCooldown");
        for (int i = 0; i < items.tagCount(); ++i) {
            NBTTagCompound item = items.getCompoundTagAt(i);
            int slot = item.getByte("Slot");
            if (slot >= 0 && slot < field_145900_a.length) field_145900_a[slot] = ItemStack.loadItemStackFromNBT(item);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (mcc$hopper != null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.ViewItems1710.write(this, tag);
            tag.setInteger("TransferCooldown", org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.getInt(mcc$hopper, net.minecraft.world.level.block.entity.HopperBlockEntity.class, "cooldownTime", 0));
            return;
        }
        NBTTagList items = new NBTTagList();
        for (int i = 0; i < field_145900_a.length; ++i) {
            if (field_145900_a[i] != null) {
                NBTTagCompound item = new NBTTagCompound();
                item.setByte("Slot", (byte) i);
                field_145900_a[i].writeToNBT(item);
                items.appendTag(item);
            }
        }
        tag.setTag("Items", items);
        tag.setInteger("TransferCooldown", transferCooldown);
        if (hasCustomInventoryName()) tag.setString("CustomName", field_145902_i);
    }

    // ------------------------------------------------------------------ the tick of a mod's own hopper (a vanilla one is ticked by the game)

    @Override
    public void updateEntity() {
        if (mcc$hopper != null || worldObj == null || worldObj.isRemote) return;
        --transferCooldown;
        if (!isOnTransferCooldown()) {
            setTransferCooldown(0);
            func_145887_i();
        }
    }

    /** {@code func_145887_i}: one move out and one in, unless locked; true (and 8 ticks of pause) when something moved. */
    public boolean func_145887_i() {
        if (mcc$hopper != null || worldObj == null || worldObj.isRemote) return false;
        if (isOnTransferCooldown() || !BlockHopper.getActiveStateFromMetadata(getBlockMetadata())) return false;
        boolean moved = false;
        if (!mcc$empty()) moved = mcc$pushOut();
        if (!mcc$full()) moved = func_145891_a(this) || moved;
        if (!moved) return false;
        setTransferCooldown(8);
        markDirty();
        return true;
    }

    private boolean mcc$empty() {
        for (ItemStack stack : field_145900_a) if (stack != null) return false;
        return true;
    }

    private boolean mcc$full() {
        for (ItemStack stack : field_145900_a) if (stack == null || stack.mcc$count() != stack.getMaxStackSize()) return false;
        return true;
    }

    /** One item into the inventory the hopper points at. */
    private boolean mcc$pushOut() {
        int facing = BlockHopper.getDirectionFromMetadata(getBlockMetadata());
        IInventory target = func_145893_b(getWorldObj(), xCoord + Facing.offsetsXForSide[facing], yCoord + Facing.offsetsYForSide[facing],
                zCoord + Facing.offsetsZForSide[facing]);
        if (target == null) return false;
        int side = Facing.oppositeSide[facing];
        if (mcc$noRoom(target, side)) return false;
        for (int slot = 0; slot < getSizeInventory(); ++slot) {
            if (getStackInSlot(slot) == null) continue;
            ItemStack before = getStackInSlot(slot).copy();
            ItemStack rest = func_145889_a(target, decrStackSize(slot, 1), side);
            if (rest == null || rest.mcc$count() == 0) {
                target.markDirty();
                return true;
            }
            setInventorySlotContents(slot, before);
        }
        return false;
    }

    private static int[] mcc$slots(IInventory inventory, int side) {
        if (inventory instanceof ISidedInventory sided && side > -1) return sided.getAccessibleSlotsFromSide(side);
        return java.util.stream.IntStream.range(0, inventory.getSizeInventory()).toArray();
    }

    /** Every slot open on the side holds a full stack. */
    private static boolean mcc$noRoom(IInventory inventory, int side) {
        for (int slot : mcc$slots(inventory, side)) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.mcc$count() != stack.getMaxStackSize()) return false;
        }
        return true;
    }

    private static boolean mcc$nothingIn(IInventory inventory, int side) {
        for (int slot : mcc$slots(inventory, side)) if (inventory.getStackInSlot(slot) != null) return false;
        return true;
    }

    /** {@code func_145891_a}: takes one item from the inventory above, else the item entity lying there; true when something came in. */
    public static boolean func_145891_a(IHopper hopper) {
        IInventory source = func_145884_b(hopper);
        if (source == null) {
            EntityItem item = func_145897_a(hopper.getWorldObj(), hopper.getXPos(), hopper.getYPos() + 1.0D, hopper.getZPos());
            return item != null && func_145898_a(hopper, item);
        }
        int side = 0;
        if (mcc$nothingIn(source, side)) return false;
        for (int slot : mcc$slots(source, side)) if (mcc$pullFrom(hopper, source, slot, side)) return true;
        return false;
    }

    private static boolean mcc$pullFrom(IHopper hopper, IInventory source, int slot, int side) {
        ItemStack stack = source.getStackInSlot(slot);
        if (stack == null || source instanceof ISidedInventory sided && !sided.canExtractItem(slot, stack, side)) return false;
        ItemStack before = stack.copy();
        ItemStack rest = func_145889_a(hopper, source.decrStackSize(slot, 1), -1);
        if (rest == null || rest.mcc$count() == 0) {
            source.markDirty();
            return true;
        }
        source.setInventorySlotContents(slot, before);
        return false;
    }

    /** {@code func_145884_b}: the inventory above a hopper, or null. */
    public static IInventory func_145884_b(IHopper hopper) {
        return func_145893_b(hopper.getWorldObj(), hopper.getXPos(), hopper.getYPos() + 1.0D, hopper.getZPos());
    }

    // ------------------------------------------------------------------ 1.7.10 transfer rules

    /**
     * Puts as much of {@code stack} as fits into the inventory (through the slots open on {@code side} for a sided inventory, -1 for
     * any slot) and returns the rest, null when everything went in.
     */
    public static ItemStack func_145889_a(IInventory inventory, ItemStack stack, int side) {
        if (inventory == null || stack == null) return stack;
        if (inventory instanceof ISidedInventory sided && side > -1) {
            int[] slots = sided.getAccessibleSlotsFromSide(side);
            for (int i = 0; slots != null && i < slots.length && stack != null && stack.mcc$count() > 0; ++i) {
                stack = mcc$insertIntoSlot(inventory, stack, slots[i], side);
            }
        } else {
            int size = inventory.getSizeInventory();
            for (int i = 0; i < size && stack != null && stack.mcc$count() > 0; ++i) stack = mcc$insertIntoSlot(inventory, stack, i, side);
        }
        if (stack != null && stack.mcc$count() == 0) stack = null;
        return stack;
    }

    private static boolean mcc$canInsert(IInventory inventory, ItemStack stack, int slot, int side) {
        if (!inventory.isItemValidForSlot(slot, stack)) return false;
        return !(inventory instanceof ISidedInventory sided) || sided.canInsertItem(slot, stack, side);
    }

    private static boolean mcc$canStack(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage() && a.mcc$count() <= a.getMaxStackSize()
                && ItemStack.areItemStackTagsEqual(a, b);
    }

    private static ItemStack mcc$insertIntoSlot(IInventory inventory, ItemStack stack, int slot, int side) {
        ItemStack existing = inventory.getStackInSlot(slot);
        if (!mcc$canInsert(inventory, stack, slot, side)) return stack;
        boolean moved = false;
        if (existing == null) {
            int max = Math.min(stack.getMaxStackSize(), inventory.getInventoryStackLimit());
            if (max <= 0) return stack; // the slot takes nothing: nothing moved, so no cooldown either
            if (max >= stack.mcc$count()) {
                inventory.setInventorySlotContents(slot, stack);
                stack = null;
            } else {
                inventory.setInventorySlotContents(slot, stack.splitStack(max));
            }
            moved = true;
        } else if (mcc$canStack(existing, stack)) {
            int max = Math.min(stack.getMaxStackSize(), inventory.getInventoryStackLimit());
            if (max > existing.mcc$count()) {
                int n = Math.min(stack.mcc$count(), max - existing.mcc$count());
                stack.mcc$setCount(stack.mcc$count() - n);
                existing.mcc$setCount(existing.mcc$count() + n);
                moved = n > 0;
            }
        }
        if (moved) {
            if (inventory instanceof TileEntityHopper hopper) hopper.setTransferCooldown(8);
            inventory.markDirty();
        }
        return stack;
    }

    /**
     * {@code func_145893_b}: the inventory at a position: a tile entity's (a whole double chest for a chest), else a random entity
     * with an inventory (minecarts) in that block space.
     */
    public static IInventory func_145893_b(World world, double x, double y, double z) {
        if (world == null) return null;
        int bx = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(x);
        int by = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(y);
        int bz = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(z);
        IInventory inventory = null;
        TileEntity te = world.getTileEntity(bx, by, bz);
        if (te instanceof IInventory inv) {
            inventory = inv;
            if (inv instanceof TileEntityChest && world.getBlock(bx, by, bz) instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest chest) {
                inventory = chest.getInventory(world, bx, by, bz); // none while something blocks the lid
            }
        }
        if (inventory == null) {
            List<?> entities = world.getEntitiesWithinAABBExcludingEntity(null, AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D));
            List<IInventory> inventories = new java.util.ArrayList<>();
            for (Object o : entities) {
                if (o instanceof IInventory inv && o instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity e && e.isEntityAlive()) inventories.add(inv);
            }
            if (!inventories.isEmpty()) inventory = inventories.get(world.rand.nextInt(inventories.size()));
        }
        return inventory;
    }

    /** {@code func_145897_a}: an item entity in the block space at the position, or null. */
    public static EntityItem func_145897_a(World world, double x, double y, double z) {
        if (world == null) return null;
        List<?> items = world.getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D));
        for (Object o : items) {
            if (o instanceof EntityItem item && item.isEntityAlive()) return item;
        }
        return null;
    }

    /** {@code func_145898_a}: moves an item entity's stack into the inventory; true when all of it went in (the entity is then removed). */
    public static boolean func_145898_a(IInventory inventory, EntityItem entity) {
        if (entity == null) return false;
        ItemStack stack = entity.getEntityItem();
        if (stack == null) return false;
        ItemStack rest = func_145889_a(inventory, stack.copy(), -1);
        if (rest != null && rest.mcc$count() != 0) {
            entity.setEntityItemStack(rest);
            return false;
        }
        entity.setDead();
        return true;
    }
}
