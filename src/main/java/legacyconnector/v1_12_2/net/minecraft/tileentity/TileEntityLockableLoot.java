package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * 1.12.2's container tile entity that can hold an unopened loot table (dungeon chests, mods' loot containers): the loot is rolled into
 * the inventory the first time it is opened or read, with the modern loot table of that name. The inventory methods work on
 * {@link #getItems}; the custom name comes from an anvil-renamed item.
 */
public abstract class TileEntityLockableLoot extends TileEntityLockable implements legacyconnector.v1_12_2.net.minecraft.world.storage.loot.ILootContainer {
    protected ResourceLocation lootTable;
    protected long lootTableSeed;
    protected String customName;

    public TileEntityLockableLoot() {
    }

    protected abstract NonNullList<ItemStack> getItems();

    /** Reads the loot table instead of the items when one is set (the items are rolled later). */
    protected boolean checkLootAndRead(NBTTagCompound compound) {
        if (compound.hasKey("LootTable", 8)) {
            lootTable = new ResourceLocation(compound.getString("LootTable"));
            lootTableSeed = compound.getLong("LootTableSeed");
            return true;
        }
        return false;
    }

    protected boolean checkLootAndWrite(NBTTagCompound compound) {
        if (lootTable != null) {
            compound.setString("LootTable", lootTable.toString());
            if (lootTableSeed != 0L) compound.setLong("LootTableSeed", lootTableSeed);
            return true;
        }
        return false;
    }

    /** Rolls the loot table into the inventory (once; the table is cleared), luck and killer from the player when one opens it. */
    public void fillWithLoot(EntityPlayer player) {
        // a view of a game container: the table is the container's own
        if (lootTable == null && mcc$host instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity r) {
            r.unpackLootTable(player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p : null);
            return;
        }
        if (lootTable == null || world == null) return;
        // during generation (the world reads and writes through a generation region) the table stays on the container, as vanilla's
        // RandomizableContainer keeps it: the first look into the inventory on the running level rolls it, with that level and its player
        var access = world.mcc$access();
        if (access != null && !(access instanceof net.minecraft.world.level.Level)) return;
        var level = world.mcc$level();
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return;
        ResourceLocation table = lootTable;
        lootTable = null;
        org.kylebeep.legacyconnector.v1_12_2.bridge.LootFill1122.fill(server, table, lootTableSeed,
                net.minecraft.world.phys.Vec3.atCenterOf(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ())), player, getItems().subList(0, Math.min(getSizeInventory(), getItems().size())));
        markDirty();
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        // the game rolls the table when a player opens its container
        if (lootTable != null && be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) setLootTable(lootTable, lootTableSeed);
    }

    @Override
    public ResourceLocation getLootTable() {
        return lootTable;
    }

    public void setLootTable(ResourceLocation tableIn, long seed) {
        // a view of a game container: the game rolls the table when the chest is opened (the view's own copy was never read)
        if (mcc$host instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity r) {
            r.setLootTable(tableIn == null ? null : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.mcc$game(tableIn)), seed);
            this.lootTable = null;
            return;
        }
        this.lootTable = tableIn;
        this.lootTableSeed = seed;
    }

    @Override
    public boolean hasCustomName() {
        Object viewed = mcc$viewed();
        if (viewed != null) customName = org.kylebeep.legacyconnector.core.TileNames.get(viewed);
        return customName != null && !customName.isEmpty();
    }

    /** For a view of one of the game's containers: its block entity, which holds the name. */
    protected Object mcc$viewed() {
        return null;
    }

    /** The name in saved data (none there: it stays). */
    protected void mcc$readName(NBTTagCompound compound) {
        if (!compound.hasKey("CustomName", 8)) return;
        customName = compound.getString("CustomName");
        org.kylebeep.legacyconnector.core.TileNames.set(mcc$viewed(), customName);
    }

    public void setCustomName(String name) {
        this.customName = name;
        org.kylebeep.legacyconnector.core.TileNames.set(mcc$viewed(), name);
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        fillWithLoot(null);
        return getItems().get(index);
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        fillWithLoot(null);
        ItemStack out = ItemStackHelper.getAndSplit(getItems(), index, count);
        if (!out.isEmpty()) markDirty();
        return out;
    }

    @Override
    public ItemStack removeStackFromSlot(int index) {
        fillWithLoot(null);
        return ItemStackHelper.getAndRemove(getItems(), index);
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        fillWithLoot(null);
        getItems().set(index, stack == null ? ItemStack.EMPTY : stack);
        if (stack != null && stack.getCount() > getInventoryStackLimit()) stack.setCount(getInventoryStackLimit());
        markDirty();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack s : getItems()) if (!s.isEmpty()) return false;
        return true;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUsableByPlayer(EntityPlayer player) {
        if (world == null || world.getTileEntity(pos) != this) return false;
        return player != null && player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory(EntityPlayer player) {
    }

    @Override
    public void closeInventory(EntityPlayer player) {
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return true;
    }

    @Override
    public int getField(int id) {
        return 0;
    }

    @Override
    public void setField(int id, int value) {
    }

    @Override
    public int getFieldCount() {
        return 0;
    }

    @Override
    public void clear() {
        fillWithLoot(null);
        getItems().clear();
    }
}
