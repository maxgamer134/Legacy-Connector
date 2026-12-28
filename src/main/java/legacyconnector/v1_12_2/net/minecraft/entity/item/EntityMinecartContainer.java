package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 minecart with an inventory (chest and hopper carts): its slots are the modern cart's (a mod's own cart keeps its own), a loot
 * table fills it on first open, and it drops its contents when broken. */
public abstract class EntityMinecartContainer extends EntityMinecart implements legacyconnector.v1_12_2.net.minecraft.world.ILockableContainer,
        legacyconnector.v1_12_2.net.minecraft.world.storage.loot.ILootContainer {
    public EntityMinecartContainer(World world) {
        super(world);
    }

    public EntityMinecartContainer(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    protected EntityMinecartContainer(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> mcc$items;
    @Deprecated
    public boolean dropContentsWhenDead = true;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation lootTable;
    @Deprecated
    public long lootTableSeed;

    private net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer mcc$container() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer c ? c : null;
    }

    private legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> mcc$items() {
        if (mcc$items == null) {
            int size = getSizeInventory();
            // coremod hook site (no-op unless listed): 1.12's constructors made a list of 36 slots, a hook answers its size
            size = Math.max(size, org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.size(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.CART_SLOTS, size));
            mcc$items = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.withSize(size, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        }
        return mcc$items;
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation mcc$get$lootTable(EntityMinecartContainer c) {
        return c.lootTable2();
    }

    private legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation lootTable2() {
        var c = mcc$container();
        if (c != null) {
            var key = c.getContainerLootTable();
            return key == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(key.identifier().getNamespace(), key.identifier().getPath());
        }
        return mcc$table;
    }

    private legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation mcc$table;
    private long mcc$seed;

    public static void mcc$set$lootTable(EntityMinecartContainer c, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation v) {
        c.setLootTable(v, mcc$get$lootTableSeed(c));
    }

    public static long mcc$get$lootTableSeed(EntityMinecartContainer c) {
        var m = c.mcc$container();
        return m != null ? m.getContainerLootTableSeed() : c.mcc$seed;
    }

    public static void mcc$set$lootTableSeed(EntityMinecartContainer c, long v) {
        c.setLootTable(c.lootTable2(), v);
    }

    public void setLootTable(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation table, long seed) {
        mcc$table = table;
        mcc$seed = seed;
        var c = mcc$container();
        if (c != null) c.setLootTable(table == null ? null : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.mcc$game(table)), seed);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getLootTable() {
        return mcc$get$lootTable(this);
    }

    /** Rolls the loot table into the cart, once; for one of the game's carts the table is the modern cart's own. */
    public void addLoot(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        var c = mcc$container();
        if (c != null) {
            c.unpackChestVehicleLootTable(player != null && player.mcc$entity instanceof net.minecraft.server.level.ServerPlayer p ? p : null);
            return;
        }
        if (mcc$table == null) return;
        if (mcc$entity == null || !(mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var table = mcc$table;
        mcc$table = null;
        org.kylebeep.legacyconnector.v1_12_2.bridge.LootFill1122.fill(level, table, mcc$seed, mcc$entity.position(), player, mcc$items().subList(0, Math.min(getSizeInventory(), mcc$items().size())));
    }

    @Override
    public boolean isLocked() {
        return false;
    }

    @Override
    public void setLockCode(legacyconnector.v1_12_2.net.minecraft.world.LockCode code) {
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.LockCode getLockCode() {
        return legacyconnector.v1_12_2.net.minecraft.world.LockCode.EMPTY_CODE;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        return super.getDisplayName();
    }

    public abstract int getSizeInventory();

    public boolean isEmpty() {
        var c = mcc$container();
        if (c != null) return c.isEmpty();
        for (var s : mcc$items()) if (!s.isEmpty()) return false;
        return true;
    }

    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getStackInSlot(int index) {
        var c = mcc$container();
        if (c != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(c.getItem(index));
        addLoot(null);
        return index >= 0 && index < mcc$items().size() ? mcc$items().get(index) : legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    }

    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack decrStackSize(int index, int count) {
        var c = mcc$container();
        if (c != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(c.removeItem(index, count));
        addLoot(null);
        return legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper.getAndSplit(mcc$items(), index, count);
    }

    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack removeStackFromSlot(int index) {
        var c = mcc$container();
        if (c != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(c.removeItemNoUpdate(index));
        var s = getStackInSlot(index);
        if (index >= 0 && index < mcc$items().size()) mcc$items().set(index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        return s;
    }

    public void setInventorySlotContents(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var c = mcc$container();
        if (c != null) {
            c.setItem(index, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack));
            return;
        }
        addLoot(null);
        if (index >= 0 && index < mcc$items().size()) mcc$items().set(index, stack);
    }

    public int getInventoryStackLimit() {
        // coremod hook site (no-op unless listed)
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.size(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.CART_STACK_LIMIT, 64);
    }

    public void markDirty() {
    }

    public boolean isUsableByPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return !mcc$get$isDead(this) && player.getDistanceSq(this) <= 64.0D;
    }

    public void openInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
    }

    public void closeInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
    }

    public boolean isItemValidForSlot(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return true;
    }

    public int getField(int id) {
        return 0;
    }

    public void setField(int id, int value) {
    }

    public int getFieldCount() {
        return 0;
    }

    public void clear() {
        var c = mcc$container();
        if (c != null) {
            c.clearContent();
            return;
        }
        addLoot(null);
        mcc$items().clear();
    }

    /** Opening a mod's container cart shows its slots as a chest-like GUI. */
    @Override
    public boolean processInitialInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (!mcc$hosted()) return super.processInitialInteract(player, hand);
        if (mcc$entity != null && !mcc$entity.level().isClientSide() && this instanceof legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inv) {
            player.displayGUIChest(inv);
        }
        return true;
    }

    /** Whether {@link #setDead()} drops the contents (mods that move a cart elsewhere turn it off first, so the items are not doubled). */
    @Override
    public void setDropItemsWhenDead(boolean dropWhenDead) {
        this.dropContentsWhenDead = dropWhenDead;
    }

    @Override
    public void setDead() {
        if (mcc$hosted() && dropContentsWhenDead && mcc$entity != null && !mcc$entity.level().isClientSide()) {
            for (int i = 0; i < getSizeInventory(); ++i) {
                var s = getStackInSlot(i);
                if (!s.isEmpty()) entityDropItem(s.copy(), 0.0F);
            }
            clear();
        }
        // a vanilla cart drops its contents when it is discarded: emptied first, as 1.12.2 kept them when told not to drop
        var container = mcc$container();
        if (container != null && !dropContentsWhenDead && !container.level().isClientSide()) container.clearContent();
        super.setDead();
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$container() != null) return;
        if (mcc$table != null) {
            tag.setString("LootTable", mcc$table.toString());
            if (mcc$seed != 0L) tag.setLong("LootTableSeed", mcc$seed);
        } else {
            legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper.saveAllItems(tag, mcc$items());
        }
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$container() != null) return;
        mcc$items = null;
        if (tag.hasKey("LootTable", 8)) {
            mcc$table = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(tag.getString("LootTable"));
            mcc$seed = tag.getLong("LootTableSeed");
        } else {
            legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper.loadAllItems(tag, mcc$items());
        }
    }

    /** The fuller the cart, the longer it rolls; an unopened loot chest counts as empty. */
    @Override
    protected void applyDrag() {
        if (mcc$cart() != null) {
            super.applyDrag();
            return;
        }
        float drag = 0.98F;
        if (mcc$get$lootTable(this) == null) drag += (15 - legacyconnector.v1_12_2.net.minecraft.inventory.Container.calcRedstoneFromInventory(this)) * 0.001F;
        mcc$set$motionX(this, mcc$get$motionX(this) * drag);
        mcc$set$motionY(this, 0.0D);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * drag);
    }
}
