package legacyconnector.v1_7_10.net.minecraft.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ComponentCarrier;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EnchantmentTags;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemTags1710;

/**
 * Legacy item stack as a <em>live view</em> over a modern {@link net.minecraft.world.item.ItemStack}.
 *
 * <p>1.7.10 code mutates stacks through public fields ({@code stack.stackSize--}). Those fields are declared here
 * so legacy code links, but the loader rewrites every access to the {@code mcc$get$/mcc$set$} accessors below,
 * which read and write the modern stack - so decrementing a stack taken from a player's inventory really
 * decrements it. Shim code itself must use {@link #mcc$count()} / {@link #mcc$setCount(int)}.</p>
 *
 * <p>Metadata/damage: for damageable items the legacy damage is the modern {@code DAMAGE} component; for items
 * with subtypes it selects the flattened modern item variant (or the {@code legacyconnector:legacy_meta} component for
 * subtypes that were never registered as variants). NBT lives in the {@code CUSTOM_DATA} component.</p>
 */
@com.google.gson.annotations.JsonAdapter(org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyGson1710.ItemStackAdapter.class)
public final class ItemStack {
    /** The "#.###" format vanilla uses for attribute values in tooltips (mods reflect it by its SRG name). */
    public static final java.text.DecimalFormat field_111284_a = new java.text.DecimalFormat("#.###");

    /** Phantom: accesses are redirected to {@link #mcc$get$stackSize}. */
    @Deprecated
    public int stackSize;
    /** Phantom: accesses are redirected to {@link #mcc$get$stackTagCompound}. */
    @Deprecated
    public NBTTagCompound stackTagCompound;
    /** Phantom: accesses are redirected to {@link #mcc$get$itemDamage}. */
    @Deprecated
    public int itemDamage;
    public int animationsToGo;

    private net.minecraft.world.item.ItemStack mcc$stack;
    private Item mcc$item;
    /** Set for views of a modern stack someone else holds (a slot's); their modern stack is never replaced. */
    private boolean mcc$wrapped;
    private NBTTagCompound mcc$tagView;
    private TagBase mcc$tagBase;
    /** The components and item {@link #mcc$tagView} (null: no tag) was last found right for; null when not known. */
    private net.minecraft.core.component.DataComponentPatch mcc$tagPatch;
    private net.minecraft.world.item.Item mcc$tagItem;
    /** Enchantments were written while there was no world: they become the modern ones when the stack is next used in one. */
    private boolean mcc$enchantmentsWait;

    public ItemStack(Block block) {
        this(block, 1);
    }

    public ItemStack(Block block, int count) {
        this(block, count, 0);
    }

    public ItemStack(Block block, int count, int meta) {
        this(Item.mcc$ofBlock(block), count, meta);
        if (mcc$item == null && block != null) {
            // 1.5.2 and 1.6.4 stacks held the block's id and bound the item when used, so mods build recipe results from blocks they register later
            mcc$deferredBlock = block;
            mcc$defer(() -> Item.mcc$ofBlock(block), count, meta);
        }
    }

    /**
     * {@code new ItemStack(id, count, damage)} of 1.6.4 and older; no 1.7.10 mod can call it. The stack held only the number there, so a mod could build the
     * recipes of a block before it made the block: a number nobody has yet is asked for again when the stack is used.
     */
    public ItemStack(int id, int count, int damage) {
        this(legacyconnector.v1_6_4.net.minecraft.util.Ids.item(id), count, damage);
        if (mcc$item == null && id > 0) {
            mcc$deferredId = id;
            mcc$defer(legacyconnector.v1_6_4.net.minecraft.util.Ids.later(id), count, damage);
        }
    }

    private void mcc$defer(java.util.function.Supplier<Item> item, int count, int meta) {
        mcc$deferredItem = item;
        mcc$deferredCount = count;
        mcc$deferredMeta = meta;
    }

    /** Asks for the item that did not exist when the stack was made (see {@link #mcc$resolveDeferred}); null once the stack has one. */
    private java.util.function.Supplier<Item> mcc$deferredItem;
    /** What the stack was made from: the block, or the bare number. */
    private Block mcc$deferredBlock;
    private int mcc$deferredId;
    private int mcc$deferredCount;
    private int mcc$deferredMeta;

    /** The block of a stack whose item does not exist yet (the block was not registered): its id is the block's id in 1.4.7 to 1.6.4. */
    public Block mcc$pendingBlock() {
        return mcc$deferredBlock;
    }

    /** The number of a stack made from a number nobody had yet, or 0. */
    public int mcc$pendingId() {
        return mcc$deferredId;
    }

    /** Whether the stack still waits for its item: a mod of 1.6.4 or older made it before the block or item. */
    public boolean mcc$pending() {
        if (mcc$item == null && mcc$deferredItem != null) mcc$resolveDeferred();
        return mcc$deferredItem != null;
    }

    private void mcc$forgetDeferred() {
        mcc$deferredItem = null;
        mcc$deferredBlock = null;
        mcc$deferredId = 0;
    }

    /** Binds the item of a stack made from a block or a number that had none yet, once the item exists. */
    private void mcc$resolveDeferred() {
        if (mcc$deferredItem == null) return;
        Item item = mcc$deferredItem.get();
        if (item == null) return;
        mcc$forgetDeferred();
        mcc$item = item;
        mcc$stack = ItemBridge.toModern(item, mcc$deferredCount, Math.max(0, mcc$deferredMeta));
        // a tag set while there was no item yet: Forestry tells its farm blocks of different materials apart by it (#382)
        NBTTagCompound tag = mcc$looseTag;
        if (tag != null) {
            mcc$looseTag = null;
            setTagCompound(tag);
        }
    }

    public ItemStack(Item item) {
        this(item, 1);
    }

    public ItemStack(Item item, int count) {
        this(item, count, 0);
    }

    public ItemStack(Item item, int count, int meta) {
        this.mcc$item = item;
        this.mcc$stack = ItemBridge.toModern(item, count, Math.max(0, meta)); // 1.7.10 clamps a negative damage to 0 (Traincraft's NEI handler loops forever on a damage of -1)
        // A stack of size 0 is the empty modern stack, which has no damage: mods that name their subtypes build "new ItemStack(block, 0, meta)" keys
        // for LanguageRegistry.addName (Xycraft), and every subtype got the damage 0 name.
        if (count <= 0 && meta > 0) mcc$emptiedMeta = meta;
        mcc$countedOut = count <= 0;
        if (item != null && count > 0 && mcc$stack.isEmpty()) {
            ItemBridge.noteNoModernItem(item, meta);
            mcc$bare = mcc$stack;
            mcc$bareCount = count;
            if (meta > 0) mcc$emptiedMeta = meta;
        }
        // the wildcard (OreDictionary.WILDCARD_VALUE) is no brewing value: it stays the wildcard (Thaumcraft's aspect lookup of
        // new ItemStack(potion, 1, 32767) read back another value and recursed until the stack overflowed)
        if (meta >= 0 && meta != Short.MAX_VALUE && mcc$stack.is(net.minecraft.world.item.Items.POTION)) {
            // a 1.7.10 potion is a damage value (the brewing bits): the modern potion with those effects
            var potion = org.kylebeep.legacyconnector.v1_7_10.bridge.Brewing1710.stackOf(meta);
            if (!potion.isEmpty()) {
                potion.setCount(mcc$stack.getCount());
                mcc$stack = potion;
            }
        }
    }

    private ItemStack(net.minecraft.world.item.ItemStack modern, Item legacy) {
        this.mcc$stack = modern;
        this.mcc$item = legacy;
    }

    /**
     * For stacks that cannot keep their view (no mixin runs in a unit test): the views wrapped on this thread, as modern/view pairs in a
     * direct-mapped table of {@link #RECENT_SIZE} slots (by identity hash). A table alone does not keep one object per stack: another stack
     * of the same slot throws the view out, and a mod that compares the held stack by identity (a bag's container) then saw another one.
     */
    private static final int RECENT_SIZE = 64;
    private static final ThreadLocal<Object[]> RECENT = new org.kylebeep.legacyconnector.core.WorldLocal<>(() -> new Object[RECENT_SIZE * 2], true);

    /**
     * Wraps a modern stack without copying. Returns null for empty stacks (legacy code expects null), except for a stack legacy code
     * just decremented to 0 through a view of it: 1.7.10 kept that object in the slot until the caller removed it, and mods fetch it
     * again to check ({@code player.getCurrentEquippedItem().stackSize--; if (player.getCurrentEquippedItem().stackSize == 0)},
     * Thaumcraft's pedestal), so the same view comes back with stackSize 0. A stack wrapped again while its last view still views it
     * gets that view back (one legacy object per stack, as in 1.7.10).
     */
    public static ItemStack mcc$wrap(net.minecraft.world.item.ItemStack modern) {
        if (modern == null) return null;
        // the view is kept in the modern stack, as long as the stack lives
        var holder = (Object) modern instanceof org.kylebeep.legacyconnector.core.LegacyViewHolder h ? h : null;
        Object[] recent = holder == null ? RECENT.get() : null;
        int at = holder == null ? (System.identityHashCode(modern) & (RECENT_SIZE - 1)) * 2 : 0;
        ItemStack known = holder != null ? (ItemStack) holder.legacyconnector$view1710()
                : recent[at] == modern ? (ItemStack) recent[at + 1] : null;
        if (modern.isEmpty()) {
            if (modern == net.minecraft.world.item.ItemStack.EMPTY || modern.getCount() != 0) return null;
            return known;
        }
        // still a view of this stack (setItem, setItemDamage or readFromNBT can make a view take another modern stack)
        if (known != null && known.mcc$stack == modern) return known;
        ItemStack view = new ItemStack(modern, ItemBridge.legacyItemOf(modern));
        view.mcc$wrapped = true;
        // a book of an earlier version of the layer may have its text in the tag only: it opens with it
        if (modern.is(net.minecraft.world.item.Items.WRITTEN_BOOK)) ItemTags1710.adopt(modern);
        if (holder != null) {
            holder.legacyconnector$view1710(view);
        } else {
            recent[at] = modern;
            recent[at + 1] = view;
        }
        return view;
    }

    /**
     * Whether old code made this stack a stack of 0 itself (counted down, or made with no items). 1.7.10 left such a stack where it was until the code that
     * counted put null there; a stack the game itself used up was gone at once.
     */
    private boolean mcc$countedOut;

    /** Whether the game used this stack up: in 1.7.10 the slot it lay in was empty then. */
    public boolean mcc$usedUpByGame() {
        return !mcc$countedOut && mcc$deferredItem == null && !mcc$hasNoModernItem() && mcc$stack != null
                && mcc$stack != net.minecraft.world.item.ItemStack.EMPTY && mcc$stack.isEmpty();
    }

    /**
     * What old code finds in a slot the game keeps (a chest, a crafting grid, armour): {@link #mcc$wrap}, but nothing for a stack the game used up. The modern
     * game leaves the used-up stack in the slot, and whoever had seen it before found a stack of 0 there.
     */
    public static ItemStack mcc$inSlot(net.minecraft.world.item.ItemStack modern) {
        ItemStack view = mcc$wrap(modern);
        return view != null && view.mcc$usedUpByGame() ? null : view;
    }

    /** What a stack used up to 0 was: a view of a copy, counted down, that still knows its item, damage and tag. */
    public static ItemStack mcc$emptied(net.minecraft.world.item.ItemStack original) {
        ItemStack stack = mcc$wrap(original.copy());
        if (stack != null) stack.mcc$setCount(0);
        return stack;
    }

    /** Modern stack backing this view (shared, not a copy). */
    public net.minecraft.world.item.ItemStack mcc$modern() {
        if (mcc$deferredItem != null) mcc$resolveDeferred();
        if (!mcc$wrapped) mcc$stack = ItemBridge.upgradeVariant(mcc$item, mcc$stack);
        if (mcc$enchantmentsWait && EnchantmentTags.ready()) {
            mcc$enchantmentsWait = false;
            ItemTags1710.adopt(mcc$stack);
        }
        return mcc$stack;
    }

    /** The item of the modern stack as it stands, before {@link #mcc$modern} looks for the subtype it may have become; null while the stack's own item is not known. */
    public net.minecraft.world.item.Item mcc$modernItemNow() {
        return mcc$deferredItem != null || mcc$stack == null ? null : mcc$stack.getItem();
    }

    public static net.minecraft.world.item.ItemStack mcc$toModern(ItemStack legacy) {
        return legacy == null ? net.minecraft.world.item.ItemStack.EMPTY : legacy.mcc$modern();
    }

    /**
     * {@code decrStackSize} over one of the game's own inventories. 1.7.10 left nothing in a slot it emptied; the modern game leaves the used-up stack there, which
     * the old code would still find as a stack of 0.
     */
    public static ItemStack mcc$take(net.minecraft.world.Container from, int slot, int amount) {
        net.minecraft.world.item.ItemStack taken = from.removeItem(slot, amount);
        if (taken.isEmpty()) return null;
        net.minecraft.world.item.ItemStack left = from.getItem(slot);
        if (left != net.minecraft.world.item.ItemStack.EMPTY && left.isEmpty()) from.setItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
        return mcc$wrap(taken);
    }

    // ------------------------------------------------------------------ virtual fields

    public static int mcc$get$stackSize(ItemStack s) {
        return s.mcc$pending() ? s.mcc$deferredCount : s.mcc$count();
    }

    public static void mcc$set$stackSize(ItemStack s, int value) {
        if (s.mcc$pending()) s.mcc$deferredCount = value;
        else s.mcc$setCount(value);
    }

    public static int mcc$get$itemDamage(ItemStack s) {
        return s.mcc$legacyDamage(); // the field itself, as the Forge hooks' defaults read it
    }

    public static void mcc$set$itemDamage(ItemStack s, int value) {
        s.mcc$setLegacyDamage(value);
    }

    public static NBTTagCompound mcc$get$stackTagCompound(ItemStack s) {
        return s.getTagCompound();
    }

    public static void mcc$set$stackTagCompound(ItemStack s, NBTTagCompound tag) {
        s.setTagCompound(tag);
    }

    /**
     * The modern stack of a stack whose item the game has none for: always empty, while the 1.7.10 stack had a size. It is kept here, since mods divide by the
     * size of every stack they recorded (recipes made of what an item was crafted from). Holds only while that is still the stack's modern stack.
     */
    private net.minecraft.world.item.ItemStack mcc$bare;
    private int mcc$bareCount;

    private boolean mcc$hasNoModernItem() {
        return mcc$bare != null && mcc$bare == mcc$stack;
    }

    public int mcc$count() {
        return mcc$hasNoModernItem() ? mcc$bareCount : mcc$stack.getCount();
    }

    /** A modern copy of this stack that is not empty: one item where the stack is used up. */
    public net.minecraft.world.item.ItemStack mcc$asOne() {
        var modern = mcc$modern();
        if (modern == net.minecraft.world.item.ItemStack.EMPTY || modern.getCount() > 0) return modern.copy();
        int count = modern.getCount();
        modern.setCount(1);
        try {
            return modern.copy();
        } finally {
            modern.setCount(count);
        }
    }

    public void mcc$setCount(int count) {
        if (mcc$hasNoModernItem()) {
            mcc$bareCount = count;
            return;
        }
        if (count <= 0 && mcc$stack.isEmpty()) return; // whoever used it up before did that
        mcc$countedOut = count <= 0;
        if (count <= 0) {
            // A modern stack of 0 reads as empty: no components, no item. 1.7.10 kept the tag and damage of a stack used up
            // to 0, and mods read them afterwards (Witchery's thrown brew keeps the bottle it was thrown from, decremented to
            // 0 in survival, and applies its effects from the bottle's tag on impact). Keep them on this view.
            mcc$looseTag = getTagCompound();
            mcc$emptiedMeta = getItemDamage();
        }
        boolean wasEmpty = mcc$stack.isEmpty();
        mcc$stack.setCount(count);
        if (wasEmpty && mcc$looseTagSet && !mcc$stack.isEmpty()) {
            // a tag assigned while the count was 0, before the count was raised again
            NBTTagCompound tag = mcc$looseTag;
            mcc$looseTag = null;
            mcc$looseTagSet = false;
            setTagCompound(tag);
        }
    }

    /**
     * This stack is the ore block shown for an iron or gold ore's drop, which is raw metal in the game ({@code OldOreDrops}). Copies and splits keep
     * the mark, and a dropped item made of a stack that still is that ore is the raw metal.
     */
    public boolean mcc$shownAsOre;

    /** The modern stack to put into the world for this one: the raw metal for an ore block that only stands for it, else the stack itself. */
    public static net.minecraft.world.item.ItemStack mcc$dropped(ItemStack stack) {
        net.minecraft.world.item.ItemStack modern = mcc$toModern(stack);
        return stack != null && stack.mcc$shownAsOre ? org.kylebeep.legacyconnector.core.OldOreDrops.asNow(modern) : modern;
    }

    /** The damage this view had when legacy code took its count to 0 (see {@link #mcc$setCount}); -1 otherwise. */
    private int mcc$emptiedMeta = -1;

    // ------------------------------------------------------------------ identity

    public Item getItem() {
        if (mcc$item == null && mcc$deferredItem != null) mcc$resolveDeferred();
        return mcc$item;
    }

    /**
     * A stack counted down to 0 is still the slot's stack to 1.7.10, and mods turn it into another item from there
     * ({@code if (--stack.stackSize <= 0) { stack.itemID = written; stack.stackSize = 1; }}: a paper that becomes a written one). A modern stack of 0
     * hides its item and components, so it is counted as 1 meanwhile; without that the view got a stack of its own and the slot never changed.
     */
    public void setItem(Item item) {
        mcc$forgetDeferred();
        int count = mcc$count(), meta = getItemDamage();
        boolean usedUp = count <= 0 && mcc$stack != net.minecraft.world.item.ItemStack.EMPTY;
        if (usedUp) mcc$stack.setCount(1);
        try {
            mcc$become(item, usedUp ? 1 : count, meta);
        } finally {
            if (usedUp && mcc$stack != net.minecraft.world.item.ItemStack.EMPTY) mcc$stack.setCount(count);
        }
    }

    private void mcc$become(Item item, int count, int meta) {
        net.minecraft.world.item.ItemStack replacement = ItemBridge.toModern(item, count, meta);
        if (!mcc$stack.isEmpty() && !replacement.isEmpty()) {
            // the stack keeps its tag and other components (IC2 swaps a battery between its empty and charged item and the charge stays)
            Integer storedMeta = replacement.get(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta());
            replacement.applyComponents(mcc$stack.getComponentsPatch());
            if (storedMeta != null) replacement.set(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta(), storedMeta);
            else replacement.remove(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta());
        }
        if (mcc$wrapped && !mcc$stack.isEmpty() && !replacement.isEmpty()) {
            // a view of the stack a slot holds: change that stack, as 1.7.10 did (the slot keeps no copy)
            ItemBridge.adoptInPlace(mcc$stack, replacement);
            this.mcc$item = item;
            return;
        }
        this.mcc$item = item;
        this.mcc$stack = replacement;
    }

    /** Inside this stack's own Item damage hook: a hook that reads the stack's damage gets the field (no endless recursion). */
    private boolean mcc$inDamageHook;
    /** The last damage set on this view was more than its modern stack holds: that stops at its own maximum, so the value itself cannot tell. */
    private boolean mcc$wornPast;

    /**
     * Forge 1.7.10: the item's {@code getDamage(stack)}, so items that keep their wear elsewhere (an energy tool's charge) answer it.
     * {@link #mcc$legacyDamage} is the stored value the hook's default returns.
     */
    public int getItemDamage() {
        if (mcc$item == null || mcc$inDamageHook) return mcc$legacyDamage();
        mcc$inDamageHook = true;
        try {
            return mcc$item.getDamage(this);
        } finally {
            mcc$inDamageHook = false;
        }
    }

    /** The stored damage or metadata (1.7.10's itemDamage field). */
    public int mcc$legacyDamage() {
        if (mcc$pending()) return Math.max(0, mcc$deferredMeta);
        if (mcc$emptiedMeta >= 0 && mcc$stack.isEmpty()) return mcc$emptiedMeta;
        return ItemBridge.legacyDamage(mcc$item, mcc$stack);
    }

    public int getItemDamageForDisplay() {
        if (mcc$item == null || mcc$inDamageHook) return mcc$legacyDamage();
        mcc$inDamageHook = true;
        try {
            return mcc$item.getDisplayDamage(this);
        } finally {
            mcc$inDamageHook = false;
        }
    }

    /** Forge 1.7.10: the item's {@code setDamage(stack, damage)}, so items that turn wear into a drained charge do. */
    public void setItemDamage(int damage) {
        if (mcc$item == null || mcc$inDamageHook) {
            mcc$setLegacyDamage(damage);
            return;
        }
        mcc$inDamageHook = true;
        try {
            mcc$item.setDamage(this, damage);
        } finally {
            mcc$inDamageHook = false;
        }
    }

    /** 1.7.10's {@code getItemDamage() > getMaxDamage()} of a container item: true when crafting wore it out. */
    public boolean mcc$brokenByCrafting() {
        return isItemStackDamageable() && mcc$pastMaximum();
    }

    /**
     * 1.7.10's {@code getItemDamage() > getMaxDamage()}, asked after a write. A modern stack that stops at the same maximum (the game's own tools) cannot
     * hold more: there the write itself tells, unless the item's class answers something else than what is stored.
     */
    private boolean mcc$pastMaximum() {
        int damage = getItemDamage(), max = getMaxDamage();
        return damage > max || mcc$wornPast && damage == max && mcc$legacyDamage() == damage;
    }

    /**
     * The end of 1.7.10's {@code attemptDamageItem}: sets the damage and reads it again, true when it is past the maximum now. An item that stops at its
     * maximum, or pays with something else, is not.
     */
    public boolean mcc$wearTo(long damage) {
        mcc$wornPast = false;
        setItemDamage(Math.clamp(damage, Integer.MIN_VALUE, Integer.MAX_VALUE)); // a huge amount wrapped negative and repaired the item
        return mcc$pastMaximum();
    }

    /** 1.7.10's {@code itemDamage = 0} after a break: the field, without asking the item. A stack used up is counted as 1 meanwhile, as in {@link #setItem}. */
    public void mcc$clearDamage() {
        int count = mcc$count();
        boolean usedUp = count <= 0 && !mcc$pending() && mcc$stack != net.minecraft.world.item.ItemStack.EMPTY;
        if (usedUp) mcc$stack.setCount(1);
        try {
            mcc$setLegacyDamage(0);
        } finally {
            if (usedUp && mcc$stack != net.minecraft.world.item.ItemStack.EMPTY) mcc$stack.setCount(count);
        }
        if (mcc$emptiedMeta >= 0) mcc$emptiedMeta = 0;
    }

    /** Forgets an earlier write past the maximum, before the item is asked for its container item. */
    public void mcc$resetWear() {
        mcc$wornPast = false;
    }

    /** Stores damage or metadata (1.7.10's itemDamage field). */
    public void mcc$setLegacyDamage(int damage) {
        mcc$wornPast = false;
        if (mcc$pending()) {
            // a stack of a block with no item yet keeps its metadata for when it binds (Thermal Expansion's sawmill sets it per Forestry log, #382)
            mcc$deferredMeta = Math.max(0, damage);
            return;
        }
        net.minecraft.world.item.ItemStack result = ItemBridge.withLegacyDamage(mcc$item, mcc$stack, Math.max(0, damage));
        mcc$wornPast = damage > 0 && damage != Short.MAX_VALUE && result.isDamageableItem() && result.getDamageValue() < damage;
        if (mcc$wrapped && result != mcc$stack && !mcc$stack.isEmpty() && !result.isEmpty()) {
            // another subtype of a stack a slot holds: the slot's stack becomes it (a copy would leave the slot unchanged)
            ItemBridge.adoptInPlace(mcc$stack, result);
            return;
        }
        mcc$stack = result;
    }

    public int mcc$rawDamage() {
        return mcc$stack.getDamageValue();
    }

    public void mcc$setRawDamage(int damage) {
        mcc$stack.setDamageValue(damage);
    }

    public int getMaxDamage() {
        return mcc$item == null ? 0 : mcc$item.getMaxDamage(this);
    }

    public boolean isItemStackDamageable() {
        // the maximum of this stack (Forge: an item may keep it in the stack's tag and set none for itself). Subtypes are not asked for, as in 1.7.10:
        // an item with both counts its wear in the same number, or its class keeps it elsewhere
        return mcc$item != null && !mcc$stack.has(DataComponents.UNBREAKABLE) && mcc$item.getMaxDamage(this) > 0;
    }

    public boolean isItemDamaged() {
        if (!isItemStackDamageable()) return false;
        if (mcc$inDamageHook) return mcc$legacyDamage() > 0;
        mcc$inDamageHook = true;
        try {
            return mcc$item.isDamaged(this);
        } finally {
            mcc$inDamageHook = false;
        }
    }

    public boolean getHasSubtypes() {
        return mcc$item != null && mcc$item.getHasSubtypes();
    }

    public int getMaxStackSize() {
        return mcc$item == null ? 64 : mcc$item.getItemStackLimit(this);
    }

    public boolean isStackable() {
        return getMaxStackSize() > 1 && (!isItemStackDamageable() || !isItemDamaged());
    }

    public boolean attemptDamageItem(int amount, Random random) {
        if (!isItemStackDamageable()) return false;
        if (amount > 0) {
            // each point on its own, as 1.7.10, up to a number that ends (a huge amount asked billions of times)
            int unbreaking = legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(
                    legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.unbreaking.effectId, this);
            if (unbreaking > 0) {
                amount = org.kylebeep.legacyconnector.core.LargeHits.left(amount, points -> {
                    int taken = 0;
                    for (int i = 0; i < points; i++) {
                        if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.sparesPoint(this, unbreaking, random)) taken++;
                    }
                    return taken;
                });
            }
            if (amount <= 0) return false;
        }
        // all of it: an item that pays with energy pays for each point
        return mcc$wearTo((long) getItemDamage() + amount);
    }

    public void damageItem(int amount, EntityLivingBase entity) {
        if (entity instanceof EntityPlayer player && player.capabilities.mcc$creative()) return;
        if (isItemStackDamageable() && attemptDamageItem(amount, entity.getRNG())) {
            entity.renderBrokenItemStack(this);
            net.minecraft.world.item.Item broken = mcc$modern().getItem();
            mcc$setCount(mcc$count() - 1);
            if (entity instanceof EntityPlayer player) {
                // the "times broken" statistic (1.7.10 had one for each item with durability and no subtypes)
                if (mcc$item != null && mcc$item.isDamageable() && player.mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) {
                    sp.awardStat(net.minecraft.stats.Stats.ITEM_BROKEN.get(broken));
                }
                if (mcc$count() == 0 && mcc$item instanceof ItemBow) player.mcc$destroyCurrentEquippedItem(this);
            }
            if (mcc$count() < 0) mcc$setCount(0);
            mcc$clearDamage();
        }
    }

    // ------------------------------------------------------------------ NBT

    /**
     * 1.7.10 kept a stack's tag apart from its item. A stack with no usable modern item (the item is null or was never
     * registered) is empty in the modern game and cannot hold components, so a tag set on it is kept here.
     */
    private NBTTagCompound mcc$looseTag;
    /** {@link #mcc$looseTag} was assigned while the stack was empty (not kept from before it was used up). */
    private boolean mcc$looseTagSet;

    public boolean hasTagCompound() {
        // As 1.7.10: a stack whose tag was assigned an (empty) compound has one. Code such as
        // "if (!stack.hasTagCompound()) stack.stackTagCompound = new NBTTagCompound();" relies on it.
        return getTagCompound() != null;
    }

    public NBTTagCompound getTagCompound() {
        if (mcc$stack.isEmpty()) {
            mcc$forgetTag();
            return mcc$looseTag;
        }
        // asked for very often
        if (!(mcc$enchantmentsWait && EnchantmentTags.ready()) && mcc$unchanged()) return mcc$tagView;
        ItemTags1710.adopt(mcc$stack);
        mcc$enchantmentsWait = !EnchantmentTags.ready() && EnchantmentTags.waiting(mcc$stack);
        if (mcc$tagView == null || mcc$tagItem != mcc$stack.getItem() || !mcc$tagBase.matches(mcc$stack)) {
            CustomData data = mcc$stack.get(DataComponents.CUSTOM_DATA);
            CompoundTag shown = ItemTags1710.PARTS.show(mcc$stack, data == null ? new CompoundTag() : data.copyTag());
            var extra = ComponentCarrier.extra(mcc$stack);
            var carried = extra == null ? null : ComponentCarrier.encode(extra);
            if (carried != null) shown.put(ComponentCarrier.KEY, carried);
            mcc$forgetTag();
            if (data != null || !shown.isEmpty()) {
                mcc$tagView = new NBTTagCompound(shown);
                mcc$tagBase = new TagBase(false);
                mcc$listen(mcc$tagView, mcc$tagBase);
                mcc$tagBase.saw(mcc$stack, shown);
            }
        }
        mcc$tagPatch = mcc$stack.getComponentsPatch();
        mcc$tagItem = mcc$stack.getItem();
        return mcc$tagView;
    }

    /**
     * What a legacy tag of this stack last matched. The same stack may be written through another legacy stack object or by the game, so a later write of
     * the tag puts only those keys on the stack that differ from this.
     */
    private static final class TagBase {
        /** The tag was assigned whole and not written yet: it replaces the stack's data. */
        boolean whole;
        CustomData data;
        net.minecraft.core.component.DataComponentPatch extra;
        net.minecraft.nbt.Tag carried;
        /** The components the tag shows as keys, and the values it showed. */
        Object[] sources;
        net.minecraft.nbt.Tag[] values;

        TagBase(boolean whole) {
            this.whole = whole;
        }

        /** The tag and the stack say the same now. */
        void saw(net.minecraft.world.item.ItemStack stack, CompoundTag tag) {
            whole = false;
            data = stack.get(DataComponents.CUSTOM_DATA);
            extra = ComponentCarrier.extra(stack);
            net.minecraft.nbt.Tag now = tag.get(ComponentCarrier.KEY);
            carried = now == null ? null : now.copy();
            sources = ItemTags1710.PARTS.sources(stack);
            values = ItemTags1710.PARTS.values(stack, tag);
        }

        boolean matches(net.minecraft.world.item.ItemStack stack) {
            return stack.get(DataComponents.CUSTOM_DATA) == data && java.util.Arrays.equals(ItemTags1710.PARTS.sources(stack), sources)
                    && java.util.Objects.equals(ComponentCarrier.extra(stack), extra);
        }
    }

    private void mcc$listen(NBTTagCompound tag, TagBase base) {
        tag.mcc$setChangeListener(() -> mcc$writeTag(tag, base));
    }

    private void mcc$forgetTag() {
        mcc$tagView = null;
        mcc$tagBase = null;
        mcc$tagPatch = null;
    }

    public void setTagCompound(NBTTagCompound tag) {
        if (tag == null) {
            mcc$stack.remove(DataComponents.CUSTOM_DATA);
            // what the tag shows was in the tag; what 1.7.10 cannot name was never the mod's to take away
            if (!mcc$stack.isEmpty()) ItemTags1710.PARTS.clear(mcc$stack);
            mcc$enchantmentsWait = false;
            mcc$forgetTag();
            mcc$looseTag = null;
            mcc$looseTagSet = false;
            return;
        }
        if (mcc$stack.isEmpty()) {
            mcc$looseTag = tag;
            mcc$looseTagSet = true;
            return;
        }
        // a tag assigned whole replaces the stack's data; its later edits merge like a view's. The stack's own tag put back after an edit is a view's edit.
        TagBase base = tag == mcc$tagView && mcc$tagBase != null ? mcc$tagBase : new TagBase(true);
        mcc$listen(tag, base);
        mcc$writeTag(tag, base);
    }

    /**
     * Writes a legacy tag back into the stack: the keys it shows components as go to those components, the rest to the custom data. When the stack changed
     * since the tag last matched it ({@code base}: written through another legacy stack object, or by modern code such as the anvil), only the keys this
     * tag changed are written onto the current state, and the tag is brought up to date, so a tag a mod held on to does not undo the others' changes (an
     * item's random modifiers rolled once and marked done were lost to such a write and rolled again).
     */
    private void mcc$writeTag(NBTTagCompound tag, TagBase base) {
        var parts = ItemTags1710.PARTS;
        CompoundTag shown = tag.mcc$modern();
        boolean stale = !base.whole && !(base == mcc$tagBase && mcc$unchanged()) && !base.matches(mcc$stack);
        CustomData current = mcc$stack.get(DataComponents.CUSTOM_DATA);
        // the components the legacy tag carried go back where they came from (see ComponentCarrier)
        var carried = shown.get(ComponentCarrier.KEY);
        boolean applies = carried != null && (base.whole || !carried.equals(base.carried));
        var applied = applies ? ComponentCarrier.apply(mcc$stack, carried) : null;

        CompoundTag raw = parts.strip(mcc$stack, shown);
        if (carried != null) {
            if (raw == shown) raw = shown.copy();
            raw.remove(ComponentCarrier.KEY);
        }
        boolean special = raw != shown;
        if (stale && current != base.data) {
            raw = mcc$merge(base.data == null ? new CompoundTag() : parts.strip(mcc$stack, base.data.copyTag()), raw,
                    current == null ? new CompoundTag() : parts.strip(mcc$stack, current.copyTag()));
        } else if (raw == shown) {
            raw = shown.copy();
        }
        // the enchantments of a carried component join those of the tag's own list
        boolean[] own = parts.write(mcc$stack, shown, base.whole || applies ? null : base.values, applied, current == null ? null : current.getUnsafe(), raw);
        if (special && raw.isEmpty()) mcc$stack.remove(DataComponents.CUSTOM_DATA);
        else mcc$stack.set(DataComponents.CUSTOM_DATA, CustomData.of(raw));
        mcc$enchantmentsWait = !EnchantmentTags.ready() && EnchantmentTags.waiting(mcc$stack);

        if (stale) mcc$bringUp(shown, raw, own);
        // a mod's own key on an unchanged stack (a charge counted every tick): nothing but the custom data is different. A potion's value is in there too.
        if (!stale && !applies && !base.whole && !com.google.common.primitives.Booleans.contains(own, true) && !mcc$stack.has(DataComponents.POTION_CONTENTS)) {
            base.data = mcc$stack.get(DataComponents.CUSTOM_DATA);
            mcc$tagIs(tag, base);
            return;
        }
        if (!base.whole) {
            var extra = ComponentCarrier.extra(mcc$stack);
            if (!java.util.Objects.equals(extra, base.extra)) {
                var now = extra == null ? null : ComponentCarrier.encode(extra);
                if (now != null) shown.put(ComponentCarrier.KEY, now);
                else shown.remove(ComponentCarrier.KEY);
            }
        }
        base.saw(mcc$stack, shown);
        mcc$tagIs(tag, base);
    }

    private void mcc$tagIs(NBTTagCompound tag, TagBase base) {
        mcc$tagView = tag;
        mcc$tagBase = base;
        mcc$tagPatch = mcc$stack.getComponentsPatch();
        mcc$tagItem = mcc$stack.getItem();
    }

    /** Whether the stack is as {@link #mcc$tagView} was last found right for. A stack's patch is the same map until a component is written: two references. */
    private boolean mcc$unchanged() {
        return mcc$tagPatch != null && mcc$tagItem == mcc$stack.getItem() && mcc$stack.getComponentsPatch().equals(mcc$tagPatch);
    }

    /** Brings a tag a mod holds up to the stack's state, in place; the parts it wrote itself ({@code own}) stay the mod's objects. */
    private void mcc$bringUp(CompoundTag shown, CompoundTag raw, boolean[] own) {
        CompoundTag wanted = ItemTags1710.PARTS.strip(mcc$stack, raw), held = ItemTags1710.PARTS.strip(mcc$stack, shown);
        for (String k : wanted.getAllKeys()) {
            net.minecraft.nbt.Tag now = wanted.get(k), was = held.get(k);
            if (java.util.Objects.equals(was, now)) continue;
            if (now instanceof CompoundTag from && shown.get(k) instanceof CompoundTag to && k.equals("display")) {
                CompoundTag had = was instanceof CompoundTag c ? c : new CompoundTag();
                for (String part : new java.util.ArrayList<>(had.getAllKeys())) if (!from.contains(part)) to.remove(part);
                for (String part : from.getAllKeys()) if (!java.util.Objects.equals(had.get(part), from.get(part))) to.put(part, from.get(part).copy());
            } else {
                shown.put(k, now.copy());
            }
        }
        for (String k : new java.util.ArrayList<>(held.getAllKeys())) {
            if (k.equals(ComponentCarrier.KEY) || wanted.contains(k)) continue;
            if (held.get(k) instanceof CompoundTag had && shown.get(k) instanceof CompoundTag to && k.equals("display")) for (String part : new java.util.ArrayList<>(had.getAllKeys())) to.remove(part);
            else shown.remove(k);
        }
        ItemTags1710.PARTS.refresh(mcc$stack, shown, mcc$stack.get(DataComponents.CUSTOM_DATA), own);
    }

    /** {@code current} with the keys {@code own} changed against {@code base}; in {@code display}, which several mods share, key by key. */
    private static CompoundTag mcc$merge(CompoundTag base, CompoundTag own, CompoundTag current) {
        CompoundTag merged = current.copy();
        java.util.Set<String> keys = new java.util.HashSet<>(base.getAllKeys());
        keys.addAll(own.getAllKeys());
        for (String k : keys) {
            net.minecraft.nbt.Tag mine = own.get(k), was = base.get(k), now = current.get(k);
            if (java.util.Objects.equals(was, mine)) continue;
            if (k.equals("display") && now instanceof CompoundTag c && (was == null || was instanceof CompoundTag) && (mine == null || mine instanceof CompoundTag)) {
                CompoundTag both = mcc$merge(was == null ? new CompoundTag() : (CompoundTag) was, mine == null ? new CompoundTag() : (CompoundTag) mine, c);
                if (both.isEmpty() && mine == null) merged.remove(k);
                else merged.put(k, both);
            } else if (mine == null) {
                merged.remove(k);
            } else {
                merged.put(k, mine.copy());
            }
        }
        return merged;
    }

    /** AM2's inscription slot already holds a written book, so finish that stack in place. */
    public static ItemStack mcc$finishWrittenBook(ItemStack book, String title, String author) {
        NBTTagCompound tag = book.getTagCompound();
        tag.setString("title", title);
        tag.setString("author", author);
        return book;
    }

    public void setTagInfo(String key, NBTBase value) {
        NBTTagCompound tag = getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            setTagCompound(tag);
        }
        tag.setTag(key, value);
    }

    public NBTTagList getEnchantmentTagList() {
        NBTTagCompound tag = getTagCompound();
        // 1.7.10 answered stackTagCompound.getTagList("ench", 10): an empty list for any stack with a tag, null only without one
        // (mods check hasTagCompound() and then loop over the list)
        return tag == null ? null : tag.getTagList("ench", 10);
    }

    /** Adds a legacy {@code ench} tag entry, which becomes the stack's modern enchantment ({@code EnchantmentTags}). */
    public void addEnchantment(legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment enchantment, int level) {
        NBTTagCompound tag = getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            setTagCompound(tag);
        }
        if (!tag.hasKey("ench", 9)) tag.setTag("ench", new NBTTagList());
        NBTTagList list = tag.getTagList("ench", 10);
        NBTTagCompound entry = new NBTTagCompound();
        entry.setShort("id", (short) enchantment.effectId);
        entry.setShort("lvl", (short) (byte) level);
        list.appendTag(entry);
        tag.setTag("ench", list);
        setTagCompound(tag);
    }

    public boolean isItemEnchanted() {
        NBTTagList list = getEnchantmentTagList();
        return mcc$stack.isEnchanted() || (list != null && list.tagCount() > 0);
    }

    /** Whether the item lets an adventure mode player change blocks. */
    public boolean canEditBlocks() {
        return getItem().canItemEditBlocks();
    }

    public boolean isItemEnchantable() {
        return mcc$stack.isEnchantable();
    }

    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        ItemBridge.writeLegacyNBT(this, nbt);
        return nbt;
    }

    public void readFromNBT(NBTTagCompound nbt) {
        ItemStack read = mcc$load(nbt);
        if (read != null) {
            this.mcc$item = read.mcc$item;
            this.mcc$stack = read.mcc$stack;
            this.mcc$enchantmentsWait = read.mcc$enchantmentsWait;
            mcc$forgetTag();
        }
    }

    public static ItemStack loadItemStackFromNBT(NBTTagCompound nbt) {
        return mcc$load(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.STACK_LOADING.listed() || org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.STACK_LOADING_TAG.listed() ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.stackLoading(nbt) : nbt); // coremod place at its head
    }

    private static ItemStack mcc$load(NBTTagCompound nbt) {
        ItemStack read = ItemBridge.readLegacyNBT(nbt);
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.STACK_READ; // coremod hook site (no-op unless listed)
        if (read != null && site.listed() && site.active()) site.fire(read, nbt);
        return read;
    }

    // ------------------------------------------------------------------ names, display

    public String getUnlocalizedName() {
        return mcc$item == null ? "item.null" : mcc$item.getUnlocalizedName(this);
    }

    public String getDisplayName() {
        var custom = mcc$stack.get(DataComponents.CUSTOM_NAME);
        if (custom != null) return org.kylebeep.legacyconnector.core.LegacyText.of(custom);
        String named = org.kylebeep.legacyconnector.v1_7_10.adapter.ItemCallbacks.mcc$legacyDisplayName(mcc$stack);
        if (named != null) return named;
        return mcc$item == null ? "" : mcc$item.getItemStackDisplayName(this);
    }

    public ItemStack setStackDisplayName(String name) {
        mcc$stack.set(DataComponents.CUSTOM_NAME, org.kylebeep.legacyconnector.core.LegacyText.text(name));
        return this;
    }

    public void func_135074_t() {
        mcc$stack.remove(DataComponents.CUSTOM_NAME);
    }

    public boolean hasDisplayName() {
        return mcc$stack.has(DataComponents.CUSTOM_NAME);
    }

    public EnumRarity getRarity() {
        EnumRarity own = mcc$item == null ? EnumRarity.common : mcc$item.getRarity(this);
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.ITEM_RARITY; // coremod hook site (no-op unless listed)
        return site.listed() && site.active() && site.replace(own, this) instanceof EnumRarity answer ? answer : own;
    }

    public boolean hasEffect() {
        return mcc$item != null && mcc$item.hasEffect(this);
    }

    public IIcon getIconIndex() {
        return mcc$item == null ? null : mcc$item.getIconIndex(this);
    }

    public int getItemSpriteNumber() {
        return mcc$item == null ? 0 : mcc$item.getSpriteNumber();
    }

    public List<String> getTooltip(EntityPlayer player, boolean advanced) {
        List<String> list = new ArrayList<>();
        String name = getDisplayName();
        if (hasDisplayName()) name = "\u00a7o" + name + "\u00a7r";
        if (advanced) {
            String end = "";
            if (!name.isEmpty()) {
                name += " (";
                end = ")";
            }
            int id = Item.getIdFromItem(mcc$item);
            name += getHasSubtypes() ? String.format("#%04d/%d%s", id, getItemDamage(), end) : String.format("#%04d%s", id, end);
        } else if (!hasDisplayName() && mcc$item != null && mcc$item == legacyconnector.v1_7_10.net.minecraft.init.Items.filled_map) {
            name += " #" + getItemDamage();
        }
        list.add(name);
        if (mcc$item != null) mcc$item.addInformation(this, player, list, advanced);
        NBTTagCompound tag = getTagCompound();
        if (tag != null) mcc$tagLines(tag, list, advanced);
        mcc$modifierLines(list);
        if (tag != null && tag.getBoolean("Unbreakable")) list.add("\u00a79" + mcc$text("item.unbreakable"));
        if (advanced && isItemDamaged()) list.add("Durability: " + (getMaxDamage() - getItemDamageForDisplay()) + " / " + getMaxDamage());
        legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.onItemTooltip(this, player, list, advanced);
        return list;
    }

    private static String mcc$text(String key, Object... values) {
        return values.length == 0 ? legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal(key)
                : legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocalFormatted(key, values);
    }

    /** What 1.7.10's tooltip read from the tag: enchantments, the dye and the lore. */
    private void mcc$tagLines(NBTTagCompound tag, List<String> list, boolean advanced) {
        NBTTagList enchantments = getEnchantmentTagList();
        for (int i = 0; enchantments != null && i < enchantments.tagCount(); i++) {
            NBTTagCompound entry = enchantments.getCompoundTagAt(i);
            int id = entry.getShort("id");
            var known = legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.enchantmentsList;
            if (id >= 0 && id < known.length && known[id] != null) list.add(known[id].getTranslatedName(entry.getShort("lvl")));
        }
        if (!tag.hasKey("display", 10)) return;
        NBTTagCompound display = tag.getCompoundTag("display");
        if (display.hasKey("color", 3)) {
            list.add(advanced ? "Color: #" + Integer.toHexString(display.getInteger("color")).toUpperCase() : "\u00a7o" + mcc$text("item.dyed"));
        }
        if (!display.hasKey("Lore", 9)) return;
        NBTTagList lore = display.getTagList("Lore", 8);
        for (int i = 0; i < lore.tagCount(); i++) list.add("\u00a75\u00a7o" + lore.getStringTagAt(i));
    }

    /** What the stack changes on the one who holds it. */
    @SuppressWarnings("unchecked")
    private void mcc$modifierLines(List<String> list) {
        var modifiers = (com.google.common.collect.Multimap<String, Object>) getAttributeModifiers();
        if (modifiers.isEmpty()) return;
        list.add("");
        for (var entry : modifiers.entries()) {
            var modifier = (legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier) entry.getValue();
            double amount = modifier.getAmount();
            if (modifier.getID().equals(Item.itemModifierUUID)) {
                amount += legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.func_152377_a(this,
                        legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute.UNDEFINED);
            }
            if (amount == 0.0D) continue;
            int operation = modifier.getOperation();
            double shown = Math.abs(operation == 1 || operation == 2 ? amount * 100.0D : amount);
            list.add((amount > 0.0D ? "\u00a79" : "\u00a7c") + mcc$text((amount > 0.0D ? "attribute.modifier.plus." : "attribute.modifier.take.") + operation,
                    field_111284_a.format(shown), mcc$text("attribute.name." + entry.getKey())));
        }
    }

    public int getRepairCost() {
        Integer cost = mcc$stack.get(DataComponents.REPAIR_COST);
        return cost == null ? 0 : cost;
    }

    public void setRepairCost(int cost) {
        mcc$stack.set(DataComponents.REPAIR_COST, cost);
    }

    // ------------------------------------------------------------------ behaviour delegation

    public boolean tryPlaceItemIntoWorld(EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.ItemUse1710.onBlock(this, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    private static void mcc$countUse(EntityPlayer player, net.minecraft.world.item.Item used) {
        if (player != null && player.mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) sp.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(used));
    }

    public float getStrVsBlock(Block block) {
        return mcc$item == null ? 1.0F : mcc$item.getStrVsBlock(this, block);
    }

    public ItemStack useItemRightClick(World world, EntityPlayer player) {
        return mcc$item == null ? this : mcc$item.onItemRightClick(this, world, player);
    }

    public ItemStack onFoodEaten(World world, EntityPlayer player) {
        return mcc$item == null ? this : mcc$item.onEaten(this, world, player);
    }

    public void onPlayerStoppedUsing(World world, EntityPlayer player, int count) {
        if (mcc$item != null) mcc$item.onPlayerStoppedUsing(this, world, player, count);
    }

    public EnumAction getItemUseAction() {
        return mcc$item == null ? EnumAction.none : mcc$item.getItemUseAction(this);
    }

    public int getMaxItemUseDuration() {
        return mcc$item == null ? 0 : mcc$item.getMaxItemUseDuration(this);
    }

    public void hitEntity(EntityLivingBase target, EntityPlayer attacker) {
        var used = mcc$modern().getItem();
        if (mcc$item != null && mcc$item.hitEntity(this, target, attacker)) mcc$countUse(attacker, used);
    }

    public boolean interactWithEntity(EntityPlayer player, EntityLivingBase entity) {
        return mcc$item != null && mcc$item.itemInteractionForEntity(this, player, entity);
    }

    public void onCrafting(World world, EntityPlayer player, int amount) {
        if (amount > 0 && player != null && player.mcc$player() instanceof net.minecraft.server.level.ServerPlayer crafter) {
            var made = mcc$modern();
            if (made != null && !made.isEmpty()) crafter.awardStat(net.minecraft.stats.Stats.ITEM_CRAFTED.get(made.getItem()), amount);
        }
        if (mcc$item != null) mcc$item.onCreated(this, world, player);
    }

    public void updateAnimation(World world, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int slot, boolean current) {
        if (animationsToGo > 0) animationsToGo--;
        if (mcc$item != null) mcc$item.onUpdate(this, world, entity, slot, current);
    }

    // ------------------------------------------------------------------ copies and comparisons

    public ItemStack copy() {
        if (mcc$pending()) {
            ItemStack c = new ItemStack(net.minecraft.world.item.ItemStack.EMPTY, null);
            c.mcc$deferredBlock = mcc$deferredBlock;
            c.mcc$deferredId = mcc$deferredId;
            c.mcc$defer(mcc$deferredItem, mcc$deferredCount, mcc$deferredMeta);
            if (mcc$looseTag != null) c.mcc$looseTag = (NBTTagCompound) mcc$looseTag.copy();
            return c;
        }
        if (mcc$hasNoModernItem()) {
            ItemStack c = new ItemStack(mcc$item, 1, getItemDamage());
            c.mcc$setCount(mcc$bareCount);
            NBTTagCompound tag = getTagCompound();
            if (tag != null) c.setTagCompound((NBTTagCompound) tag.copy());
            return c;
        }
        if (mcc$item != null && mcc$stack.isEmpty()) {
            // A stack used up to 0 still has its item in 1.7.10, and mods copy it and set the count back (Botania's apothecary decrements the
            // thrown petal, then stores a copy with stackSize 1): the modern copy of an empty stack is the shared empty stack, which kept the copy at 0.
            ItemStack c = new ItemStack(ItemBridge.toModern(mcc$item, 1, getItemDamage()), mcc$item);
            NBTTagCompound tag = getTagCompound();
            if (tag != null) c.setTagCompound((NBTTagCompound) tag.copy());
            c.mcc$setCount(0);
            return c;
        }
        ItemStack c = new ItemStack(ItemBridge.upgradeVariant(mcc$item, mcc$stack.copy()), mcc$item);
        c.mcc$enchantmentsWait = mcc$enchantmentsWait;
        c.mcc$shownAsOre = mcc$shownAsOre;
        c.mcc$wornPast = mcc$wornPast;
        return c;
    }

    /**
     * The modern stack to draw for this stack. 1.7.10 drew a stack of size 0 like any other (its item and damage), and mods show
     * entries that way (Applied Energistics' craftable terminal entries); the modern stack of size 0 is empty and draws nothing, so
     * such a stack draws as a stack of one.
     */
    public net.minecraft.world.item.ItemStack mcc$displayStack() {
        net.minecraft.world.item.ItemStack modern = mcc$modern();
        if (!modern.isEmpty() || getItem() == null || mcc$count() < 0) return modern;
        net.minecraft.world.item.ItemStack shown = copy().mcc$stack;
        if (shown == net.minecraft.world.item.ItemStack.EMPTY) return modern;
        shown.setCount(1);
        return shown.isEmpty() ? modern : shown;
    }

    /**
     * Whether a mod made this a stack of size 0 to show an item without having one (a recipe programmed into a machine). A view of a game stack that was used up
     * is none: the game leaves such stacks in its inventories.
     */
    public boolean mcc$showsOnly() {
        return !mcc$wrapped && getItem() != null && mcc$count() == 0;
    }

    public static ItemStack copyItemStack(ItemStack stack) {
        return stack == null ? null : stack.copy();
    }

    public ItemStack splitStack(int amount) {
        // less than none grows this stack, as in 1.7.10 (a click on a slot over its limit); the modern part would answer 0 for it
        int count = Math.min(amount, Math.max(mcc$count(), 0));
        if (mcc$hasNoModernItem()) {
            ItemStack part = copy();
            part.mcc$setCount(count);
            mcc$bareCount -= count;
            return part;
        }
        net.minecraft.world.item.ItemStack split = mcc$stack.copyWithCount(count);
        mcc$setCount(mcc$count() - count);
        ItemStack part = new ItemStack(split, mcc$item);
        part.mcc$enchantmentsWait = mcc$enchantmentsWait;
        part.mcc$shownAsOre = mcc$shownAsOre;
        return part;
    }

    public boolean isItemEqual(ItemStack other) {
        return other != null && mcc$item == other.mcc$item && getItemDamage() == other.getItemDamage();
    }

    public boolean isItemStackEqual(ItemStack other) {
        return other != null && mcc$count() == other.mcc$count() && isItemEqual(other) && areItemStackTagsEqual(this, other);
    }

    public static boolean areItemStacksEqual(ItemStack a, ItemStack b) {
        return a == null && b == null || a != null && b != null && a.isItemStackEqual(b);
    }

    public static boolean areItemStackTagsEqual(ItemStack a, ItemStack b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        if (!mcc$sameVariant(a, b)) return false;
        // the same data is the same tag, whether a mod or the game put it there
        NBTTagCompound x = a.getTagCompound(), y = b.getTagCompound();
        if (x == null || y == null) return (x == null || x.hasNoTags()) && (y == null || y.hasNoTags());
        return x.equals(y);
    }

    /**
     * Whether two stacks of the same item and metadata may merge: a deepslate ore reads as the ore's own item to legacy code (recipes
     * accept it), but it must not stack onto the stone one, which would turn it into that. Asked wherever stacks are compared for
     * merging, with the tags.
     */
    public static boolean mcc$sameVariant(ItemStack a, ItemStack b) {
        var x = a.mcc$stack.getItem();
        var y = b.mcc$stack.getItem();
        return x == y || a.mcc$stack.isEmpty() || b.mcc$stack.isEmpty() || mcc$deepslateOre(x) == mcc$deepslateOre(y)
                || a.mcc$item != b.mcc$item || a.getItemDamage() != b.getItemDamage()
                || org.kylebeep.legacyconnector.core.flatten.RecipeCallers.matching();
    }

    /**
     * {@code made}, a stack a mod built from the item and damage of {@code from} to move part of it: a deepslate ore stays one. The loader puts the
     * call behind such constructors ({@code StackCopies}); everything else of {@code from} (its tag) is left out, as the constructor did.
     */
    public static ItemStack mcc$sameForm(ItemStack made, ItemStack from) {
        if (made == null || from == null || made.mcc$stack.isEmpty() || from.mcc$stack.isEmpty()) return made;
        var item = from.mcc$stack.getItem();
        if (made.mcc$stack.getItem() == item || !mcc$deepslateOre(item) || made.mcc$item != from.mcc$item || made.getItemDamage() != from.getItemDamage()) return made;
        var meta = org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta();
        var stack = new net.minecraft.world.item.ItemStack(item, made.mcc$count());
        Integer stored = from.mcc$stack.get(meta);
        if (stored != null) stack.set(meta, stored);
        made.mcc$stack = stack;
        return made;
    }

    /** {@code isItemEqual} asked by code that then adds one stack's size to the other's: a deepslate ore must not be counted onto the stone one. */
    public boolean mcc$mergesWith(ItemStack other) {
        return isItemEqual(other) && mcc$sameVariant(this, other);
    }

    private static boolean mcc$deepslateOre(net.minecraft.world.item.Item item) {
        return item instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.TwinOreItem1710
                || org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.stoneOreItem(item) != null;
    }

    public boolean canItemHarvestBlock(Block block) {
        return mcc$item != null && mcc$item.canHarvestBlock(block, this);
    }

    @Override
    public String toString() {
        return mcc$count() + "x" + (mcc$item == null ? "null" : mcc$item.getUnlocalizedName()) + "@" + getItemDamage();
    }

    public boolean hasEffect(int pass) {
        return mcc$item != null && mcc$item.hasEffect(this, pass);
    }

    /** 1.4.7: the damage the stack deals to the entity (the item's attack damage modifiers, added up). */
    public int getDamageVsEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        int damage = 0;
        for (Object modifier : getAttributeModifiers().get(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName())) {
            if (modifier instanceof legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier m && m.getOperation() == 0) damage += (int) m.getAmount();
        }
        return damage;
    }

    public com.google.common.collect.Multimap getAttributeModifiers() {
        NBTTagCompound tag = getTagCompound();
        if (tag == null || !tag.hasKey("AttributeModifiers", 9)) return mcc$item == null ? com.google.common.collect.HashMultimap.create() : mcc$item.getAttributeModifiers(this);
        // modifiers written to the stack replace the item's own
        com.google.common.collect.Multimap<String, Object> out = com.google.common.collect.HashMultimap.create();
        NBTTagList list = tag.getTagList("AttributeModifiers", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            var modifier = legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.readAttributeModifierFromNBT(entry);
            if (modifier.getID().getLeastSignificantBits() != 0L && modifier.getID().getMostSignificantBits() != 0L) out.put(entry.getString("AttributeName"), modifier);
        }
        return out;
    }

    /** The stack as chat names it: "[name]" in the colour of its rarity, with its tooltip. */
    public legacyconnector.v1_7_10.net.minecraft.util.IChatComponent func_151000_E() {
        var out = new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText("[").appendText(getDisplayName()).appendText("]");
        if (mcc$item != null) {
            NBTTagCompound tag = new NBTTagCompound();
            writeToNBT(tag);
            out.getChatStyle().setChatHoverEvent(new legacyconnector.v1_7_10.net.minecraft.event.HoverEvent(
                    legacyconnector.v1_7_10.net.minecraft.event.HoverEvent.Action.SHOW_ITEM, new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(tag.toString())));
            out.getChatStyle().setColor(getRarity().rarityColor);
        }
        return out;
    }

    public void onBlockDestroyed(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.block.Block block, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        var used = mcc$modern().getItem();
        if (mcc$item != null && mcc$item.onBlockDestroyed(this, world, block, x, y, z, player)) mcc$countUse(player, used);
    }

    /** {@code field_82843_f}: the frame this stack is shown in (legacy frames that have no modern entity). */
    private legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame itemFrame;

    /** Whether the stack is shown in an item frame (map renderers draw a framed map differently). */
    public boolean isOnItemFrame() {
        return itemFrame != null || mcc$stack.isFramed();
    }

    /** Records the frame the stack is shown in (the modern stack's entity representation when the frame is a real entity). */
    public void setItemFrame(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame frame) {
        this.itemFrame = frame;
        if (frame == null) {
            if (mcc$stack.isFramed()) mcc$stack.setEntityRepresentation(null);
        } else if (frame.mcc$entity instanceof net.minecraft.world.entity.decoration.ItemFrame modern) {
            mcc$stack.setEntityRepresentation(modern);
        }
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame getItemFrame() {
        if (itemFrame != null) return itemFrame;
        var frame = mcc$stack.getFrame();
        return frame == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(frame) instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame f ? f : null;
    }
}
