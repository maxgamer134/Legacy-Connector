package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/** 1.12.2 {@code ItemStack}: an item, a count, a damage/metadata value and a tag. Converted to the modern stack at the boundaries. */
@com.google.gson.annotations.JsonAdapter(org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyGson1122.ItemStackAdapter.class)
public final class ItemStack implements legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable<NBTTagCompound> {
    public static final ItemStack EMPTY = new ItemStack((Item) null);

    private Item item;
    private int stackSize;
    private int itemDamage;
    private NBTTagCompound stackTagCompound;
    /**
     * The modern stack this one is a live view of (a stack in a hand, an inventory slot, ...), or null. Count and damage changes are
     * written through at once, tag changes when the bridges flush the views after a legacy callback ({@link
     * org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122#flushViews}).
     */
    private net.minecraft.world.item.ItemStack mcc$backing;
    /**
     * The components of the modern stack this one was converted from that the legacy form cannot express (enchantments, a name, ...), or null.
     * Copies keep them and the conversion back puts them on again ({@code Stacks1122.toModern}).
     */
    public net.minecraft.core.component.DataComponentPatch mcc$modernExtra;
    /**
     * The tag a mod gave this stack, when it says nothing of the stack's modern parts ({@code Stacks1122.COMPONENTS}). It is never written into for them: a
     * mod may give one tag object to several stacks, and the parts of one would become the other's.
     */
    private NBTTagCompound mcc$bareTag;
    /** The stack came from a mod ore's deepslate variant: legacy code sees the ore's own item, the conversion back keeps the variant. */
    public boolean mcc$deepslate;
    /**
     * The ore block 1.12 dropped for iron or gold ore, which drops raw metal in the game ({@code OldOreDrops}). Copies keep the mark, and a dropped
     * item made of a stack that still is that ore is the raw metal.
     */
    public boolean mcc$shownAsOre;
    /** Legacy-visible book data captured with a modern-only component, for change detection. */
    public net.minecraft.nbt.CompoundTag mcc$bookBaseline;
    /** The custom data of {@link #mcc$backing} the tag was last read from. */
    private Object mcc$seenData;
    /** The capabilities the item attached to this stack ({@code Item.initCapabilities}), made on first use. */
    private legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider mcc$capabilities;
    private boolean mcc$capabilitiesMade;
    /** Phantom: the item's registry delegate (1.12 kept it on the stack). */
    @Deprecated private legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<Item> delegate;

    public static legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<Item> mcc$get$delegate(ItemStack stack) {
        Item item = stack.getItem();
        return item == null ? null : item.delegate;
    }
    /** Forge's decimal format for attribute tooltips. */
    public static final java.text.DecimalFormat DECIMALFORMAT = new java.text.DecimalFormat("#.##");

    public ItemStack(Item item) {
        this(item, 1);
    }

    public ItemStack(Item item, int amount) {
        this(item, amount, 0);
    }

    public ItemStack(Item item, int amount, int meta) {
        this.item = item;
        this.stackSize = item == null ? 0 : amount;
        this.itemDamage = Math.max(0, meta);
        if (meta > 0 && meta != 32767 && item != null && item.mcc$vanillaModern == net.minecraft.world.item.Items.POTION) mcc$potion18(meta);
    }

    /**
     * 1.8 kept a potion's kind in its damage value (8193 regeneration, 16384 and up: splash; the low bits alone name the effect); a 1.9+ potion's is
     * 0, or the recipe wildcard 32767, which stays. The stack becomes the potion 1.9+ names in the {@code Potion} tag.
     */
    private void mcc$potion18(int meta) {
        if ((meta & 0x4000) != 0) this.item = legacyconnector.v1_12_2.net.minecraft.init.Items.SPLASH_POTION;
        this.itemDamage = 0;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Potion", "minecraft:" + org.kylebeep.legacyconnector.v1_8_9.bridge.PotionMeta189.type(meta));
        this.stackTagCompound = tag;
    }

    public ItemStack(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        this(block, 1);
    }

    public ItemStack(legacyconnector.v1_12_2.net.minecraft.block.Block block, int amount) {
        this(block, amount, 0);
    }

    public ItemStack(legacyconnector.v1_12_2.net.minecraft.block.Block block, int amount, int meta) {
        this(org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.listedItemOf(block), amount, meta);
    }

    public ItemStack(NBTTagCompound tag) {
        this((Item) null);
        var present = tag == null ? null : org.kylebeep.legacyconnector.core.OldStackTags.present(tag.mcc$modern(), org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122::registries);
        if (present == null && tag != null) present = org.kylebeep.legacyconnector.core.OldStackTags.foreign(tag.mcc$modern(), "1.12.2");
        if (present != null) { // the present game's shape: a mod reads the save of one of the game's entities or chests
            ItemStack read = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(present);
            if (read.isEmpty()) return;
            this.item = read.item;
            this.stackSize = read.getCount();
            this.itemDamage = read.mcc$rawDamage();
            this.stackTagCompound = read.getTagCompound();
            this.mcc$deepslate = read.mcc$deepslate;
            this.mcc$modernExtra = read.mcc$modernExtra;
        } else if (tag != null && tag.hasKey("id")) {
            var found = org.kylebeep.legacyconnector.v1_12_2.bridge.SavedItems1122.read(tag, org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS.getValue(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(tag.getString("id"))));
            if (found != null) {
                this.item = found;
                this.stackSize = tag.getByte("Count");
                this.itemDamage = Math.max(0, tag.getShort("Damage"));
                if (tag.hasKey("tag", 10)) this.stackTagCompound = tag.getCompoundTag("tag");
                if (tag.hasKey("ForgeCaps", 10)) this.mcc$capNbt = tag.getCompoundTag("ForgeCaps");
                this.mcc$deepslate = tag.getBoolean("mcc$deepslate");
                mcc$takeParts(tag.mcc$modern().get(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS));
            }
        }
    }

    /** A saved or sent stack was read: parts an earlier build, or the sender, put beside the tag go into it (a copy: the saved tag is the mod's). */
    public void mcc$takeParts(net.minecraft.nbt.Tag beside) {
        if (beside instanceof net.minecraft.nbt.CompoundTag parts && !parts.isEmpty())
            stackTagCompound = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withParts(stackTagCompound, parts);
        mcc$modernExtra = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.partsOf(item, stackTagCompound);
    }

    /** Shows the parts of the modern stack in the tag of a stack just made from it; null: there are none. */
    public void mcc$putParts(net.minecraft.nbt.Tag parts) {
        if (parts == null) return;
        if (stackTagCompound == null) stackTagCompound = new NBTTagCompound();
        stackTagCompound.mcc$modern().put(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS, parts);
    }

    public boolean isEmpty() {
        if (mcc$backing != null) stackSize = mcc$backing.getCount();
        return this == EMPTY || item == null || item == legacyconnector.v1_12_2.net.minecraft.init.Items.AIR || stackSize <= 0;
    }

    /** Binds this stack as a live view of a modern stack (see {@link #mcc$backing}). */
    public void mcc$bind(net.minecraft.world.item.ItemStack backing) {
        if (this == EMPTY) return;
        mcc$shareCaps(backing);
        this.mcc$backing = backing;
        this.mcc$seenData = backing.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        this.mcc$seenStored = backing.get(org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.typeFor(backing));
        this.mcc$seenBook = backing.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        this.mcc$seenTag = stackTagCompound == null ? null : stackTagCompound.mcc$modern().copy();
        mcc$sawNumber(backing);
    }

    /** What the modern stack said about the metadata when this view last read or wrote it: its item (the subtype) and the value beside it. */
    private net.minecraft.world.item.Item mcc$numberItem;
    private Object mcc$numberValue;

    private void mcc$sawNumber(net.minecraft.world.item.ItemStack b) {
        mcc$numberItem = b.getItem();
        mcc$numberValue = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.numberValue(b);
    }

    /**
     * Two views of one modern stack (the one a mod was handed, the one of the slot) were one stack in 1.12.2: what was written through the other one counts
     * here too. Only a change is taken over, so a number the modern stack has no place for (the wildcard) stays with the view it was set on.
     */
    private void mcc$followNumber(net.minecraft.world.item.ItemStack b) {
        if (b.getItem() == mcc$numberItem && java.util.Objects.equals(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.numberValue(b), mcc$numberValue)) return;
        mcc$sawNumber(b);
        int now = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.storedNumber(item, b);
        if (now >= 0) itemDamage = now;
    }

    /** The tag as last read or written, so an unchanged tag is not written back. */
    private net.minecraft.nbt.CompoundTag mcc$seenTag;
    private net.minecraft.world.item.enchantment.ItemEnchantments mcc$seenStored;
    private net.minecraft.world.item.component.WrittenBookContent mcc$seenBook;
    private boolean mcc$storedPending;

    public net.minecraft.world.item.ItemStack mcc$backing() {
        return mcc$backing;
    }

    public boolean mcc$bookFieldsChanged() {
        return !org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.sameFields(mcc$seenTag,
                stackTagCompound == null ? null : stackTagCompound.mcc$modern());
    }

    /** Re-reads the tag when modern code changed the backing stack's data since the last read; marks the view for flushing. */
    private void mcc$refreshTag() { mcc$refreshTag(true); }

    private void mcc$refreshTag(boolean markTouched) {
        var b = mcc$backing;
        if (b == null) return;
        var maker = mcc$capMaker == null ? null : mcc$capMaker.get();
        if (maker != null && maker != this && maker.mcc$backing == b) maker.mcc$commit(); // what the capabilities changed is the stack's too
        // a stack's patch is the same map until a component is written: the stack is as this view last read it
        if (mcc$seenPatch != null && b.getComponentsPatch().equals(mcc$seenPatch)) {
            if (markTouched) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.touched(this);
            return;
        }
        org.kylebeep.legacyconnector.v1_12_2.bridge.ItemTags1122.PARTS.adopt(b);
        mcc$refreshLists(b);
        mcc$refreshParts(b);
        if (item != null && item.mcc$stackView != null && stackTagCompound != null) item.mcc$stackView.read(stackTagCompound.mcc$modern());
        if (markTouched) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.touched(this);
    }

    /** The components the view last read, or null when it has to look again. */
    private net.minecraft.core.component.DataComponentPatch mcc$seenPatch;

    /** The keys that are components ({@code ItemTags1122}), in the tag object legacy code holds. */
    private void mcc$refreshParts(net.minecraft.world.item.ItemStack b) {
        var data = b.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        var held = stackTagCompound == null ? new NBTTagCompound() : stackTagCompound;
        var seen = mcc$seenTag == null ? new net.minecraft.nbt.CompoundTag() : mcc$seenTag;
        boolean said = !held.isEmpty();
        mcc$seenPatch = b.getComponentsPatch(); // what is asked of this stack below finds it read
        org.kylebeep.legacyconnector.v1_12_2.bridge.ItemTags1122.PARTS.follow(b, held.mcc$modern(), seen, data);
        if (mcc$bareTag == null || stackTagCompound != mcc$bareTag) {
            String key = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS;
            var carried = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.partsTag(b, item, itemDamage, held);
            var shown = held.mcc$modern();
            if (java.util.Objects.equals(shown.get(key), seen.get(key))) { // else a mod changed it, which is still to be written
                if (carried == null) shown.remove(key);
                else if (!carried.equals(shown.get(key))) shown.put(key, carried);
            }
            if (carried == null) seen.remove(key);
            else seen.put(key, carried.copy());
        }
        if (stackTagCompound != null || !held.isEmpty()) stackTagCompound = held.isEmpty() && said ? null : held;
        mcc$seenTag = seen.isEmpty() ? null : seen;
    }

    /** The custom data, and the enchantments and signed book, which have their own rules. */
    private void mcc$refreshLists(net.minecraft.world.item.ItemStack b) {
        var data = b.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        boolean dataChanged = data != mcc$seenData;
        var currentTag = stackTagCompound == null ? null : stackTagCompound.mcc$modern();
        var currentBook = b.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        if ((dataChanged || !java.util.Objects.equals(currentBook, mcc$seenBook))
                && b.is(net.minecraft.world.item.Items.WRITTEN_BOOK)
                && !java.util.Objects.equals(currentTag, mcc$seenTag)) {
            var nativeTag = org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.mergeFromModern(
                    b, data == null ? null : data.copyTag());
            if (currentBook == null && mcc$seenBook != null && nativeTag != null) {
                nativeTag = nativeTag.copy();
                for (String key : new String[]{"title", "author", "pages", "generation", "resolved"}) nativeTag.remove(key);
            }
            var pending = org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.mergePending(mcc$seenTag, currentTag, nativeTag);
            stackTagCompound = pending.isEmpty() ? null : new NBTTagCompound(pending);
            mcc$seenTag = nativeTag == null || nativeTag.isEmpty() ? null : nativeTag.copy();
            mcc$seenData = data;
            mcc$seenBook = b.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
            return;
        }
        if (dataChanged) {
            mcc$seenData = data;
            var fresh = data == null ? null : data.copyTag();
            mcc$hold(mcc$merge(mcc$seenTag, currentTag, fresh));
            mcc$seenTag = fresh;
        }
        {
            // a book's stored enchantments, any other item's own enchantments (ench)
            var stored = b.get(org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.typeFor(b));
            var current = stackTagCompound == null ? null : stackTagCompound.mcc$modern();
            if ((dataChanged || !java.util.Objects.equals(stored, mcc$seenStored)) && java.util.Objects.equals(current, mcc$seenTag)) {
                // from the list in the custom data, not the one shown so far: what the game took away since is gone
                String key = org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.keyFor(b);
                var waiting = data == null ? null : data.copyTag().get(key);
                var base = current == null ? new net.minecraft.nbt.CompoundTag() : current.copy();
                if (waiting != null) base.put(key, waiting);
                else base.remove(key);
                var merged = org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.mergeFromModern(b, base);
                mcc$hold(merged);
                mcc$seenTag = merged == null || merged.isEmpty() ? null : merged.copy();
                mcc$seenStored = stored;
            }
        }
        if (b.getItem() == net.minecraft.world.item.Items.WRITTEN_BOOK) {
            var book = b.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
            var current = stackTagCompound == null ? null : stackTagCompound.mcc$modern();
            if ((dataChanged || !java.util.Objects.equals(book, mcc$seenBook)) && java.util.Objects.equals(current, mcc$seenTag)) {
                var merged = org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.mergeFromModern(b, current);
                if (book == null && mcc$seenBook != null && merged != null) {
                    merged = merged.copy();
                    for (String key : new String[]{"title", "author", "pages", "generation", "resolved"}) merged.remove(key);
                }
                mcc$hold(merged);
                mcc$seenTag = merged == null || merged.isEmpty() ? null : merged.copy();
                mcc$seenBook = book;
            }
        }
    }

    /** Makes the tag say {@code content}, in place: legacy code keeps the tag object it got from getTagCompound and goes on editing it. */
    private void mcc$hold(net.minecraft.nbt.CompoundTag content) {
        if (content == null || content.isEmpty()) stackTagCompound = null;
        else if (stackTagCompound == null) stackTagCompound = new NBTTagCompound(content.copy());
        else mcc$become(stackTagCompound.mcc$modern(), content);
    }

    private static void mcc$become(net.minecraft.nbt.CompoundTag held, net.minecraft.nbt.CompoundTag content) {
        for (String k : new java.util.ArrayList<>(held.getAllKeys())) if (!content.contains(k)) held.remove(k);
        for (String k : content.getAllKeys()) {
            net.minecraft.nbt.Tag was = held.get(k), now = content.get(k);
            if (java.util.Objects.equals(was, now)) continue;
            if (was instanceof net.minecraft.nbt.CompoundTag a && now instanceof net.minecraft.nbt.CompoundTag c) mcc$become(a, c);
            else held.put(k, now.copy());
        }
    }

    /** {@code current} with what legacy code changed in {@code now} against {@code before}; in the compounds vanilla shares with mods key by key. */
    private static net.minecraft.nbt.CompoundTag mcc$merge(net.minecraft.nbt.CompoundTag before, net.minecraft.nbt.CompoundTag now, net.minecraft.nbt.CompoundTag current) {
        net.minecraft.nbt.CompoundTag merged = current == null ? new net.minecraft.nbt.CompoundTag() : current.copy();
        java.util.Set<String> keys = new java.util.HashSet<>();
        if (before != null) keys.addAll(before.getAllKeys());
        if (now != null) keys.addAll(now.getAllKeys());
        for (String k : keys) {
            net.minecraft.nbt.Tag was = before == null ? null : before.get(k), mine = now == null ? null : now.get(k);
            if (java.util.Objects.equals(was, mine)) continue;
            if ((k.equals("display") || k.equals("BlockEntityTag")) && merged.get(k) instanceof net.minecraft.nbt.CompoundTag there
                    && (was == null || was instanceof net.minecraft.nbt.CompoundTag) && (mine == null || mine instanceof net.minecraft.nbt.CompoundTag)) {
                var both = mcc$merge((net.minecraft.nbt.CompoundTag) was, (net.minecraft.nbt.CompoundTag) mine, there);
                if (both.isEmpty() && mine == null) merged.remove(k);
                else merged.put(k, both);
            } else if (mine == null) merged.remove(k);
            else merged.put(k, mine.copy());
        }
        return merged;
    }

    /** What {@link #mcc$commitWrites} last wrote: nothing to do while the tag, its writes and the modern stack are these. */
    private NBTTagCompound mcc$quietTag;
    private int mcc$quietWrites;
    private net.minecraft.world.item.ItemStack mcc$quietBacking;

    /**
     * {@link #mcc$commit} for a stack read again and again: only when something was written to the tag since the last call. A byte or int array
     * changed inside the tag is not seen here, the full comparison of {@link #mcc$commit} finds it.
     */
    public void mcc$commitWrites() {
        if (this == EMPTY) return;
        var tag = stackTagCompound;
        int writes = tag == null ? 0 : tag.mcc$writes();
        if (tag == mcc$quietTag && writes == mcc$quietWrites && mcc$backing == mcc$quietBacking && !mcc$storedPending
                && (item == null || item.mcc$stackView == null)) return;
        mcc$commit();
        mcc$quietTag = stackTagCompound;
        mcc$quietWrites = tag == stackTagCompound ? writes : stackTagCompound == null ? 0 : stackTagCompound.mcc$writes();
        mcc$quietBacking = mcc$backing;
    }

    /** Writes the tag of a view back into its modern stack. */
    public void mcc$commit() {
        var b = mcc$backing;
        if (b == null || b.isEmpty()) return;
        if (stackTagCompound != null) stackTagCompound.mcc$ownedBy(this);
        // Refresh immediately before flush to merge modern changes made since the last legacy read.
        if (b.is(net.minecraft.world.item.Items.WRITTEN_BOOK)) mcc$refreshTag(false);
        if (item != null && item.mcc$stackView != null && stackTagCompound != null) item.mcc$stackView.write(stackTagCompound.mcc$modern());
        net.minecraft.nbt.CompoundTag now = stackTagCompound == null || stackTagCompound.isEmpty() ? null : stackTagCompound.mcc$modern();
        if (java.util.Objects.equals(now, mcc$seenTag == null || mcc$seenTag.isEmpty() ? null : mcc$seenTag)) {
            if (mcc$storedPending) {
                var pending = now == null ? new net.minecraft.nbt.CompoundTag() : now.copy();
                String key = org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.keyFor(b);
                if (!pending.contains(key, 9)) pending.put(key, new net.minecraft.nbt.ListTag());
                mcc$storedPending = !org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.anyToModern(pending, b);
                if (!mcc$storedPending) {
                    org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.dropExpressed(b);
                    mcc$seenData = b.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                }
                mcc$seenStored = b.get(org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.typeFor(b));
            }
            return;
        }
        var before = mcc$seenTag;
        var current = b.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        var parts = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemTags1122.PARTS;
        if (now != null && before != null && current == mcc$seenData && !mcc$storedPending && mcc$ownKeysOnly(b, before, now, current)) return;
        // the modern parts go back where they came from; a tag without them does not take them away: no mod of the old game knew them
        String partsKey = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS;
        var had = before == null ? null : before.get(partsKey);
        var carried = now == null ? null : now.get(partsKey);
        if (carried != null && !carried.equals(had)) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.applyParts(carried, b);
        if (carried == null && (stackTagCompound == null || stackTagCompound != mcc$bareTag)) carried = had;
        now = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(now);
        before = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(before);
        var none = new net.minecraft.nbt.CompoundTag();
        // the keys that are components go there; only the rest is custom data
        var written = parts.strip(b, now == null ? none : now).copy();
        if (current != mcc$seenData) {
            // the stack's data changed since this view read it (modern code, another view): only the keys the legacy code changed go over
            // it, as the 1.7.10 view does; writing the whole stale tag put old values back (rerolled affixes, lost charges)
            written = mcc$merge(before == null ? null : parts.strip(b, before), written, current == null ? null : parts.strip(b, current.getUnsafe()));
            // the enchantments are in their component, not in the data: the list stays as this view has it
            String key = org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.keyFor(b);
            if (now != null && now.contains(key)) written.put(key, now.get(key).copy());
            else written.remove(key);
        }
        parts.write(b, now == null ? none : now, parts.values(b, before == null ? none : before), null, current == null ? null : current.getUnsafe(), written);
        written.remove(partsKey); // never the item's data
        if (written.isEmpty()) b.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        else b.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(written));
        // the tag as it is now: the data as merged, with what the components say
        var plain = parts.show(b, written.copy());
        if (carried != null) plain.put(partsKey, carried.copy());
        if (stackTagCompound == null) mcc$hold(plain);
        else mcc$become(stackTagCompound.mcc$modern(), plain); // an empty tag a mod just set is there for it to write to
        now = plain.isEmpty() ? null : plain;
        mcc$seenTag = now == null ? null : now.copy();
        mcc$seenPatch = null; // read again: the enchantments and the book are written below
        if (b.is(net.minecraft.world.item.Items.WRITTEN_BOOK) && now != null
                && (before == null || !java.util.Objects.equals(before.get("title"), now.get("title"))
                || !java.util.Objects.equals(before.get("author"), now.get("author"))
                || !java.util.Objects.equals(before.get("pages"), now.get("pages"))
                || !java.util.Objects.equals(before.get("generation"), now.get("generation"))
                || !java.util.Objects.equals(before.get("resolved"), now.get("resolved"))))
            org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.toModern(now, b);
        if (b.is(net.minecraft.world.item.Items.WRITTEN_BOOK)
                && org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.hasLegacyBook(before)
                && org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.missingRequiredField(now))
            b.remove(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        String enchKey = org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.keyFor(b);
        if (!java.util.Objects.equals(before == null ? null : before.get(enchKey), now == null ? null : now.get(enchKey))) {
            if (now == null || !now.contains(enchKey, 9)) {
                now = now == null ? new net.minecraft.nbt.CompoundTag() : now.copy();
                now.put(enchKey, new net.minecraft.nbt.ListTag());
            }
            mcc$storedPending = !org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.anyToModern(now, b);
            mcc$seenStored = b.get(org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.typeFor(b)); // a change by the game that this write did not touch is still read
        }
        if (!mcc$storedPending) org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.dropExpressed(b);
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.WrittenBooks1122.sameFields(before, now))
            mcc$seenBook = b.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        parts.adopt(b); // a flag that hides the enchantments just written
        mcc$seenData = b.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
    }

    /** A mod's own keys written on an unchanged stack (a charge counted every tick) are only custom data. @return whether that was all, and is done */
    private boolean mcc$ownKeysOnly(net.minecraft.world.item.ItemStack b, net.minecraft.nbt.CompoundTag before, net.minecraft.nbt.CompoundTag now,
            net.minecraft.world.item.component.CustomData current) {
        var parts = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemTags1122.PARTS;
        String key = org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.keyFor(b), partsKey = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS;
        if (mcc$seenPatch == null || !b.getComponentsPatch().equals(mcc$seenPatch) || b.is(net.minecraft.world.item.Items.WRITTEN_BOOK)
                || current != null && (parts.any(current.getUnsafe()) || current.contains(key)) || !java.util.Objects.equals(before.get(key), now.get(key))
                || !java.util.Objects.equals(before.get(partsKey), now.get(partsKey))
                || now.getCompound(partsKey).contains("minecraft:custom_data") // a stand-in's parts say the data too
                || !parts.same(before, now)) return false;
        var written = parts.strip(b, now);
        if (now.contains(key) || now.contains(partsKey)) {
            if (written == now) written = now.copy();
            written.remove(key); // it is in its component: the data had none to keep
            written.remove(partsKey);
        }
        if (written.isEmpty()) b.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        else b.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(written));
        mcc$seenTag = now.copy();
        mcc$seenData = b.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        mcc$seenPatch = b.getComponentsPatch();
        return true;
    }

    private void mcc$writeCount() {
        if (mcc$backing != null) mcc$backing.setCount(Math.max(0, stackSize));
    }

    /** Minecraft 1.9 to 1.10: replaces the stack's item. */
    public void setItem(Item item) {
        if (item != this.item) mcc$resetCaps(null); // Forge 1.8.9 to 1.10.2 made new providers for another item
        this.item = item;
        if (mcc$backing != null && item != null) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.followItem(this, mcc$backing);
        mcc$changed();
    }

    /** The item of the stack; an empty stack, also one that is used up, answers with the air item (its count set again it is what it was). */
    public Item getItem() {
        return isEmpty() ? legacyconnector.v1_12_2.net.minecraft.init.Items.AIR : item;
    }

    /**
     * The item also of a used-up stack, for the few places where 1.12.2 read the field and not {@code getItem}. Everything else answers as air once the
     * stack is used up; what a mod of 1.8 to 1.10 asks of such a stack goes through {@code Redirects1102}.
     */
    private Item mcc$used() {
        return item != null ? item : legacyconnector.v1_12_2.net.minecraft.init.Items.AIR;
    }

    /** The item whatever the size, null for none: what {@code getItem} said up to 1.10.2. */
    public Item mcc$item() {
        return item;
    }

    public int getCount() {
        return isEmpty() ? 0 : stackSize;
    }

    public void setCount(int count) {
        this.stackSize = count;
        mcc$changed();
        mcc$writeCount();
    }

    public void grow(int count) {
        if (mcc$backing != null) stackSize = mcc$backing.getCount();
        this.stackSize += count;
        mcc$changed();
        mcc$writeCount();
    }

    public void shrink(int count) {
        if (mcc$backing != null) stackSize = mcc$backing.getCount();
        this.stackSize -= count;
        mcc$changed();
        mcc$writeCount();
    }

    /**
     * Where a stack read from a modern inventory goes back to when it changes (a player's held item, an inventory slot): the
     * legacy code holds the very stack the slot had in 1.12.2 and shrinks or damages it in place.
     */
    private transient java.util.function.Consumer<ItemStack> mcc$sink;

    public ItemStack mcc$bind(java.util.function.Consumer<ItemStack> sink) {
        if (this != EMPTY) this.mcc$sink = sink;
        return this;
    }

    private void mcc$changed() {
        var sink = mcc$sink;
        if (sink != null) sink.accept(this);
    }

    /** The stack whose item is answering {@link #getMetadata} on this thread: asked again from there, the stored value. */
    private static final ThreadLocal<ItemStack> mcc$askingMetadata = new ThreadLocal<>();

    /**
     * Forge: the item answers ({@code Item.getMetadata(stack)}), so one that keeps its subtype in the tag is what it says. Only asked
     * where a mod's class declares the method; conversions, saves and the layer's own comparisons read {@link #mcc$rawDamage}.
     */
    public int getMetadata() {
        Item item = getItem();
        if (!org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(item.getClass(), "getMetadata", ItemStack.class)) {
            return mcc$rawDamage();
        }
        ItemStack outer = mcc$askingMetadata.get();
        if (outer == this) return mcc$rawDamage();
        mcc$askingMetadata.set(this);
        try {
            return item.getMetadata(this);
        } finally {
            mcc$askingMetadata.set(outer);
        }
    }

    /** Forge: the item decides where a stack's damage lives ({@code Item.getDamage}). */
    public int getItemDamage() {
        return getItem().getDamage(this);
    }

    public void setItemDamage(int damage) {
        getItem().setDamage(this, damage);
    }

    /** The stored damage/metadata value (read through to a view's modern stack). */
    public int mcc$rawDamage() {
        if (item != null && item.mcc$stackView != null && getTagCompound() != null) {
            int shown = item.mcc$stackView.damage(stackTagCompound.mcc$modern());
            if (shown >= 0) return shown;
        }
        var b = mcc$backing;
        if (b != null && (mcc$worn(b) || mcc$stackDurability())) itemDamage = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.storedDamage(b);
        else if (b != null && item != null && !b.isEmpty()) mcc$followNumber(b);
        return itemDamage;
    }

    /** The modern stack's damage is wear; an unbreakable one keeps what it had, though the game no longer calls it damageable. */
    private static boolean mcc$worn(net.minecraft.world.item.ItemStack b) {
        return b.has(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
    }

    /** The item's durability depends on the stack: its damage lives in the modern stack's damage value although that item has no durability. */
    private boolean mcc$stackDurability() {
        return item != null && org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(item);
    }

    public void mcc$setRawDamage(int damage) {
        if (item != null && item.mcc$stackView != null && getTagCompound() != null
                && item.mcc$stackView.setDamage(stackTagCompound.mcc$modern(), Math.max(0, damage))) {
            mcc$changed();
            return;
        }
        this.itemDamage = damage;
        mcc$changed();
        var b = mcc$backing;
        if (b != null && (mcc$worn(b) || mcc$stackDurability())) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.storeDamage(b, Math.max(0, damage));
        else if (b != null && !b.isEmpty() && item != null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.followSubtype(this, b, damage);
            mcc$sawNumber(b);
        }
    }

    public int getMaxStackSize() {
        return getItem().getItemStackLimit(this);
    }

    public int getMaxDamage() {
        return getItem().getMaxDamage(this);
    }

    public boolean isItemStackDamageable() {
        if (isEmpty() || item.getMaxDamage(this) <= 0) return false; // an empty stack takes no damage and keeps what it has
        NBTTagCompound tag = getTagCompound();
        return tag == null || !tag.getBoolean("Unbreakable");
    }

    public boolean isStackable() {
        return getMaxStackSize() > 1 && (!isItemStackDamageable() || !isItemDamaged());
    }

    public boolean isItemDamaged() {
        return isItemStackDamageable() && item.isDamaged(this); // Forge asks the item (default: its damage is above 0)
    }

    public boolean hasTagCompound() {
        mcc$refreshTag();
        return !isEmpty() && stackTagCompound != null;
    }

    public NBTTagCompound getTagCompound() {
        mcc$refreshTag();
        return stackTagCompound;
    }

    public void setTagCompound(NBTTagCompound tag) {
        boolean says = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.hasParts(tag);
        if (mcc$backing == null) {
            if (says) { // these count, also once the tag is taken away again
                var parts = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.partsOf(item, tag);
                if (parts != null) mcc$modernExtra = parts;
            } else if (tag == null && mcc$modernExtra != null) { // the mod takes its own data away, what it never knew stays
                var parts = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.hasParts(stackTagCompound)
                        ? stackTagCompound.mcc$modern().get(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS).copy() : mcc$hiddenParts();
                stackTagCompound = null;
                mcc$putParts(parts);
                mcc$bareTag = null;
                mcc$changed();
                return;
            }
        }
        this.mcc$bareTag = says ? null : tag;
        this.stackTagCompound = tag;
        mcc$changed();
        if (mcc$backing != null) mcc$commit();
    }

    /** The parts {@link #mcc$bareTag} keeps quiet about, or null. */
    private net.minecraft.nbt.Tag mcc$hiddenParts() {
        if (mcc$bareTag == null || stackTagCompound != mcc$bareTag || isEmpty()) return null;
        boolean live = mcc$backing != null;
        if (!live && mcc$modernExtra == null) return null;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.partsTag(live ? mcc$backing : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(this),
                item, itemDamage, stackTagCompound);
    }

    public void setTagInfo(String key, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase value) {
        mcc$refreshTag();
        if (stackTagCompound == null) stackTagCompound = new NBTTagCompound();
        stackTagCompound.setTag(key, value);
        mcc$changed();
        if (mcc$backing != null) mcc$commit();
    }

    public NBTTagCompound getSubCompound(String key) {
        mcc$refreshTag();
        return stackTagCompound != null && stackTagCompound.hasKey(key, 10) ? stackTagCompound.getCompoundTag(key) : null;
    }

    public void removeSubCompound(String key) {
        mcc$refreshTag();
        if (stackTagCompound != null && stackTagCompound.hasKey(key, 10)) stackTagCompound.removeTag(key);
        if (mcc$backing != null) mcc$commit();
    }

    public boolean hasDisplayName() {
        NBTTagCompound display = getSubCompound("display");
        return display != null && display.hasKey("Name", 8) || mcc$modernName() != null;
    }

    /**
     * A name given by modern code (anvil, rename command) lives in the custom name component, not in the legacy {@code display} tag; 1.12 code
     * that checks a stack's display name (a ritual wanting a sword renamed) reads it from here (#695). Null when the stack has none.
     */
    public String mcc$modernName() {
        NBTTagCompound display = getSubCompound("display");
        if (display != null && display.hasKey("Name", 8)) return null;
        net.minecraft.network.chat.Component name = null;
        if (mcc$backing != null) {
            if (mcc$backing.getComponentsPatch().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) != null) name = mcc$backing.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        } else if (mcc$modernExtra != null) {
            var held = mcc$modernExtra.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
            if (held != null && held.isPresent()) name = held.get();
        }
        return name == null ? null : name.getString();
    }

    public ItemStack setStackDisplayName(String name) {
        getOrCreateSubCompound("display").setString("Name", name);
        if (mcc$backing != null) mcc$commit();
        return this;
    }

    public void clearCustomName() {
        NBTTagCompound display = getSubCompound("display");
        if (display != null) {
            display.removeTag("Name");
            if (display.isEmpty()) removeSubCompound("display");
        }
        if (stackTagCompound != null && stackTagCompound.isEmpty()) stackTagCompound = null;
        if (mcc$backing != null) {
            mcc$backing.remove(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
            mcc$commit();
        } else if (mcc$modernExtra != null && mcc$modernExtra.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) != null) {
            var b = net.minecraft.core.component.DataComponentPatch.builder();
            for (var e : mcc$modernExtra.entrySet()) {
                if (e.getKey() == net.minecraft.core.component.DataComponents.CUSTOM_NAME) continue;
                @SuppressWarnings("unchecked") var type = (net.minecraft.core.component.DataComponentType<Object>) e.getKey();
                if (e.getValue().isPresent()) b.set(type, e.getValue().get());
            }
            mcc$modernExtra = b.build();
            String key = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS;
            if (stackTagCompound != null && stackTagCompound.mcc$modern().get(key) instanceof net.minecraft.nbt.CompoundTag parts) {
                parts.remove("minecraft:custom_name");
                if (parts.isEmpty()) stackTagCompound.mcc$modern().remove(key);
                if (stackTagCompound.isEmpty()) stackTagCompound = null;
            }
        }
    }

    public int getRepairCost() {
        NBTTagCompound tag = getTagCompound();
        return tag != null && tag.hasKey("RepairCost", 3) ? tag.getInteger("RepairCost") : 0;
    }

    public void setRepairCost(int cost) {
        mcc$refreshTag();
        if (stackTagCompound == null || isEmpty()) stackTagCompound = new NBTTagCompound();
        stackTagCompound.setInteger("RepairCost", cost);
        if (mcc$backing != null) mcc$commit();
    }

    public EnumRarity getRarity() {
        return getItem().getRarity(this);
    }

    public boolean hasEffect() {
        return getItem().hasEffect(this);
    }

    public boolean isItemEnchantable() {
        return getItem().isEnchantable(this) && !isItemEnchanted();
    }

    public int getMaxItemUseDuration() {
        return getItem().getMaxItemUseDuration(this);
    }

    public EnumAction getItemUseAction() {
        return getItem().getItemUseAction(this);
    }

    public float getDestroySpeed(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return getItem().getDestroySpeed(this, state);
    }

    public boolean canHarvestBlock(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return getItem().canHarvestBlock(state, this);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, float hitX, float hitY,
            float hitZ) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.ItemUse1122.onBlock(this, getItem(), player, world, pos, hand, side, hitX, hitY, hitZ);
    }

    private static void mcc$countUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, Item used) {
        if (player != null) player.addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatList.getObjectUseStats(used));
    }

    public legacyconnector.v1_12_2.net.minecraft.util.ActionResult<ItemStack> useItemRightClick(legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return getItem().onItemRightClick(world, player, hand);
    }

    /** The player let go of the use key (bow release): the item's own handler runs. */
    public void onPlayerStoppedUsing(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity,
            int timeLeft) {
        getItem().onPlayerStoppedUsing(this, world, entity, timeLeft);
    }

    public ItemStack onItemUseFinish(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return getItem().onItemUseFinish(this, world, entity);
    }

    public void onBlockDestroyed(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        Item used = getItem();
        if (used.onBlockDestroyed(this, world, state, pos, player)) mcc$countUse(player, used);
    }

    public void hitEntity(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        Item used = mcc$used();
        if (used.hitEntity(this, target, player)) mcc$countUse(player, used);
    }

    public boolean interactWithEntity(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return getItem().itemInteractionForEntity(this, player, target, hand);
    }

    public void onCrafting(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, int amount) {
        if (amount > 0 && player != null && !isEmpty() && player.mcc$player() instanceof net.minecraft.server.level.ServerPlayer) {
            player.addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatList.getCraftStats(getItem()), amount);
        }
        getItem().onCreated(this, world, player);
    }

    public void updateAnimation(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, int slot,
            boolean selected) {
        mcc$used().onUpdate(this, world, entity, slot, selected);
    }

    public com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> getAttributeModifiers(
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot) {
        mcc$refreshTag();
        com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> map;
        if (stackTagCompound != null && stackTagCompound.hasKey("AttributeModifiers", 9)) {
            // modifiers written to the stack replace the item's own (1.12)
            map = com.google.common.collect.HashMultimap.create();
            var list = stackTagCompound.getTagList("AttributeModifiers", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound e = list.getCompoundTagAt(i);
                if (e.hasKey("Slot", 8) && !e.getString("Slot").equals(slot.getName())) continue;
                java.util.UUID id = e.getUniqueId("UUID");
                if (id == null || id.getLeastSignificantBits() == 0L || id.getMostSignificantBits() == 0L) continue;
                map.put(e.getString("AttributeName"), new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(id,
                        e.getString("Name"), e.getDouble("Amount"), e.getInteger("Operation")));
            }
        } else {
            map = getItem().getAttributeModifiers(slot, this);
        }
        // Legacy return injectors capture this result local on both paths.
        return map;
    }

    /** Writes an attribute modifier on the stack (its {@code AttributeModifiers} list), for one equipment slot or any when null. */
    public void addAttributeModifier(String attributeName, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier modifier,
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot equipmentSlot) {
        mcc$refreshTag();
        if (stackTagCompound == null) stackTagCompound = new NBTTagCompound();
        if (!stackTagCompound.hasKey("AttributeModifiers", 9)) stackTagCompound.setTag("AttributeModifiers", new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList());
        legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList list = stackTagCompound.getTagList("AttributeModifiers", 10);
        NBTTagCompound e = new NBTTagCompound();
        e.setString("Name", modifier.getName());
        e.setDouble("Amount", modifier.getAmount());
        e.setInteger("Operation", modifier.getOperation());
        e.setUniqueId("UUID", modifier.getID());
        e.setString("AttributeName", attributeName);
        if (equipmentSlot != null) e.setString("Slot", equipmentSlot.getName());
        list.appendTag(e);
    }

    public boolean isItemEqualIgnoreDurability(ItemStack other) {
        return !isItemStackDamageable() ? isItemEqual(other) : !other.isEmpty() && item == other.item;
    }

    public static boolean areItemsEqualIgnoreDurability(ItemStack a, ItemStack b) {
        if (a == b) return true;
        return !a.isEmpty() && !b.isEmpty() && a.isItemEqualIgnoreDurability(b);
    }

    /** 1.8, client only: the same count, item, damage and tag. */
    public boolean getIsItemStackEqual(ItemStack other) {
        return other != null && !other.isEmpty() && getCount() == other.getCount() && mcc$used() == other.getItem()
                && getItemDamage() == other.getItemDamage() && areItemStackTagsEqual(this, other);
    }

    /** Forge: the tags each stack's item sends to clients. */
    public static boolean areItemStackShareTagsEqual(ItemStack a, ItemStack b) {
        NBTTagCompound mine = a.getItem().getNBTShareTag(a), other = b.getItem().getNBTShareTag(b);
        return mcc$sameTag(mine, other) && org.kylebeep.legacyconnector.v1_12_2.bridge.SentStacks1122.sameUnsaid(a, b);
    }

    /** {@link #areItemStackShareTagsEqual} of a recipe's input: a stack with modern parts is good for one that asks for none. */
    public static boolean mcc$shareTagsFit(ItemStack wanted, ItemStack given) {
        return mcc$sameTag(wanted.getItem().getNBTShareTag(wanted), given.getItem().getNBTShareTag(given))
                && org.kylebeep.legacyconnector.v1_12_2.bridge.SentStacks1122.fits(wanted, given);
    }

    /** Whether two tags say the same in the old game's words; the parts it had none for are {@link #mcc$sameCaps}' to compare. */
    public static boolean mcc$sameTag(NBTTagCompound a, NBTTagCompound b) {
        if (a == b) return true;
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.hasParts(a) || org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.hasParts(b)) {
            a = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(a);
            b = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(b);
        }
        return a == null ? b == null : a.equals(b);
    }

    /** Forge: equal as the client sees them (the share tag instead of the full tag). */
    public static boolean areItemStacksEqualUsingNBTShareTag(ItemStack a, ItemStack b) {
        if (a.isEmpty() && b.isEmpty()) return true;
        return !a.isEmpty() && !b.isEmpty() && a.getCount() == b.getCount() && a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
                && mcc$sameVariant(a, b) && areItemStackShareTagsEqual(a, b);
    }

    /**
     * Whether the capability data of two stacks match (Forge): equal when both stacks' serializable capabilities save the same data, or
     * neither has any.
     */
    public boolean areCapsCompatible(ItemStack other) {
        var mine = mcc$capabilities() instanceof legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher d ? d : null;
        var theirs = other != null && other.mcc$capabilities() instanceof legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher d
                ? d : null;
        if (mine == null) return theirs == null || theirs.areCompatible(null);
        return mine.areCompatible(theirs);
    }

    /** The modern player behind a legacy entity, when it is one in creative mode. */
    private static boolean mcc$creative(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        return entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().instabuild;
    }

    /**
     * Damages the stack as 1.12 did: unbreaking may save the damage and a stack that breaks shrinks by one, with the sound and the statistic. A held or
     * worn view is damaged through the modern stack (which does all that); creative players' stacks are not damaged.
     */
    public void damageItem(int amount, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        if (mcc$creative(entity) || !isItemStackDamageable()) return;
        var b = mcc$backing;
        if (b != null && entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l
                && l.level() instanceof net.minecraft.server.level.ServerLevel) {
            net.minecraft.world.entity.EquipmentSlot slot = null;
            if (!b.isEmpty()) for (var s : net.minecraft.world.entity.EquipmentSlot.values()) if (slot == null && l.getItemBySlot(s) == b) slot = s;
            if (slot != null) {
                b.hurtAndBreak(org.kylebeep.legacyconnector.v1_12_2.adapter.OwnWear1122.hit(b, amount), l, slot);
                return;
            }
        }
        var random = entity == null ? null : entity.getRNG();
        if (attemptDamageItem(amount, random == null ? new java.util.Random() : random,
                entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP mp ? mp : null)) {
            Item broken = mcc$used();
            if (entity != null) {
                entity.renderBrokenItemStack(this); // before the shrink: the particles are the item's
                // the server lets the game tell of a held item's break (above); the holder's hand is empty here by then
                var holder = entity.mcc$living();
                if (holder != null && holder.level().isClientSide) {
                    org.kylebeep.legacyconnector.core.BrokenOnClient.heard(holder, org.kylebeep.legacyconnector.core.BrokenOnClient.hand(holder, b));
                }
            }
            shrink(1);
            if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
                var stat = legacyconnector.v1_12_2.net.minecraft.stats.StatList.getObjectBreakStats(broken);
                if (stat != null) player.addStat(stat);
            }
            mcc$setRawDamage(0); // the field itself: an item that keeps its damage elsewhere was not asked
        }
    }

    /** Adds damage after unbreaking's chance to save each point; true when the stack broke. */
    public boolean attemptDamageItem(int amount, java.util.Random random, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
        if (!isItemStackDamageable()) return false;
        if (amount > 0) {
            int unbreaking = legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(
                    legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByLocation("unbreaking"), this);
            // a huge hit (an instant-kill source through ISpecialArmor) would roll billions of times
            if (unbreaking > 0) amount = org.kylebeep.legacyconnector.core.LargeHits.left(amount, points -> {
                int left = points;
                for (int i = 0; i < points; i++) {
                    if (legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentDurability.negateDamage(this, unbreaking, random)) left--;
                }
                return left;
            });
            if (amount <= 0) return false;
        }
        if (player != null && amount != 0 && player.mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) {
            net.minecraft.advancements.CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(sp, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(this),
                    getItemDamage() + amount);
        }
        // all of it, as an item that pays with energy has to pay; as a long, for a huge amount wrapped negative and repaired the item
        setItemDamage(Math.clamp((long) getItemDamage() + amount, Integer.MIN_VALUE, Integer.MAX_VALUE));
        return getItemDamage() > getMaxDamage();
    }

    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        var caps = mcc$capabilities();
        return caps != null && caps.hasCapability(capability, facing);
    }

    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        var caps = mcc$capabilities();
        return caps == null ? null : caps.getCapability(capability, facing);
    }

    /** {@link #mcc$caps} of stacks that cannot carry them (no mixin runs in a unit test). */
    private static final java.util.Map<net.minecraft.world.item.ItemStack, Object[]> CAPS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * A modern stack's item, capability provider and the legacy stack it was made for, or null: every legacy object made for the same modern stack
     * answers with the same instances (Forge: one ItemStack object). They live in the modern stack and go with it.
     */
    private static Object[] mcc$caps(net.minecraft.world.item.ItemStack modern) {
        return (Object) modern instanceof org.kylebeep.legacyconnector.core.LegacyViewHolder h ? h.legacyconnector$legacyCaps() : CAPS.get(modern);
    }

    private static void mcc$caps(net.minecraft.world.item.ItemStack modern, Object[] caps) {
        if (modern.isEmpty()) return; // the shared empty stack is nobody's
        if ((Object) modern instanceof org.kylebeep.legacyconnector.core.LegacyViewHolder h) h.legacyconnector$legacyCaps(caps);
        else CAPS.put(modern, caps);
    }

    /** The modern stack this legacy one stands for (weak: a throw-away legacy stack must not keep it alive); capabilities are keyed on it. */
    private java.lang.ref.WeakReference<net.minecraft.world.item.ItemStack> mcc$capKey;
    /** Capability data handed over by {@link #copy()} (Forge: copy = serialise + deserialise the capabilities). */
    private NBTTagCompound mcc$capNbt;
    /** What {@link #mcc$caps} said of {@link #mcc$capKey}'s stack when this one was made from it: still true when that stack is gone. */
    private Object[] mcc$capKnown;

    static {
        org.kylebeep.legacyconnector.core.LegacyStackData.keeper(new org.kylebeep.legacyconnector.core.LegacyStackData.Keeper() {
            @Override
            public void keep(net.minecraft.world.item.ItemStack stack) {
                mcc$keepCaps(stack);
            }

            @Override
            public void beforeComparing(net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
                if (a == b || a.isEmpty() || b.isEmpty() || a.getItem() != b.getItem()) return;
                mcc$keepCaps(a);
                mcc$keepCaps(b);
                if (a.isComponentsPatchEmpty() && b.isComponentsPatchEmpty()) return;
                var type = org.kylebeep.legacyconnector.core.LegacyStackData.capsType();
                if (type == null) return;
                boolean has = a.has(type);
                if (has == b.has(type)) return;
                // Forge made the providers with the stack: one nobody asked for holds what a new one holds
                var other = has ? b : a;
                var view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(other);
                if (!view.mcc$mayKeepCaps()) return;
                view.mcc$capabilities();
                mcc$keepCaps(other);
            }
        });
    }

    /** Brings the component of a modern stack up to date with its live provider. One nobody asked for its capabilities has nothing newer. */
    private static void mcc$keepCaps(net.minecraft.world.item.ItemStack modern) {
        Object[] known = modern.isEmpty() ? null : mcc$caps(modern);
        if (known == null) return;
        var type = org.kylebeep.legacyconnector.core.LegacyStackData.capsType();
        if (type == null) return;
        try {
            var data = mcc$write(known[1]);
            if (data == null) {
                if (modern.has(type)) modern.remove(type);
            } else if (!data.mcc$modern().equals(modern.get(type))) {
                modern.set(type, data.mcc$modern().copy());
            }
        } catch (RuntimeException | LinkageError e) {
            mcc$capsFailed(modern.getItem(), e); // what was saved before stays
        }
    }

    /** What a provider saves (Forge's {@code ForgeCaps}), null when nothing. */
    private static NBTTagCompound mcc$write(Object provider) {
        if (!(provider instanceof legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher d) || !d.mcc$saves()) return null;
        NBTTagCompound data = d.serializeNBT();
        return data == null || data.getKeySet().isEmpty() ? null : data;
    }

    private static int mcc$capFailures;

    private static void mcc$capsFailed(Object item, Throwable e) {
        if (mcc$capFailures++ < 5) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Stacks").warn("The capability data of a stack of {} could not be handled", item, e);
    }

    /** {@link Item#mcc$capKinds}: this many failures and more in a row count as {@link #CAPS_NONE}. */
    private static final int CAPS_FAILED = 3, CAPS_NONE = 100, CAPS_SAVED = 101;

    private int mcc$capKind() {
        return item.getHasSubtypes() ? itemDamage : 0;
    }

    /** Remembers whether stacks like this one have something to save, so the others are not all asked. */
    private void mcc$learnCaps(boolean saves) {
        if (saves) item.mcc$capKinds.put(mcc$capKind(), CAPS_SAVED);
        else item.mcc$capKinds.merge(mcc$capKind(), CAPS_NONE, (was, now) -> was == CAPS_SAVED ? was : now);
    }

    /** Whether the capabilities of this stack can hold data that is saved, compared and copied. */
    private boolean mcc$mayKeepCaps() {
        if (item == null) return false;
        if (mcc$capabilitiesMade && mcc$capabilities != null)
            return mcc$capabilities instanceof legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher d && d.mcc$saves();
        int kind = item.mcc$capKinds.getOrDefault(mcc$capKind(), 0);
        return kind == CAPS_SAVED || kind < CAPS_FAILED || mcc$storedCaps() != null;
    }

    /** The modern stack this one stands for, or null. */
    private net.minecraft.world.item.ItemStack mcc$capStack() {
        if (mcc$backing != null && !mcc$backing.isEmpty()) return mcc$backing;
        var key = mcc$capKey == null ? null : mcc$capKey.get();
        return key == null || key.isEmpty() ? null : key;
    }

    /** The data a new provider of this stack starts with: the modern stack's, else what the stack was made with. Not to be changed. */
    private NBTTagCompound mcc$storedCaps() {
        var type = org.kylebeep.legacyconnector.core.LegacyStackData.capsType();
        var key = type == null ? null : mcc$capStack();
        var data = key == null ? null : key.get(type);
        if (data != null) return new NBTTagCompound(data);
        return mcc$capNbt == null || mcc$capNbt.getKeySet().isEmpty() ? null : mcc$capNbt;
    }

    /** Forgets the providers and their data: the stack starts again with {@code data} (its own from here on, or null). */
    private void mcc$resetCaps(NBTTagCompound data) {
        mcc$capabilitiesMade = false;
        mcc$capabilities = null;
        mcc$capMaker = null;
        mcc$capKnown = null;
        mcc$capNbt = data;
        if (mcc$backing == null) {
            mcc$capKey = null;
            return;
        }
        if (mcc$backing.isEmpty()) return;
        mcc$caps(mcc$backing, null);
        var type = org.kylebeep.legacyconnector.core.LegacyStackData.capsType();
        if (type == null) return;
        if (data == null || data.getKeySet().isEmpty()) mcc$backing.remove(type);
        else mcc$backing.set(type, data.mcc$modern().copy());
    }

    /** Makes the capabilities this stack already made the ones every legacy view of {@code modern} answers with (Forge: one ItemStack object). */
    public void mcc$shareCaps(net.minecraft.world.item.ItemStack modern) {
        if (mcc$capabilitiesMade && mcc$capabilities != null && modern != null && !modern.isEmpty()) {
            Object[] known = mcc$caps(modern);
            if (known == null || known[0] != item) mcc$caps(modern, new Object[] {item, mcc$capabilities, mcc$capMaker});
        }
    }

    /** The capability providers of a modern stack that is replaced by another one standing for the same legacy stack. */
    public static void mcc$moveCaps(net.minecraft.world.item.ItemStack from, net.minecraft.world.item.ItemStack to) {
        if (from == to || from == null || to == null || to.isEmpty()) return;
        Object[] known = mcc$caps(from);
        if (known != null) mcc$caps(to, known);
    }

    public void mcc$capKey(net.minecraft.world.item.ItemStack modern) {
        boolean none = modern == null || modern.isEmpty();
        this.mcc$capKey = none ? null : new java.lang.ref.WeakReference<>(modern);
        this.mcc$capKnown = none ? null : mcc$caps(modern);
        var type = none ? null : org.kylebeep.legacyconnector.core.LegacyStackData.capsType();
        var data = type == null ? null : modern.get(type);
        if (data != null) this.mcc$capNbt = new NBTTagCompound(data); // the component's own, only read
    }

    /** The legacy stack {@link #mcc$capabilities} was made for, when that is another one. */
    private java.lang.ref.WeakReference<ItemStack> mcc$capMaker;

    /**
     * Many providers keep their state (energy, a tank) in the tag of the stack they were made for. That stack may have been a throw-away copy, or the view of a modern
     * stack that was replaced since: it stands for {@code key} from now on, so what the provider reads and writes is the stack in the game. Two copies stay copies.
     */
    private void mcc$follow(net.minecraft.world.item.ItemStack key) {
        ItemStack maker = mcc$capMaker == null ? null : mcc$capMaker.get();
        if (maker == null || maker == this || key == null || key.isEmpty() || maker.item != item) return;
        if (mcc$backing == key) mcc$commit(); // what this view changed is what the provider reads
        if (maker.mcc$backing == key) return;
        if (maker.mcc$backing != null || mcc$backing != null) maker.mcc$rebind(key);
    }

    /** Makes this stack, whatever it says, the live view of a modern stack. What it still had to write goes to the stack it was the view of. */
    public void mcc$rebind(net.minecraft.world.item.ItemStack modern) {
        if (mcc$backing != modern) mcc$commit();
        mcc$bind(modern);
        mcc$seenData = this; // nothing the stack holds: it is read again before the next use
        mcc$seenPatch = null;
        mcc$numberItem = null;
    }

    /** The provider {@code Item.initCapabilities} and {@code AttachCapabilitiesEvent<ItemStack>} attach to the stack, made once per stack as Forge did. */
    @SuppressWarnings("unchecked")
    private legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider mcc$capabilities() {
        if (mcc$capabilitiesMade && mcc$capabilities != null && mcc$backing != null) mcc$follow(mcc$backing);
        if (!mcc$capabilitiesMade && !isEmpty()) {
            mcc$capabilitiesMade = true;
            net.minecraft.world.item.ItemStack key = mcc$backing != null && !mcc$backing.isEmpty() ? mcc$backing : mcc$capKey == null ? null : mcc$capKey.get();
            if (key != null) {
                Object[] known = mcc$caps(key);
                if (known != null) {
                    mcc$capKnown = known;
                    if (known[0] == item) {
                        mcc$capabilities = (legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider) known[1];
                        mcc$capMaker = (java.lang.ref.WeakReference<ItemStack>) known[2];
                        mcc$follow(key);
                    }
                    return mcc$capabilities;
                }
            }
            if (key == null && mcc$capKnown != null && mcc$capKnown[0] == item) {
                mcc$capMaker = (java.lang.ref.WeakReference<ItemStack>) mcc$capKnown[2];
                return mcc$capabilities = (legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider) mcc$capKnown[1];
            }
            try {
                NBTTagCompound tag = getTagCompound();
                NBTTagCompound stored = mcc$storedCaps();
                NBTTagCompound capNbt = stored != null ? (NBTTagCompound) stored.copy() : tag != null && tag.hasKey("ForgeCaps", 10) ? tag.getCompoundTag("ForgeCaps") : null;
                var provider = item.initCapabilities(this, capNbt);
                // vanilla's buckets and the generated buckets had Forge's FluidBucketWrapper
                if (provider == null) provider = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.bucketCapabilities(this);
                var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
                java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider> attached = java.util.Map.of();
                if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent.Item.class)) {
                    var event = new legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent.Item(mcc$used(), this);
                    bus.post(event);
                    attached = event.getCapabilities();
                }
                if (item instanceof legacyconnector.v1_12_2.baubles.api.IBauble bauble)
                    attached = legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities.mcc$withBauble(bauble, provider, attached);
                if (!attached.isEmpty() || provider instanceof legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable<?>
                        || capNbt != null && !org.kylebeep.legacyconnector.core.AbsentModData.unattached(capNbt.mcc$modern(), java.util.Set.of()).isEmpty()) {
                    var d = new legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher(attached, provider);
                    if (capNbt != null) {
                        Throwable failed = d.mcc$load(capNbt);
                        if (failed != null) mcc$capsFailed(item.getRegistryName(), failed);
                    }
                    provider = d;
                }
                mcc$capabilities = provider;
                mcc$learnCaps(provider instanceof legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher d && d.mcc$saves());
                if (provider != null) {
                    mcc$capMaker = new java.lang.ref.WeakReference<>(this);
                    if (key != null) mcc$caps(key, new Object[] {item, provider, mcc$capMaker});
                }
            } catch (RuntimeException | LinkageError e) {
                mcc$capabilities = null;
                item.mcc$capKinds.merge(mcc$capKind(), 1, (was, one) -> was >= CAPS_NONE ? was : was + one);
                mcc$capsFailed(item.getRegistryName(), e);
            }
        }
        return mcc$capabilities;
    }

    /**
     * The capability data of this stack as Forge saved it ({@code ForgeCaps}), null when there is none: what its providers hold, or, while nobody asked for
     * them, the data the stack came with. Forge also wrote what new providers hold; without that they start the same way.
     */
    public NBTTagCompound mcc$capsToNbt() {
        if (item == null) return null;
        Object p = mcc$capabilitiesMade ? mcc$capabilities : null;
        if (p == null) {
            var key = mcc$capStack();
            Object[] known = key == null ? mcc$capKnown : mcc$caps(key);
            if (known != null && known[0] == item) p = known[1];
        }
        if (p != null) {
            try {
                NBTTagCompound c = mcc$write(p);
                return c == null ? null : (NBTTagCompound) c.copy();
            } catch (RuntimeException | LinkageError e) {
                mcc$capsFailed(item.getRegistryName(), e);
            }
        }
        NBTTagCompound stored = mcc$storedCaps();
        return stored == null ? null : (NBTTagCompound) stored.copy();
    }

    /** The display name as a translation key (display.LocName), translated where it is shown. */
    public ItemStack setTranslatableName(String key) {
        getOrCreateSubCompound("display").setString("LocName", key);
        return this;
    }

    /** The {@code ench} list: compounds of a numeric enchantment id and a level. */
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList getEnchantmentTagList() {
        mcc$refreshTag();
        return stackTagCompound != null ? stackTagCompound.getTagList("ench", 10) : new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
    }

    public void addEnchantment(legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment, int level) {
        if (stackTagCompound == null) stackTagCompound = new NBTTagCompound();
        if (!stackTagCompound.hasKey("ench", 9)) stackTagCompound.setTag("ench", new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList());
        legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList list = stackTagCompound.getTagList("ench", 10);
        NBTTagCompound e = new NBTTagCompound();
        e.setShort("id", (short) legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentID(enchantment));
        e.setShort("lvl", (short) (byte) level);
        list.appendTag(e);
    }

    public NBTTagCompound getOrCreateSubCompound(String key) {
        mcc$refreshTag();
        if (stackTagCompound == null) stackTagCompound = new NBTTagCompound();
        if (!stackTagCompound.hasKey(key, 10)) stackTagCompound.setTag(key, new NBTTagCompound());
        return stackTagCompound.getCompoundTag(key);
    }

    /** Bounded snapshot for read-only diagnostics. Returns null when an exact lightweight copy cannot be made. */
    public ItemStack mcc$diagnosticCopy(int maxTagBytes) {
        if (isEmpty() || mcc$backing != null || mcc$modernExtra != null || mcc$capNbt != null || mcc$capKey != null || mcc$capabilitiesMade) return null;
        NBTTagCompound tag = getTagCompound();
        if (tag != null && tag.mcc$modern().sizeInBytes() > maxTagBytes) return null;
        ItemStack snapshot = new ItemStack(item, stackSize, mcc$rawDamage());
        if (tag != null) snapshot.setTagCompound(tag.copy());
        return snapshot;
    }

    /** The size as it was last set, also of a stack that counts as empty: 1.10 and older had no such stacks, their mods read the plain field. */
    public int mcc$size() {
        if (mcc$backing == null) return stackSize;
        int count = mcc$backing.getCount();
        return count == 0 && stackSize < 0 ? stackSize : count;
    }

    public ItemStack copy() {
        return this == EMPTY ? EMPTY : mcc$copyOfAnySize();
    }

    /** The copy of 1.12.2 and before looks at no size: item, damage and tag of a used-up stack stay, and it is a stack again once its count is set. */
    public ItemStack mcc$copyOfAnySize() {
        if (!isEmpty()) mcc$refreshTag();
        // Copy the stored metadata, not the item's potentially computed damage. Item.getDamage
        // may itself copy the stack (for example to inspect a fluid capability).
        ItemStack copy = new ItemStack(item, stackSize, mcc$rawDamage());
        if (stackTagCompound != null) copy.stackTagCompound = (NBTTagCompound) stackTagCompound.copy();
        copy.mcc$capNbt = mcc$capsToNbt();
        copy.mcc$deepslate = mcc$deepslate;
        copy.mcc$shownAsOre = mcc$shownAsOre;
        copy.mcc$modernExtra = mcc$backing != null && !mcc$backing.isEmpty()
                ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.modernOnly(mcc$backing) : mcc$modernExtra;
        copy.mcc$bookBaseline = mcc$backing != null && !mcc$backing.isEmpty()
                && mcc$backing.has(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT)
                ? (mcc$seenTag == null ? new net.minecraft.nbt.CompoundTag() : mcc$seenTag.copy())
                : mcc$bookBaseline == null ? null : mcc$bookBaseline.copy();
        if (mcc$bareTag != null) copy.mcc$putParts(mcc$hiddenParts()); // the copy's tag is its own
        return copy;
    }

    public ItemStack splitStack(int amount) {
        int n = Math.min(amount, stackSize);
        ItemStack out = copy();
        out.setCount(n);
        shrink(n);
        return out;
    }

    public boolean isItemEqual(ItemStack other) {
        return !other.isEmpty() && item == other.item && mcc$rawDamage() == other.mcc$rawDamage();
    }

    public static boolean areItemsEqual(ItemStack a, ItemStack b) {
        return a == b || !a.isEmpty() && !b.isEmpty() && a.isItemEqual(b);
    }

    public static boolean areItemStackTagsEqual(ItemStack a, ItemStack b) {
        if (a.isEmpty() && b.isEmpty()) return true;
        if (a.isEmpty() || b.isEmpty()) return false;
        if (!mcc$sameVariant(a, b)) return false;
        return mcc$sameTag(a.stackTagCompound, b.stackTagCompound) && mcc$sameCaps(a, b);
    }

    /**
     * {@link #areCapsCompatible} without making the providers of stacks known to have nothing to save. 1.8.9 did not compare the capabilities and merged two
     * bags into one: its mods get the later rule, which loses nothing. The parts of a modern item no tag of the old game has a place for count too, so
     * that two compasses for different places do not become two for one.
     */
    public static boolean mcc$sameCaps(ItemStack a, ItemStack b) {
        return (!a.mcc$mayKeepCaps() && !b.mcc$mayKeepCaps() || a.areCapsCompatible(b))
                && org.kylebeep.legacyconnector.v1_12_2.bridge.SentStacks1122.sameUnsaid(a, b);
    }

    /**
     * Whether two stacks of the same item and metadata are one modern item: a deepslate ore reads as the ore's own item to legacy code
     * (recipes accept it), but it must not stack onto the stone one. Asked wherever stacks are compared for merging, with the tags.
     */
    public static boolean mcc$sameVariant(ItemStack a, ItemStack b) {
        return a.mcc$deepslate == b.mcc$deepslate || a.item != b.item || a.mcc$rawDamage() != b.mcc$rawDamage()
                || org.kylebeep.legacyconnector.core.flatten.RecipeCallers.matching();
    }

    public static boolean areItemStacksEqual(ItemStack a, ItemStack b) {
        if (a.isEmpty() && b.isEmpty()) return true;
        return !a.isEmpty() && !b.isEmpty() && a.stackSize == b.stackSize && a.item == b.item && a.mcc$rawDamage() == b.mcc$rawDamage() && areItemStackTagsEqual(a, b);
    }

    public String getUnlocalizedName() {
        return getItem().getUnlocalizedName(this);
    }

    public String getTranslationKey() {
        return getItem().getTranslationKey(this);
    }

    public boolean getHasSubtypes() {
        return getItem().getHasSubtypes();
    }

    /** Whether the stack carries a non-empty {@code ench} list. */
    public boolean isItemEnchanted() {
        return stackTagCompound != null && stackTagCompound.hasKey("ench", 9) && stackTagCompound.getTagList("ench", 10).tagCount() > 0;
    }

    public String getDisplayName() {
        NBTTagCompound display = getSubCompound("display");
        if (display != null && display.hasKey("Name", 8)) return display.getString("Name");
        String renamed = mcc$modernName();
        if (renamed != null) return renamed;
        if (display != null && display.hasKey("LocName", 8)) return mcc$text(display.getString("LocName")); // setTranslatableName
        String n = getItem().getItemStackDisplayName(this);
        return n != null ? n : getUnlocalizedName();
    }

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        if (!isEmpty()) mcc$refreshTag(); // the tag is saved as the game's stack is now, and the parts in it
        var name = item == null ? null : item.getRegistryName();
        tag.setString("id", name == null ? "minecraft:air" : name.toString());
        org.kylebeep.legacyconnector.v1_12_2.bridge.SavedItems1122.write(tag, item);
        tag.setByte("Count", (byte) (this == EMPTY ? 1 : stackSize)); // the original's was made with 1
        tag.setShort("Damage", (short) mcc$rawDamage());
        if (stackTagCompound != null) tag.setTag("tag", stackTagCompound);
        NBTTagCompound caps = mcc$capsToNbt();
        if (caps != null) tag.setTag("ForgeCaps", caps);
        if (mcc$deepslate) tag.setBoolean("mcc$deepslate", true);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.writeExtra(this, tag);
        return tag;
    }

    @Override
    public String toString() {
        return stackSize + "x" + (item == null ? "air" : item.getUnlocalizedName()) + "@" + itemDamage;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        return writeToNBT(new NBTTagCompound());
    }

    /** Forge 1.12.2 took the tag and the capability data of the saved stack only: item, count and damage stay. */
    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        ItemStack parsed = new ItemStack(tag);
        this.mcc$capNbt = parsed.mcc$capNbt; // for providers not made yet, as in Forge
        setTagCompound(parsed.stackTagCompound);
        if (mcc$backing == null && parsed.mcc$modernExtra != null) mcc$modernExtra = parsed.mcc$modernExtra;
    }

    /** Takes over all of the saved stack: a stack changed in place into another one, as up to 1.10.2. */
    public void mcc$become(NBTTagCompound tag) {
        ItemStack parsed = new ItemStack(tag);
        this.item = parsed.item;
        this.stackSize = parsed.stackSize;
        this.itemDamage = parsed.itemDamage;
        this.stackTagCompound = parsed.stackTagCompound;
        this.mcc$bareTag = null;
        this.mcc$deepslate = parsed.mcc$deepslate;
        this.mcc$modernExtra = parsed.mcc$modernExtra;
        this.mcc$capNbt = parsed.mcc$capNbt; // for providers not made yet, as in Forge
    }

    /**
     * Up to 1.10.2 (1.11 made it the constructor): reads the item, count, damage and tag into this stack. Data without a tag leaves the tag the stack has;
     * an unknown item leaves the stack without one, with the count and damage of the data. The item may change the tag it was given.
     */
    public void readFromNBT(NBTTagCompound nbt) {
        mcc$readFromNBT(nbt, Item.getByNameOrId(nbt.getString("id")));
    }

    /** {@link #readFromNBT} with the item already looked up (1.8 also knew numeric ids). */
    public void mcc$readFromNBT(NBTTagCompound nbt, Item byName) {
        Item found = org.kylebeep.legacyconnector.v1_12_2.bridge.SavedItems1122.read(nbt, byName);
        setItem(found);
        setCount(nbt.getByte("Count"));
        int damage = Math.max(0, nbt.getShort("Damage"));
        // an item that keeps its damage in the tag: not into the tag that is replaced below
        if (found != null && found.mcc$stackView != null) this.itemDamage = damage;
        else mcc$setRawDamage(damage);
        // what writeToNBT and the constructor of this class keep beside them
        mcc$resetCaps(nbt.hasKey("ForgeCaps", 10) ? nbt.getCompoundTag("ForgeCaps") : null);
        this.mcc$deepslate = nbt.getBoolean("mcc$deepslate");
        var beside = nbt.mcc$modern().get(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS);
        // the parts of what this stack was are not those of what it becomes
        if (mcc$backing == null) stackTagCompound = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(stackTagCompound);
        this.mcc$modernExtra = null;
        if (beside != null && mcc$backing == null && !nbt.hasKey("tag", 10)) mcc$takeParts(beside);
        else if (beside != null && mcc$backing != null && !mcc$backing.isEmpty()) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.applyParts(beside, mcc$backing);
        if (nbt.hasKey("tag", 10)) {
            NBTTagCompound tag = nbt.getCompoundTag("tag");
            if (beside instanceof net.minecraft.nbt.CompoundTag parts) tag = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withParts(tag, parts);
            setTagCompound(tag);
            if (found != null) {
                found.updateItemStackNBT(tag); // the answer was dropped
                if (mcc$backing != null) mcc$commit();
            }
        }
    }

    // ------------------------------------------------------------------ more 1.12.2 / Forge stack API

    /** Forge: a stack whose capabilities start with this data ({@code ForgeCaps}). */
    public ItemStack(Item item, int amount, int meta, NBTTagCompound capNBT) {
        this(item, amount, meta);
        this.mcc$capNbt = capNBT;
    }

    private int mcc$animationsToGo;

    public int getAnimationsToGo() {
        return mcc$animationsToGo;
    }

    public void setAnimationsToGo(int animations) {
        this.mcc$animationsToGo = animations;
    }

    /** The name as a chat component: "[name]", italic when renamed. */
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getTextComponent() {
        var name = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(getDisplayName());
        if (hasDisplayName()) name.getStyle().setItalic(true);
        var text = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("[").appendSibling(name).appendText("]");
        if (!isEmpty()) {
            text.getStyle().setHoverEvent(new legacyconnector.v1_12_2.net.minecraft.util.text.event.HoverEvent(legacyconnector.v1_12_2.net.minecraft.util.text.event.HoverEvent.Action.SHOW_ITEM,
                    new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(writeToNBT(new NBTTagCompound()).toString())));
            text.getStyle().setColor(getItem().getForgeRarity(this).getColor());
        }
        return text;
    }

    /** The item frame showing this stack (set by legacy frames; a view of a modern stack asks its modern frame). */
    private legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame mcc$itemFrame;

    public boolean isOnItemFrame() {
        return getItemFrame() != null;
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame getItemFrame() {
        if (mcc$itemFrame != null) return mcc$itemFrame;
        var b = mcc$backing;
        if (b != null && b.getFrame() != null
                && org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(b.getFrame()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame f) {
            return f;
        }
        return null;
    }

    public void setItemFrame(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame frame) {
        this.mcc$itemFrame = frame;
        var b = mcc$backing;
        if (b != null && (frame == null || frame.mcc$entity instanceof net.minecraft.world.entity.decoration.ItemFrame)) b.setEntityRepresentation(frame == null ? null : frame.mcc$entity);
    }

    /** Forge: whether the item may edit blocks in adventure mode. */
    public boolean canEditBlocks() {
        return getItem().canItemEditBlocks();
    }

    /** Adventure mode: whether the stack's {@code CanDestroy} list names the block. */
    public boolean canDestroy(legacyconnector.v1_12_2.net.minecraft.block.Block blockIn) {
        if (blockIn == canDestroyCacheBlock) return canDestroyCacheResult;
        canDestroyCacheBlock = blockIn;
        return canDestroyCacheResult = mcc$names("CanDestroy", blockIn);
    }

    /** Adventure mode: whether the stack's {@code CanPlaceOn} list names the block. */
    public boolean canPlaceOn(legacyconnector.v1_12_2.net.minecraft.block.Block blockIn) {
        if (blockIn == canPlaceOnCacheBlock) return canPlaceOnCacheResult;
        canPlaceOnCacheBlock = blockIn;
        return canPlaceOnCacheResult = mcc$names("CanPlaceOn", blockIn);
    }

    /** The last block each question was about and its answer: 1.12 kept both on the stack, and a new tag did not reset them. */
    private legacyconnector.v1_12_2.net.minecraft.block.Block canDestroyCacheBlock;
    private boolean canDestroyCacheResult;
    private legacyconnector.v1_12_2.net.minecraft.block.Block canPlaceOnCacheBlock;
    private boolean canPlaceOnCacheResult;

    private boolean mcc$names(String key, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        NBTTagCompound tag = getTagCompound();
        if (block == null || tag == null || !tag.hasKey(key, 9)) return false;
        var list = tag.getTagList(key, 8);
        for (int i = 0; i < list.tagCount(); ++i) {
            if (legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(list.getStringTagAt(i)) == block) return true;
        }
        return false;
    }

    /** Forge: whether a sneaking player still activates the clicked block with this stack. */
    public boolean doesSneakBypassUse(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return isEmpty() || getItem().doesSneakBypassUse(this, world, pos, player);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUseFirst(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn,
            legacyconnector.v1_12_2.net.minecraft.world.World worldIn, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, float hitX, float hitY, float hitZ) {
        Item used = getItem();
        var result = used.onItemUseFirst(playerIn, worldIn, pos, side, hitX, hitY, hitZ, hand);
        if (result == legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS) mcc$countUse(playerIn, used);
        return result;
    }

    /**
     * The tooltip as 1.12.2 built it, line by line, with {@code ItemTooltipEvent} at its end. The game's own tooltip posts the event itself
     * ({@code EventBridge1122}); this is the list a mod asks for, so either way it is posted once. Server-safe (translations through the shim's I18n).
     */
    public java.util.List<String> getTooltip(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn,
            legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag advanced) {
        boolean details = advanced != null && advanced.isAdvanced();
        java.util.List<String> list = new java.util.ArrayList<>();
        String s = getDisplayName();
        if (hasDisplayName()) s = "\u00a7o" + s;
        s += "\u00a7r";
        if (details) {
            String close = "";
            if (!s.isEmpty()) {
                s += " (";
                close = ")";
            }
            int id = Item.getIdFromItem(getItem());
            s += getHasSubtypes() ? String.format("#%04d/%d%s", id, getItemDamage(), close) : String.format("#%04d%s", id, close);
        } else if (!hasDisplayName() && getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.FILLED_MAP) {
            s += " #" + getItemDamage();
        }
        list.add(s);
        NBTTagCompound tag = getTagCompound();
        int hidden = tag != null && tag.hasKey("HideFlags", 99) ? tag.getInteger("HideFlags") : 0;
        if ((hidden & 32) == 0) {
            try {
                getItem().addInformation(this, playerIn == null ? null : playerIn.getEntityWorld(), list, advanced);
            } catch (RuntimeException | LinkageError e) {
                // a tooltip that needs the client shows without the item's lines
            }
        }
        if (tag != null) mcc$tagLines(tag, hidden, details, list);
        if ((hidden & 2) == 0) mcc$modifierLines(playerIn, list);
        if (tag != null) {
            if (tag.getBoolean("Unbreakable") && (hidden & 4) == 0) list.add("\u00a79" + mcc$text("item.unbreakable"));
            if ((hidden & 8) == 0) mcc$blockLines(tag, "CanDestroy", "item.canBreak", list);
            if ((hidden & 16) == 0) mcc$blockLines(tag, "CanPlaceOn", "item.canPlace", list);
        }
        if (details) {
            if (isItemDamaged()) list.add(mcc$text("item.durability", getMaxDamage() - getItemDamage(), getMaxDamage()));
            var name = getItem().getRegistryName();
            if (name != null) list.add("\u00a78" + name);
            if (tag != null) list.add("\u00a78" + mcc$text("item.nbt_tags", tag.getKeySet().size()));
        }
        legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onItemTooltip(this, playerIn, list, advanced);
        return list;
    }

    private static String mcc$text(String key, Object... args) {
        return args.length == 0 ? legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(key)
                : legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocalFormatted(key, args);
    }

    /** The enchantments, the dyed colour and the lore. */
    private void mcc$tagLines(NBTTagCompound tag, int hidden, boolean details, java.util.List<String> list) {
        if ((hidden & 1) == 0) {
            var enchantments = getEnchantmentTagList();
            for (int i = 0; i < enchantments.tagCount(); i++) {
                NBTTagCompound e = enchantments.getCompoundTagAt(i);
                var enchantment = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByID(e.getShort("id"));
                if (enchantment != null) list.add(enchantment.getTranslatedName(e.getShort("lvl")));
            }
        }
        if (!tag.hasKey("display", 10)) return;
        NBTTagCompound display = tag.getCompoundTag("display");
        if (display.hasKey("color", 3)) {
            list.add(details ? mcc$text("item.color", String.format("#%06X", display.getInteger("color"))) : "\u00a7o" + mcc$text("item.dyed"));
        }
        if (display.getTagId("Lore") == 9) {
            var lore = display.getTagList("Lore", 8);
            for (int i = 0; i < lore.tagCount(); i++) list.add("\u00a75\u00a7o" + lore.getStringTagAt(i));
        }
    }

    private void mcc$modifierLines(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, java.util.List<String> list) {
        for (var slot : legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.values()) {
            var modifiers = getAttributeModifiers(slot);
            if (modifiers == null || modifiers.isEmpty()) continue;
            list.add("");
            list.add(mcc$text("item.modifiers." + slot.getName()));
            for (var entry : modifiers.entries()) {
                var modifier = entry.getValue();
                double amount = modifier.getAmount();
                boolean total = false;
                // the constants themselves, as 1.12.2 compared them: a modifier read from the stack's tag is shown as an addition
                if (player != null && modifier.getID() == Item.ATTACK_DAMAGE_MODIFIER) {
                    amount += player.getEntityAttribute(legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ATTACK_DAMAGE).getBaseValue();
                    amount += legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getModifierForCreature(this,
                            legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEFINED);
                    total = true;
                } else if (player != null && modifier.getID() == Item.ATTACK_SPEED_MODIFIER) {
                    amount += player.getEntityAttribute(legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ATTACK_SPEED).getBaseValue();
                    total = true;
                }
                int operation = modifier.getOperation();
                double shown = operation == 1 || operation == 2 ? amount * 100.0D : amount;
                String name = mcc$text("attribute.name." + entry.getKey());
                if (total) list.add(" " + mcc$text("attribute.modifier.equals." + operation, DECIMALFORMAT.format(shown), name));
                else if (amount > 0.0D) list.add("\u00a79 " + mcc$text("attribute.modifier.plus." + operation, DECIMALFORMAT.format(shown), name));
                else if (amount < 0.0D) list.add("\u00a7c " + mcc$text("attribute.modifier.take." + operation, DECIMALFORMAT.format(-shown), name));
            }
        }
    }

    /** The blocks an adventure mode player may break or place the stack on. */
    private static void mcc$blockLines(NBTTagCompound tag, String key, String title, java.util.List<String> list) {
        if (!tag.hasKey(key, 9)) return;
        var names = tag.getTagList(key, 8);
        if (names.tagCount() == 0) return;
        list.add("");
        list.add("\u00a77" + mcc$text(title));
        for (int i = 0; i < names.tagCount(); i++) {
            var block = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(names.getStringTagAt(i));
            list.add("\u00a78" + (block != null ? block.getLocalizedName() : "missingno"));
        }
    }

    /**
     * 1.8: uses the stack on a block. 1.12 items read the stack from the player's hand, so it is put there for the call when it is another one (mods use
     * stacks of their own through a fake player); what the hand holds after the call is what is left of it.
     */
    public boolean onItemUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, float hitX, float hitY, float hitZ) {
        if (isEmpty() || player == null) return false;
        var hand = legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND;
        ItemStack held = player.getHeldItem(hand);
        boolean swap = held != this;
        if (swap) player.setHeldItem(hand, this);
        try {
            return onItemUse(player, world, pos, hand, side, hitX, hitY, hitZ) == legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
        } finally {
            if (swap) {
                ItemStack left = player.getHeldItem(hand);
                if (left != this) setCount(left.isEmpty() ? 0 : left.getItem() == mcc$used() ? left.getCount() : getCount());
                player.setHeldItem(hand, held);
            }
        }
    }

    /** 1.8 had one list for every slot: here the one of the slot the item is made for. */
    public com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> getAttributeModifiers() {
        return getAttributeModifiers(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.getSlotForItemStack(this));
    }
}
