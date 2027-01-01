package legacyconnector.v1_7_10.baubles.common.container;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import legacyconnector.v1_7_10.baubles.common.lib.ItemStackHelper;
import legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler;
import legacyconnector.v1_7_10.baubles.common.network.PacketHandler;
import legacyconnector.v1_7_10.baubles.common.network.PacketSyncBauble;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PlainBaubles;

/**
 * Baubles' inventory. A new one is empty and on its own, as in Baubles (mods make them for players who are not in the game and for their own
 * containers); the one {@link PlayerHandler} has for a player stands for the slots the player has here: its array follows them, and what is
 * written into the array goes to them. Baubles are called at the moment a stack is put in or taken out, unless {@link #blockEvents} is set.
 */
public class InventoryBaubles implements IInventory {
    public Container eventHandler;
    public WeakReference<EntityPlayer> player;
    public boolean blockEvents;
    /** Baubles' slot array, which mods read, write and share between inventories. */
    public ItemStack[] stackList;
    /** The player's slots this stands for; null for one on its own. */
    private IInventory mcc$slots;
    /** What {@link #stackList} and the slots both held when they were last compared. */
    private ItemStack[] mcc$seen;

    public InventoryBaubles(EntityPlayer player) {
        this.player = new WeakReference<>(player);
        this.stackList = new ItemStack[BaubleExpandedSlots.slotsCurrentlyUsed()];
    }

    /** The inventory over the slots that hold the player's baubles. */
    public InventoryBaubles(EntityPlayer player, IInventory slots) {
        this.player = new WeakReference<>(player);
        this.stackList = new ItemStack[slots.getSizeInventory()];
        this.mcc$slots = slots;
        this.mcc$seen = new ItemStack[stackList.length];
        mcc$refresh();
    }

    /** Stands for these slots from now on and fills them with what it holds. */
    public void mcc$attach(EntityPlayer player, IInventory slots) {
        this.player = new WeakReference<>(player);
        if (stackList.length < slots.getSizeInventory()) stackList = Arrays.copyOf(stackList, slots.getSizeInventory());
        mcc$slots = slots;
        mcc$seen = new ItemStack[stackList.length];
        for (int i = 0; i < slots.getSizeInventory(); i++) mcc$seen[i] = slots.getStackInSlot(i);
        mcc$refresh();
    }

    /** On its own from now on, with what the slots held last. */
    public void mcc$detach() {
        if (mcc$slots == null) return;
        mcc$refresh();
        mcc$slots = null;
        mcc$seen = null;
    }

    /** Entries of {@link #stackList} a mod replaced go to their slots. */
    public void mcc$writeBack() {
        if (mcc$slots == null) return;
        for (int i = 0; i < Math.min(stackList.length, mcc$seen.length); i++) {
            if (stackList[i] == mcc$seen[i]) continue;
            mcc$seen[i] = stackList[i];
            mcc$slots.setInventorySlotContents(i, stackList[i]);
        }
    }

    /** Brings the array and the slots together: what was written into the array first, then what the slots hold now. */
    public void mcc$refresh() {
        if (mcc$slots == null) return;
        mcc$writeBack();
        for (int i = 0; i < Math.min(stackList.length, mcc$seen.length); i++) stackList[i] = mcc$seen[i] = mcc$slots.getStackInSlot(i);
    }

    /** {@link #mcc$refresh}, also for an inventory on its own that a mod gave the player's own array. */
    private void mcc$sync() {
        if (mcc$slots != null) {
            mcc$refresh();
            return;
        }
        InventoryBaubles owner = player == null ? null : PlayerHandler.mcc$sharing(player.get(), this);
        if (owner != null) owner.mcc$refresh();
    }

    private EntityPlayer mcc$player() {
        return player == null ? null : player.get();
    }

    private void mcc$tellHandler() {
        if (eventHandler != null) eventHandler.onCraftMatrixChanged(this);
    }

    public Container getEventHandler() {
        return eventHandler;
    }

    public void setEventHandler(Container handler) {
        this.eventHandler = handler;
    }

    /**
     * Tells the player and everyone who sees him what the slot holds. Curios sends the stack by itself, but calls no bauble on a client; Baubles
     * Expanded's message does ({@link PacketSyncBauble}).
     */
    public void syncSlotToClients(int slot) {
        mcc$sync();
        if (PacketHandler.mcc$isOpen() && mcc$player() instanceof EntityPlayerMP owner) PacketHandler.sendToTracking(new PacketSyncBauble(owner, slot), owner, true);
    }

    @Override
    public int getSizeInventory() {
        return stackList.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        mcc$sync();
        return slot < 0 || slot >= stackList.length ? null : stackList[slot];
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack held = getStackInSlot(slot);
        if (held == null) return null;
        stackList[slot] = null;
        mcc$sync();
        return held;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ItemStack held = getStackInSlot(slot);
        if (held == null) return null;
        boolean all = ItemStack.mcc$get$stackSize(held) <= amount;
        ItemStack taken = all ? held : held.splitStack(amount);
        // Baubles called this also while its events were blocked
        if (taken != null && taken.getItem() instanceof IBauble bauble) bauble.onUnequipped(taken, mcc$player());
        if (all || ItemStack.mcc$get$stackSize(held) == 0) stackList[slot] = null;
        mcc$sync();
        mcc$tellHandler();
        syncSlotToClients(slot);
        return taken;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        ItemStack held = getStackInSlot(slot);
        if (slot < 0 || slot >= stackList.length) return;
        // Baubles cast the item unchecked; a Curios slot can hold a modern curio, which is not called
        if (!blockEvents && held != null && held.getItem() instanceof IBauble bauble) bauble.onUnequipped(held, mcc$player());
        stackList[slot] = stack;
        mcc$sync();
        if (!blockEvents && stack != null && mcc$player() != null && stack.getItem() instanceof IBauble bauble) bauble.onEquipped(stack, mcc$player());
        mcc$tellHandler();
        syncSlotToClients(slot);
    }

    @Override
    public String getInventoryName() {
        return "";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public void markDirty() {
        mcc$sync();
        EntityPlayer owner = mcc$player();
        if (owner != null && owner.inventory != null) owner.inventory.markDirty();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer p) {
        return true;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof IBauble bauble) || !bauble.canEquip(stack, mcc$player())) return false;
        return mcc$slots != null ? mcc$slots.isItemValidForSlot(slot, stack) : PlainBaubles.takes(slot, stack);
    }

    public void saveNBT(EntityPlayer player) {
        saveNBT(player.getEntityData());
    }

    public void saveNBT(NBTTagCompound tags) {
        mcc$sync();
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < stackList.length; i++) {
            if (stackList[i] == null) continue;
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            stackList[i].writeToNBT(entry);
            list.appendTag(entry);
        }
        tags.setTag("Baubles.Inventory", list);
    }

    public void readNBT(EntityPlayer player) {
        readNBT(player.getEntityData());
    }

    /** Sets the slots the list names and leaves the others, without calling any bauble. */
    public void readNBT(NBTTagCompound tags) {
        mcc$sync();
        NBTTagList list = tags.getTagList("Baubles.Inventory", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int slot = entry.getByte("Slot") & 255;
            ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
            if (stack != null && slot < stackList.length) stackList[slot] = stack;
        }
        mcc$sync();
    }

    public void dropItems(ArrayList<EntityItem> drops) {
        EntityPlayer owner = mcc$player();
        if (owner != null) mcc$drop(drops, owner, false, slot -> true);
    }

    /** Adds the worn stacks to {@code drops} as items lying at the entity, and empties the slots without calling any bauble. Soul bound ones stay. */
    public void dropItemsAt(ArrayList<EntityItem> drops, Entity at) {
        mcc$drop(drops, at, true, slot -> true);
    }

    /** {@link #dropItemsAt} for some slots. */
    public void mcc$dropAt(ArrayList<EntityItem> drops, Entity at, java.util.function.IntPredicate slots) {
        mcc$drop(drops, at, true, slots);
    }

    private void mcc$drop(ArrayList<EntityItem> drops, Entity at, boolean keepsBound, java.util.function.IntPredicate slots) {
        mcc$sync();
        World world = Entity.mcc$get$worldObj(at);
        for (int i = 0; i < stackList.length; i++) {
            if (stackList[i] == null || !slots.test(i) || keepsBound && ItemStackHelper.isSoulBound(stackList[i])) continue;
            EntityItem item = new EntityItem(world, Entity.mcc$get$posX(at), Entity.mcc$get$posY(at) + at.getEyeHeight(), Entity.mcc$get$posZ(at), stackList[i].copy());
            EntityItem.mcc$set$delayBeforeCanPickup(item, 40);
            float speed = world.rand.nextFloat() * 0.5F;
            float angle = world.rand.nextFloat() * (float) Math.PI * 2.0F;
            Entity.mcc$set$motionX(item, -MathHelper.sin(angle) * speed);
            Entity.mcc$set$motionZ(item, MathHelper.cos(angle) * speed);
            Entity.mcc$set$motionY(item, 0.2F);
            drops.add(item);
            stackList[i] = null;
            syncSlotToClients(i);
        }
        mcc$sync();
    }
}
