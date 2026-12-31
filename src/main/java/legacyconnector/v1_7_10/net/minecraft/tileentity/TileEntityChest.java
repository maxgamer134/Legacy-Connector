package legacyconnector.v1_7_10.net.minecraft.tileentity;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * Legacy view of a vanilla chest. {@link #chestContents} must stay the first declared field: mods read it by index
 * through {@code ObfuscationReflectionHelper}. It is a snapshot refreshed whenever the view is fetched, and written
 * back into the real chest before the block at this position changes (so code that nulls entries and then
 * breaks the chest does not duplicate items).
 *
 * <p>A chest a mod's own class extends views nothing: it holds and saves its items itself, joins the chest beside it and moves its lid as in 1.7.10.
 */
public class TileEntityChest extends TileEntity implements IInventory {
    private ItemStack[] chestContents = new ItemStack[36];
    public boolean adjacentChestChecked;
    public TileEntityChest adjacentChestZNeg;
    public TileEntityChest adjacentChestXPos;
    public TileEntityChest adjacentChestXNeg;
    public TileEntityChest adjacentChestZPos;
    public float lidAngle;
    public float prevLidAngle;
    public int numPlayersUsing;
    private int ticksSinceSync;
    private net.minecraft.world.Container mcc$inv;
    /** Set while a chunk's load event is posted: the chunk cannot be fetched yet. */
    public static final ThreadLocal<Boolean> MCC_CHUNK_LOADING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public TileEntityChest() {
        this.mcc$inv = null;
    }

    /** The chest type given at construction (0 normal, 1 trapped); -1 reads it from the block. */
    private int cachedChestType = -1;

    /** A chest of a fixed type (1.7.10 {@code TileEntityChest(int)}: 0 normal, 1 trapped), as the trapped chest block makes it. */
    public TileEntityChest(int type) {
        this();
        this.cachedChestType = type;
    }

    public TileEntityChest(net.minecraft.world.Container modern) {
        this.mcc$inv = modern;
        this.chestContents = new ItemStack[modern.getContainerSize()];
        mcc$refresh();
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest)) return;
        mcc$inv = chest;
        cachedChestType = -1;
        chestContents = new ItemStack[chest.getContainerSize()];
        mcc$seen = chestContents.clone(); // nothing to write back while the items cannot be read
        mcc$refresh();
    }

    /** The modern container this chest views, or null for a chest made by legacy code. */
    public net.minecraft.world.Container mcc$container() {
        return mcc$inv;
    }

    public void mcc$refresh() {
        if (mcc$inv == null) return;
        // Reading a chest with a pending loot table fills it and calls setChanged, which fetches the chunk and blocks the
        // server thread when the chunk is still being generated or loaded: keep the old snapshot until the chunk is ready.
        if (mcc$inv instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity r && r.getLootTable() != null) {
            var level = r.getLevel();
            if (level == null || MCC_CHUNK_LOADING.get()) return;
            if (!level.isClientSide && level.getChunkSource().getChunkNow(r.getBlockPos().getX() >> 4, r.getBlockPos().getZ() >> 4) == null) return;
        }
        if (chestContents.length != mcc$inv.getContainerSize()) chestContents = new ItemStack[mcc$inv.getContainerSize()];
        for (int i = 0; i < chestContents.length; i++) chestContents[i] = ItemStack.mcc$wrap(mcc$inv.getItem(i));
        mcc$seen = chestContents.clone();
    }

    /** The entries as last read from the real chest. */
    private ItemStack[] mcc$seen;

    /** Writes array edits made through reflection back into the real chest; an entry nobody touched is left alone (players use the chest too). */
    public void mcc$flush() {
        if (mcc$inv == null) return;
        for (int i = 0; i < chestContents.length && i < mcc$inv.getContainerSize(); i++) {
            if (mcc$seen == null ? chestContents[i] == null : i < mcc$seen.length && mcc$seen[i] == chestContents[i]) continue;
            net.minecraft.world.item.ItemStack want = ItemStack.mcc$toModern(chestContents[i]);
            if (mcc$inv.getItem(i) != want) mcc$inv.setItem(i, want);
        }
    }

    /** The lid of a view follows the modern chest's. */
    public void mcc$refreshLid() {
        if (!(mcc$inv instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest)) return;
        prevLidAngle = chest.getOpenNess(0.0F);
        lidAngle = chest.getOpenNess(1.0F);
    }

    private void setNeighbour(TileEntityChest chest, int side) {
        if (chest.isInvalid()) {
            adjacentChestChecked = false;
        } else if (adjacentChestChecked) {
            // the sides as 1.7.10 numbered them here: 0 south, 1 west, 2 north, 3 east
            TileEntityChest known = side == 0 ? adjacentChestZPos : side == 1 ? adjacentChestXNeg : side == 2 ? adjacentChestZNeg : adjacentChestXPos;
            if (known != chest) adjacentChestChecked = false;
        }
    }

    private boolean isSameChest(int x, int y, int z) {
        return worldObj.getBlock(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest block && block.chestType == getChestType();
    }

    private TileEntityChest neighbour(int dx, int dz) {
        return isSameChest(xCoord + dx, yCoord, zCoord + dz)
                && worldObj.getTileEntity(xCoord + dx, yCoord, zCoord + dz) instanceof TileEntityChest chest ? chest : null;
    }

    /** Finds the chests of the same type beside this one. A view of a modern chest is given its other half when it is fetched. */
    public void checkForAdjacentChests() {
        if (mcc$inv != null || adjacentChestChecked || worldObj == null) return;
        adjacentChestChecked = true;
        adjacentChestXNeg = neighbour(-1, 0);
        adjacentChestXPos = neighbour(1, 0);
        adjacentChestZNeg = neighbour(0, -1);
        adjacentChestZPos = neighbour(0, 1);
        if (adjacentChestZNeg != null) adjacentChestZNeg.setNeighbour(this, 0);
        if (adjacentChestZPos != null) adjacentChestZPos.setNeighbour(this, 2);
        if (adjacentChestXPos != null) adjacentChestXPos.setNeighbour(this, 1);
        if (adjacentChestXNeg != null) adjacentChestXNeg.setNeighbour(this, 3);
    }

    @Override
    public void updateContainingBlockInfo() {
        super.updateContainingBlockInfo();
        if (mcc$inv == null) adjacentChestChecked = false;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (mcc$inv != null) return;
        updateContainingBlockInfo();
        checkForAdjacentChests();
    }

    /** Moves the lid and plays the chest sounds (the north-west half of a double chest plays them). */
    @Override
    public void updateEntity() {
        super.updateEntity();
        if (mcc$inv != null || worldObj == null) return;
        checkForAdjacentChests();
        ++ticksSinceSync;
        if (!worldObj.isRemote && numPlayersUsing != 0 && (ticksSinceSync + xCoord + yCoord + zCoord) % 200 == 0) {
            numPlayersUsing = 0;
            for (Object o : worldObj.getEntitiesWithinAABB(EntityPlayer.class, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(
                    xCoord - 5.0D, yCoord - 5.0D, zCoord - 5.0D, xCoord + 6.0D, yCoord + 6.0D, zCoord + 6.0D))) {
                if (!(EntityPlayer.mcc$get$openContainer((EntityPlayer) o) instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerChest open)) continue;
                IInventory chest = open.getLowerChestInventory();
                if (chest == this || chest instanceof legacyconnector.v1_7_10.net.minecraft.inventory.InventoryLargeChest large && large.isPartOfLargeChest(this)) ++numPlayersUsing;
            }
        }
        prevLidAngle = lidAngle;
        boolean plays = adjacentChestZNeg == null && adjacentChestXNeg == null;
        if (numPlayersUsing > 0 && lidAngle == 0.0F && plays) playLid("random.chestopen");
        if (numPlayersUsing == 0 && lidAngle > 0.0F || numPlayersUsing > 0 && lidAngle < 1.0F) {
            lidAngle = Math.min(1.0F, numPlayersUsing > 0 ? lidAngle + 0.1F : lidAngle - 0.1F);
            if (lidAngle < 0.5F && prevLidAngle >= 0.5F && plays) playLid("random.chestclosed");
            if (lidAngle < 0.0F) lidAngle = 0.0F;
        }
    }

    private void playLid(String sound) {
        worldObj.playSoundEffect(xCoord + (adjacentChestXPos != null ? 1.0D : 0.5D), yCoord + 0.5D, zCoord + (adjacentChestZPos != null ? 1.0D : 0.5D), sound, 0.5F,
                worldObj.rand.nextFloat() * 0.1F + 0.9F);
    }

    @Override
    public boolean receiveClientEvent(int id, int type) {
        if (id != 1) return super.receiveClientEvent(id, type);
        numPlayersUsing = type;
        return true;
    }

    @Override
    public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (mcc$inv != null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.ViewItems1710.read(this, mcc$inv, tag);
            return;
        }
        var items = tag.getTagList("Items", 10);
        chestContents = new ItemStack[getSizeInventory()];
        mcc$customName = tag.hasKey("CustomName", 8) ? tag.getString("CustomName") : null;
        for (int i = 0; i < items.tagCount(); i++) {
            var item = items.getCompoundTagAt(i);
            int slot = item.getByte("Slot") & 255;
            if (slot < chestContents.length) chestContents[slot] = ItemStack.loadItemStackFromNBT(item);
        }
    }

    @Override
    public void writeToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (mcc$inv != null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.ViewItems1710.write(this, tag);
            return;
        }
        var items = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        for (int slot = 0; slot < chestContents.length; slot++) {
            if (chestContents[slot] == null) continue;
            var item = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
            item.setByte("Slot", (byte) slot);
            chestContents[slot].writeToNBT(item);
            items.appendTag(item);
        }
        tag.setTag("Items", items);
        if (hasCustomInventoryName()) tag.setString("CustomName", mcc$customName);
    }

    /** The chest type: 0 for a normal chest, 1 for a trapped chest, a mod's own number for its chests (1.7.10 read it from the block). */
    public int getChestType() {
        if (cachedChestType >= 0) return cachedChestType;
        if (worldObj == null || !(getBlockType() instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest chest)) return 0;
        return cachedChestType = chest.chestType;
    }

    public int func_145980_j() {
        return getChestType();
    }

    @Override
    public int getSizeInventory() {
        // as in 1.7.10 the array of a chest is longer than its 27 slots until it is loaded
        return mcc$inv == null ? 27 : chestContents.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        mcc$refresh();
        return chestContents[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (mcc$inv == null) {
            ItemStack stack = chestContents[slot];
            if (stack == null) return null;
            if (stack.mcc$count() <= amount) {
                chestContents[slot] = null;
            } else {
                ItemStack rest = stack;
                stack = rest.splitStack(amount);
                if (rest.mcc$count() == 0) chestContents[slot] = null;
            }
            markDirty();
            return stack;
        }
        ItemStack out = ItemStack.mcc$wrap(mcc$inv.removeItem(slot, amount));
        mcc$refresh();
        return out;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        if (mcc$inv == null) {
            ItemStack stack = chestContents[slot];
            chestContents[slot] = null;
            return stack;
        }
        ItemStack out = ItemStack.mcc$wrap(mcc$inv.removeItemNoUpdate(slot));
        mcc$refresh();
        return out;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (mcc$inv == null) {
            chestContents[slot] = stack;
            if (stack != null && stack.mcc$count() > getInventoryStackLimit()) stack.mcc$setCount(getInventoryStackLimit());
            markDirty();
            return;
        }
        mcc$inv.setItem(slot, ItemStack.mcc$toModern(stack));
        mcc$refresh();
    }

    @Override
    public String getInventoryName() {
        String name = mcc$name();
        return name != null ? name : "container.chest";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return mcc$name() != null;
    }

    private String mcc$name() {
        return mcc$inv != null ? org.kylebeep.legacyconnector.core.TileNames.get(mcc$inv) : mcc$customName;
    }

    private String mcc$customName;

    /** 1.6.4 {@code setChestGuiName}/{@code setCustomName}: the title shown by the chest's GUI. */
    public void setCustomName(String name) {
        this.mcc$customName = name == null || name.isEmpty() ? null : name;
        org.kylebeep.legacyconnector.core.TileNames.set(mcc$inv, name);
    }

    public void func_145976_a(String name) {
        setCustomName(name);
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (mcc$inv != null) return player == null || player.mcc$player() == null || mcc$inv.stillValid(player.mcc$player());
        return worldObj != null && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
                && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    /** Counts a player who looks into the chest. The modern chest behind a view counts its own (it needs to know who opens it). */
    @Override
    public void openInventory() {
        if (mcc$inv != null || worldObj == null) return;
        numPlayersUsing = Math.max(0, numPlayersUsing) + 1;
        mcc$usersChanged();
    }

    @Override
    public void closeInventory() {
        if (mcc$inv != null || worldObj == null || !(getBlockType() instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockChest)) return;
        --numPlayersUsing;
        mcc$usersChanged();
    }

    private void mcc$usersChanged() {
        worldObj.addBlockEvent(xCoord, yCoord, zCoord, getBlockType(), 1, numPlayersUsing);
        worldObj.notifyBlocksOfNeighborChange(xCoord, yCoord, zCoord, getBlockType());
        worldObj.notifyBlocksOfNeighborChange(xCoord, yCoord - 1, zCoord, getBlockType());
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }
}
