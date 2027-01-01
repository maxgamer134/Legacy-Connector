package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The 1.20.1 item NBT API ({@code getTag}, {@code getOrCreateTag}, {@code setTag}, {@code ItemStack.of}, {@code save}, ...) over 1.21.1 data components.
 * The loader redirects every call of these methods here.
 *
 * <p>Mapping: everything a mod stores is the {@code minecraft:custom_data} component; the keys vanilla gave a component of their own are converted in both
 * directions ({@link LiveItemTag}: the number keys, {@link ItemTagKeys}: all others). Components with no 1.20.1 key stay in the stack and survive {@link #save}
 * through the component form that {@link #of} reads back.</p>
 *
 * <p>{@link #getOrCreateTag} and {@link #getTag} return the same live tag; the first gives the stack an (empty) custom data, the second and the write methods
 * add one only when a key of the mod's own is written. Component values are immutable and shared between stack copies, so a stack gets a private copy of its
 * custom data the first time a tag is handed out; that copy stays the stack's live tag (1.20.1 code writes
 * {@code stack.getOrCreateTag().putInt(k, stack.getOrCreateTag().getInt(k) + 1)} and expects both calls to give the same object), and {@link #unshareCopy}
 * gives a copied stack its own. {@link #setTag} writes only the keys whose value differs from the stack's.</p>
 */
public final class ItemStackNbt {
    private ItemStackNbt() {}

    // ------------------------------------------------------------------ item parser results (1.20.1: item + nbt, 1.21.1: item holder + component patch)

    /** {@code ItemParser.parseForItem(HolderLookup<Item>, StringReader)}: the parser is an object over the registries now. */
    public static net.minecraft.commands.arguments.item.ItemParser.ItemResult parseForItem(net.minecraft.core.HolderLookup lookup, com.mojang.brigadier.StringReader reader)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.core.HolderLookup.Provider provider = MigrateContext.provider();
        if (provider == null || provider == net.minecraft.core.RegistryAccess.EMPTY) // before any server or level: a provider of the built-in registries
            provider = net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.asLookup(),
                    net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup()));
        return OldItemArguments1201.parse(new net.minecraft.commands.arguments.item.ItemParser(provider), reader);
    }

    /** {@code ItemResult.nbt()}: the tag a 1.20.1 stack of this result would have carried (null when none). */
    public static CompoundTag itemResultNbt(net.minecraft.commands.arguments.item.ItemParser.ItemResult result) {
        return getTag(new ItemStack(result.item(), 1, result.components()));
    }

    // ------------------------------------------------------------------ reading

    /** The 1.20.1 {@code getTag}: null when the stack carries no data a 1.20.1 stack would have had a tag for. */
    /**
     * {@code NbtUtils.compareNbt(a, b, partial)} for legacy code: {@link #getTag} hands out a live view (a {@code CompoundTag} subclass), and 1.21.1's
     * compare first requires both tags to be of the very same class, so a stack's tag never matched a plain one (a partial NBT ingredient matched no
     * potion). The live view is compared as its plain copy.
     */
    public static boolean compareNbt(net.minecraft.nbt.Tag a, net.minecraft.nbt.Tag b, boolean partial) {
        return net.minecraft.nbt.NbtUtils.compareNbt(plain(a), plain(b), partial);
    }

    private static net.minecraft.nbt.Tag plain(net.minecraft.nbt.Tag t) {
        return LiveItemTag.isView(t) || t instanceof LiveFluidTag ? t.copy() : t;
    }

    public static CompoundTag getTag(ItemStack stack) {
        if (stack.isEmpty()) {
            ItemStack kept = emptied(stack);
            return kept != null ? getTag(kept) : EMPTY_TAGS.isEmpty() ? null : EMPTY_TAGS.get(stack);
        }
        ItemFluidTag1201.adopt(stack);
        CustomData data = WaitingItemData.adopt(stack, stack.get(DataComponents.CUSTOM_DATA));
        // an explicitly empty custom data is an empty tag, as in 1.20.1 (`if (!hasTag()) setTag(new CompoundTag()); getTag().put(...)` is a common pattern)
        if (data != null) return new LiveItemTag(stack, detach(stack, data)); // live: a mod that mutates what hasTag/getTag handed out keeps working
        // no custom data yet: the same live view, which takes custom data only when the mod writes a key of its own. A damageable item always has one: 1.20.1's
        // constructor gave every such stack a tag ({Damage:0}), so getTag never answered null for one (a flask's effect list read from it)
        LiveItemTag view = LiveItemTag.pending(stack);
        return depletable(stack) || !view.isEmpty() ? view : null;
    }

    /** The live tag to write into: like {@link #getOrCreateTag}, but a stack without custom data gets it only for a key of the mod's own. */
    static LiveItemTag view(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? LiveItemTag.pending(stack) : new LiveItemTag(stack, detach(stack, data));
    }

    private static final java.lang.reflect.Constructor<CustomData> SHARING = sharingConstructor();

    private static java.lang.reflect.Constructor<CustomData> sharingConstructor() {
        try {
            java.lang.reflect.Constructor<CustomData> c = CustomData.class.getDeclaredConstructor(CompoundTag.class);
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(c, true);
            return c;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * A pending view's first write: the stack's custom data becomes a tag sharing the view's map (later writes through the view land in the stack, as
     * into the 1.20.1 tag). If the stack got custom data meanwhile, the view's keys are merged into it instead.
     */
    static void attachShared(ItemStack stack, CompoundTag view) {
        CustomData current = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag plain = LiveItemTag.sharing(view);
        if (current != null || SHARING == null) {
            CompoundTag live = detach(stack, current == null ? CustomData.EMPTY : current);
            for (String key : plain.getAllKeys()) live.put(key, plain.get(key));
            return;
        }
        try {
            CustomData shared = SHARING.newInstance(plain);
            stack.set(DataComponents.CUSTOM_DATA, shared);
            LIVE.put(shared, new java.lang.ref.WeakReference<>(stack));
        } catch (ReflectiveOperationException e) {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(plain));
        }
    }

    /**
     * A detached legacy tag view using the supplied registry context. Unlike {@link #getTag(ItemStack)}, this method never detaches
     * or replaces CUSTOM_DATA on the source stack, so it is safe for read-only compatibility projections.
     */
    public static CompoundTag getTagCopy(ItemStack stack, HolderLookup.Provider provider) {
        if (stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag out = data == null ? new CompoundTag() : data.copyTag();
        for (ItemTagKeys.Key key : ItemTagKeys.all()) {
            if (!key.present(stack) || !key.on(stack)) continue;
            Tag value = key.value(stack, out.tags, provider);
            if (value != null) out.put(key.name, value);
        }
        LiveItemTag.addNumbers(stack, out);
        return out.isEmpty() ? null : out;
    }

    /**
     * Reconstructs the complete 1.20.1 ItemStack tag visible to MobBucketItem after entity spawning.
     *
     * <p>The normal legacy tag view restores vanilla componentized keys and residual CUSTOM_DATA. Bucket entity data is then
     * overlaid key-by-key, and ENTITY_DATA is restored under EntityTag. Every returned compound is detached; the stack is not
     * modified. Dedicated components win over colliding residual custom data.</p>
     */
    public static CompoundTag getBucketTag(ItemStack stack, HolderLookup.Provider provider) {
        if (stack.isEmpty()) return new CompoundTag();
        CompoundTag legacy = getTagCopy(stack, provider);
        if (legacy == null) legacy = new CompoundTag();
        return appendEntityStackComponents(stack, legacy);
    }

    /**
     * Reconstructs the nullable 1.20.1 ItemStack root tag used by EntityType.spawn(ItemStack).
     *
     * <p>Unlike MobBucketItem's post-spawn getOrCreateTag path, EntityType.spawn(ItemStack)
     * called getTag(), which returned null when the stack had no legacy root data. Preserve
     * that distinction while also projecting BUCKET_ENTITY_DATA and ENTITY_DATA into their
     * old root-tag locations. The returned tag is detached and the stack is never mutated.</p>
     *
     * <p>A mob spawned without an item has no stack: 1.20.1's and 1.21.1's {@code spawn(level, null, player, ...)} both test for it.</p>
     */
    public static CompoundTag getSpawnTag(@Nullable ItemStack stack, HolderLookup.Provider provider) {
        if (stack == null || stack.isEmpty()) return null;

        CompoundTag legacy = getTagCopy(stack, provider);
        CustomData bucketData = stack.get(DataComponents.BUCKET_ENTITY_DATA);
        CustomData entityData = stack.get(DataComponents.ENTITY_DATA);
        boolean hasBucketData = bucketData != null && !bucketData.isEmpty();
        boolean hasEntityData = entityData != null && !entityData.isEmpty();

        if (legacy == null && !hasBucketData && !hasEntityData) return null;
        if (legacy == null) legacy = new CompoundTag();
        return appendEntityStackComponents(stack, legacy);
    }

    /** Applies dedicated bucket/entity data components to a detached legacy root-tag view. */
    private static CompoundTag appendEntityStackComponents(ItemStack stack, CompoundTag legacy) {
        CustomData bucketData = stack.get(DataComponents.BUCKET_ENTITY_DATA);
        if (bucketData != null && !bucketData.isEmpty()) {
            CompoundTag bucket = bucketData.copyTag();
            for (String key : bucket.getAllKeys()) {
                Tag value = bucket.get(key);
                if (value != null) legacy.put(key, value.copy());
            }
        }

        CustomData entityData = stack.get(DataComponents.ENTITY_DATA);
        if (entityData != null && !entityData.isEmpty()) {
            legacy.put("EntityTag", entityData.copyTag());
        }
        return legacy;
    }

    /** 1.20.1 (and 1.16.5 to 1.19.2): the stack is not empty and its tag holds something. */
    public static boolean hasTag(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CompoundTag tag = getTag(stack);
        return tag != null && !tag.isEmpty();
    }

    // ------------------------------------------------------------------ empty stacks

    /**
     * Tags of stacks without an item ({@code ItemStack.EMPTY}, a stack of air). The tag was a plain field: {@code getOrCreateTag}, {@code setTag} and
     * {@code addTagElement} wrote it and {@code getTag} read it back without asking whether the stack is empty (only {@code hasTag} did), and
     * {@code EMPTY.copy()} is {@code EMPTY}, so a mod can build data on "an empty copy" and read it again (Forge 1.20.1-47.4.0 ItemStack). 1.21.1's empty
     * stacks answer no components. Weak keys compare by identity.
     */
    private static final java.util.Map<ItemStack, CompoundTag> EMPTY_TAGS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** A stack whose count reached 0 to a stack of one over the same item and components: its 1.20.1 tag stayed readable and writable. */
    private static final java.util.Map<ItemStack, ItemStack> EMPTIED = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private static final java.lang.reflect.Field ITEM = stackField("item"), COMPONENTS = stackField("components");
    private static final java.lang.reflect.Constructor<ItemStack> OVER = overConstructor();

    private static java.lang.reflect.Field stackField(String name) {
        try {
            java.lang.reflect.Field f = ItemStack.class.getDeclaredField(name);
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(f, true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static java.lang.reflect.Constructor<ItemStack> overConstructor() {
        try {
            java.lang.reflect.Constructor<ItemStack> c = ItemStack.class.getDeclaredConstructor(net.minecraft.world.level.ItemLike.class, int.class,
                    net.minecraft.core.component.PatchedDataComponentMap.class);
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(c, true);
            return c;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Forge's field {@code ItemStack.delegate}, the holder {@code getItem()} read. */
    public static net.minecraft.core.Holder.Reference<Item> delegate(ItemStack stack) {
        if (ITEM == null) return stack.isEmpty() ? null : stack.getItem().builtInRegistryHolder();
        try {
            Item item = (Item) ITEM.get(stack);
            return item == null ? null : item.builtInRegistryHolder();
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /**
     * A write of {@code ItemStack.delegate}: the stack becomes one of that item and keeps its count and tag (Create: Steam 'n' Rails fills a paint pitcher
     * in place). 1.21.1's components sit on the item's defaults, so what the stack changed goes onto the new item's.
     */
    public static void setDelegate(ItemStack stack, net.minecraft.core.Holder.Reference<Item> delegate) {
        if (stack == ItemStack.EMPTY || delegate == null || ITEM == null || COMPONENTS == null) return;
        try {
            Item item = delegate.value();
            var old = (net.minecraft.core.component.PatchedDataComponentMap) COMPONENTS.get(stack);
            if (old == null) return;
            var patch = old.asPatch();
            ITEM.set(stack, item);
            COMPONENTS.set(stack, net.minecraft.core.component.PatchedDataComponentMap.fromPatch(item.components(), patch));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("The item of a stack cannot be changed", e);
        }
    }

    /** Forge's private {@code ItemStack.forgeInit()}: the capabilities are gathered anew, for the item the stack is of now (here on the next question). */
    public static void forgeInit(ItemStack stack) {
        legacyconnector.v1_20_1.Caps1201.forget(stack);
    }

    /** The stack of one sharing the components of {@code stack}, whose count is 0; null for a stack without an item. */
    private static ItemStack emptied(ItemStack stack) {
        if (stack == ItemStack.EMPTY || ITEM == null || COMPONENTS == null || OVER == null) return null;
        try {
            Item item = (Item) ITEM.get(stack);
            if (item == null || item == net.minecraft.world.item.Items.AIR) return null;
            Object components = COMPONENTS.get(stack);
            ItemStack kept = EMPTIED.get(stack);
            if (kept == null || COMPONENTS.get(kept) != components) {
                kept = OVER.newInstance(item, 1, components);
                EMPTIED.put(stack, kept);
            }
            return kept.isEmpty() ? null : kept;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** A private custom data tag that writes through to the stack; the number keys that are components now go to them ({@link LiveItemTag}). */
    public static CompoundTag getOrCreateTag(ItemStack stack) {
        if (stack.isEmpty()) {
            ItemStack kept = emptied(stack);
            return kept != null ? getOrCreateTag(kept) : EMPTY_TAGS.computeIfAbsent(stack, s -> new CompoundTag());
        }
        ItemFluidTag1201.adopt(stack);
        CustomData data = WaitingItemData.adopt(stack, stack.get(DataComponents.CUSTOM_DATA));
        LiveItemTag tag = new LiveItemTag(stack, detach(stack, data == null ? CustomData.EMPTY : data));
        tag.absorb(); // asking for a tag to write into: number keys left in the custom data move to their components now (getTag only reads)
        return tag;
    }

    /** Custom data instances made live for one stack (weak keys compare by identity). */
    private static final java.util.Map<CustomData, java.lang.ref.WeakReference<ItemStack>> LIVE = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    static boolean isLive(ItemStack stack, CustomData data) {
        if (data == null) return false;
        java.lang.ref.WeakReference<ItemStack> owner = LIVE.get(data);
        return owner != null && owner.get() == stack;
    }

    private static CompoundTag detach(ItemStack stack, CustomData data) {
        if (stack.get(DataComponents.CUSTOM_DATA) == data && isLive(stack, data)) return data.getUnsafe();
        CustomData fresh = CustomData.of(data.getUnsafe());
        stack.set(DataComponents.CUSTOM_DATA, fresh);
        WaitingItemData.replaced(data, fresh);
        LIVE.put(fresh, new java.lang.ref.WeakReference<>(stack));
        return fresh.getUnsafe();
    }

    /** After {@code ItemStack.copy()}: a source stack with a live tag keeps writing into it, so the copy gets the data as its own, as 1.20.1 deep-copied the tag. */
    public static void unshareCopy(ItemStack source, ItemStack copy) {
        if (copy == source || copy.isEmpty()) return;
        if (!LIVE.isEmpty()) unshareLive(source, copy);
        WaitingItemData.copied(source, copy);
    }

    private static void unshareLive(ItemStack source, ItemStack copy) {
        CustomData data = source.get(DataComponents.CUSTOM_DATA);
        if (data != null && copy.get(DataComponents.CUSTOM_DATA) == data && isLive(source, data))
            copy.set(DataComponents.CUSTOM_DATA, CustomData.of(data.getUnsafe()));
    }

    public static CompoundTag getTagElement(ItemStack stack, String key) {
        CompoundTag tag = getTag(stack);
        return tag != null && tag.contains(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : null;
    }

    public static CompoundTag getOrCreateTagElement(ItemStack stack, String key) {
        if (stack.isEmpty()) {
            ItemStack kept = emptied(stack);
            if (kept != null) return getOrCreateTagElement(kept, key);
            CompoundTag own = getOrCreateTag(stack);
            if (!own.contains(key, Tag.TAG_COMPOUND)) own.put(key, new CompoundTag());
            return own.getCompound(key);
        }
        LiveItemTag tag = view(stack);
        // an absent component key: getCompound's tag comes to the stack with its first write, and no empty one is left in the custom data
        boolean onFirstWrite = tag.isComponentKey(key) && tag.get(key) == null;
        if (!onFirstWrite && !tag.contains(key, Tag.TAG_COMPOUND)) tag.put(key, new CompoundTag());
        return tag.getCompound(key);
    }

    // ------------------------------------------------------------------ writing

    /** The 1.20.1 {@code setTag}: null clears; converted keys go to their components, the rest to custom data. */
    public static void setTag(ItemStack stack, CompoundTag tag) {
        if (stack.isEmpty()) {
            ItemStack kept = emptied(stack);
            if (kept != null) setTag(kept, tag);
            else if (tag == null) EMPTY_TAGS.remove(stack);
            else EMPTY_TAGS.put(stack, tag);
            return;
        }
        // through the put-back method, where mods inject into setTag
        if ((Object) stack instanceof LegacyStackTag s) s.setTag(tag);
        else LiveItemTag.replace(stack, tag);
        if (tag != null) verify(stack); // the last thing ItemStack.setTag did, for a tag that is not null
    }

    /** The item's own {@code verifyTagAfterLoad} ({@link LegacyTagVerify}) with the stack's tag, live: what it repairs is written to the stack. */
    public static void verify(ItemStack stack) {
        if (stack.isEmpty() || !((Object) stack.getItem() instanceof LegacyTagVerify own)) return;
        CompoundTag tag = getTag(stack);
        own.verifyTagAfterLoad(tag != null ? tag : LiveItemTag.pending(stack));
    }

    /** A stack read from saved data, a packet or a command (1.20.1 asked only a stack that had a tag). */
    public static void verifyRead(ItemStack stack) {
        if (!stack.isEmpty() && (Object) stack.getItem() instanceof LegacyTagVerify && getTag(stack) != null) verify(stack);
    }

    public static void addTagElement(ItemStack stack, String key, Tag value) {
        ItemStack kept = stack.isEmpty() ? emptied(stack) : stack;
        if (kept != null) view(kept).put(key, value);
        else getOrCreateTag(stack).put(key, value);
    }

    public static void removeTagKey(ItemStack stack, String key) {
        CompoundTag tag = getTag(stack);
        if (tag == null || !tag.contains(key)) return;
        tag.remove(key);
        if (stack.isEmpty()) {
            if (tag.isEmpty()) setTag(stack, null);
            return;
        }
        // 1.20.1 dropped a tag that became empty
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null && data.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
    }

    // ------------------------------------------------------------------ whole stacks

    /** The 1.20.1 {@code ItemStack.save(CompoundTag)}: {@code id}, {@code Count}, {@code tag} for readers of the old form, plus the full component form. */
    public static CompoundTag save(ItemStack stack, CompoundTag out) {
        if (stack.isEmpty()) {
            // 1.20.1 wrote no stack like any other, as air; what the tag held of another stack is not its
            out.putString("id", "minecraft:air");
            out.putByte("Count", (byte) 0);
            for (String key : new String[] {"count", "components", WRITTEN}) out.remove(key);
            return out;
        }
        HolderLookup.Provider provider = MigrateContext.provider();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!registered(stack.getItem())) {
            // never registered: the registry's default name, as 1.16/1.20.1 wrote it (1.21.1's codec throws on the unbound holder)
            out.putString("id", id.toString());
            out.putByte("Count", (byte) Math.min(stack.getCount(), 127));
            out.putInt("count", stack.getCount());
            return out;
        }
        out.putString("id", id.toString());
        out.putByte("Count", (byte) Math.min(stack.getCount(), 127));
        out.putInt("count", stack.getCount());
        CompoundTag legacy = getTag(stack);
        if (legacy != null) out.put("tag", legacy.copy()); // a copy: a saved form that is changed is no longer the stack's
        putCaps(stack, out);
        // 1.21.1's codec throws on a count above 99, which mods' own stacks reach (a barrel's contents); only the components are taken here
        Tag modern = (stack.getCount() > 99 ? stack.copyWithCount(1) : stack).save(provider);
        if (modern instanceof CompoundTag m && m.contains("components", Tag.TAG_COMPOUND)) {
            out.put("components", m.getCompound("components"));
            // what the old "tag" held when it was written: a later read tells from it which keys a mod has changed since
            CompoundTag was = new CompoundTag();
            if (legacy != null) for (String key : legacy.getAllKeys()) was.putLong(key, fingerprint(legacy.get(key)));
            out.put(WRITTEN, was);
        } else {
            // a tag that held another stack: its components would be read before all else
            out.remove("components");
            // a plain stack is marked too: the mark alone says that "Count" is the old count, whatever kind of number a mod puts there
            out.put(WRITTEN, new CompoundTag());
        }
        return out;
    }

    /** In every entry {@link #save} writes; where {@code components} stand beside it: per key of the written {@code tag} its {@link #fingerprint}. */
    public static final String WRITTEN = "legacyconnector:written";

    /** A value's hash that depends on which key holds what ({@code CompoundTag.hashCode} adds key^value, so two values swapped can give the same). */
    private static long fingerprint(Tag value) {
        long h = value.getId();
        if (value instanceof CompoundTag c) {
            for (String key : c.getAllKeys().stream().sorted().toList()) h = (h * 1000003L + key.hashCode()) * 1000003L + fingerprint(c.get(key));
        } else if (value instanceof ListTag list) {
            for (Tag element : list) h = h * 1000003L + fingerprint(element);
        } else {
            h = h * 1000003L + value.hashCode();
        }
        return h;
    }

    /**
     * The count of a saved entry. {@link #save} writes {@code count} and beside it 1.20.1's byte {@code Count}, capped at 127; a {@code Count} that is no
     * longer that, or is gone from an entry this class wrote, was changed by a mod and is what 1.20.1 would read.
     */
    private static int savedCount(CompoundTag tag) {
        boolean old = tag.contains("Count", Tag.TAG_ANY_NUMERIC);
        if (!tag.contains("count", Tag.TAG_ANY_NUMERIC)) return old ? tag.getByte("Count") : tag.contains("components", Tag.TAG_COMPOUND) ? 1 : 0; // 1.20.1 read a stack without a count as none
        int count = tag.getInt("count");
        if (old) return tag.getByte("Count") == (byte) Math.min(count, 127) ? count : tag.getByte("Count");
        return tag.contains(WRITTEN, Tag.TAG_COMPOUND) ? 0 : count;
    }

    /**
     * A stack read from the components of an entry: what a mod changed in the entry's old {@code tag} goes onto it. Keys it left alone are not written, so
     * components without an old form stay. An entry with {@code Count} and {@code count} but without the record (written by an earlier build) is taken as it is.
     */
    private static void applyEdits(ItemStack stack, CompoundTag entry) {
        boolean recorded = entry.contains(WRITTEN, Tag.TAG_COMPOUND);
        if (!recorded && entry.contains("Count")) {
            // the old codec's form (LegacyItemStackCodec): no count of today, and the tag it wrote is the whole tag, so what it says now is what the mod left
            if (entry.contains("count")) return;
            CompoundTag says = entry.contains("tag", Tag.TAG_COMPOUND) ? entry.getCompound("tag") : null, has = getTag(stack);
            if (says == null ? has == null : says.equals(has)) return;
            LiveItemTag.replace(stack, says == null ? null : says.copy());
            verify(stack);
            return;
        }
        CompoundTag was = entry.getCompound(WRITTEN);
        CompoundTag now = entry.getCompound("tag");
        List<String> changed = now.getAllKeys().stream().filter(k -> !was.contains(k) || was.getLong(k) != fingerprint(now.get(k))).toList();
        List<String> removed = was.getAllKeys().stream().filter(k -> !now.contains(k)).toList();
        if (changed.isEmpty() && removed.isEmpty()) return;
        CompoundTag tag = getTag(stack);
        CompoundTag edited = tag == null ? new CompoundTag() : tag.copy();
        for (String key : changed) edited.put(key, now.get(key).copy());
        for (String key : removed) edited.remove(key);
        // not setTag: 1.20.1's ItemStack(CompoundTag) assigned the field and asked the item to verify it
        LiveItemTag.replace(stack, edited.isEmpty() ? null : edited);
        verify(stack);
    }

    /** Whether {@code item} is in the item registry (an item a mod made but never registered has an unbound holder). */
    public static boolean registered(net.minecraft.world.item.Item item) {
        if (BuiltInRegistries.ITEM.getResourceKey(item).isPresent()) return true;
        reportUnregistered(item);
        return false;
    }

    private static final java.util.Set<Class<?>> UNREGISTERED_REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Once per item class: a legacy mod wrote a stack of an item no registration names. Written as 1.16 did (air), but the item itself was never
     * registered, which is the defect to find: the class and the stack trace of the first write say whose it is.
     */
    private static void reportUnregistered(net.minecraft.world.item.Item item) {
        if (item == null || !UNREGISTERED_REPORTED.add(item.getClass())) return;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Items").warn(
                "A legacy mod wrote a stack of an item that was never registered ({}); it is written as air, as 1.16 did",
                item.getClass().getName(), new Throwable("where the stack was written"));
    }

    /**
     * The 1.20.1 {@code ItemStack.of(CompoundTag)}: reads the component form when present, with what was changed in the old keys ({@link #savedCount},
     * {@link #applyEdits}), else the 1.20.1 {@code id}/{@code Count}/{@code tag}.
     */
    public static ItemStack of(CompoundTag tag) {
        if (tag == null) return ItemStack.EMPTY;
        ItemStack other = tag.contains("Damage") ? org.kylebeep.legacyconnector.core.OldStackTags.foreign(tag, "1.20.1") : null;
        if (other != null) return other;
        if (!tag.contains("id", Tag.TAG_STRING)) return ItemStack.EMPTY;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
        if (!org.kylebeep.legacyconnector.core.host.HostRegistries.has(BuiltInRegistries.ITEM, id)) return ItemStack.EMPTY;
        Item item = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, id);
        int count = savedCount(tag);
        if (count != 0 && tag.contains("components", Tag.TAG_COMPOUND)) {
            CompoundTag modern = new CompoundTag();
            modern.putString("id", id.toString());
            int saved = Math.max(1, count);
            modern.putInt("count", Math.min(saved, 99));
            modern.put("components", tag.getCompound("components"));
            ItemStack parsed = ItemStack.parseOptional(MigrateContext.provider(), modern);
            if (!parsed.isEmpty()) {
                if (saved > 99) parsed.setCount(saved);
                takeCaps(parsed, tag); // before the edits, as below
                applyEdits(parsed, tag);
                return parsed;
            }
        }
        ItemStack stack = new ItemStack(item, count);
        takeCaps(stack, tag); // before the tag: what the item checks in it may ask for a capability, and Forge had read them by then
        if (tag.contains("tag", Tag.TAG_COMPOUND)) setTag(stack, tag.getCompound("tag"));
        loaded(stack, MigrateContext.provider());
        return stack;
    }

    private static final String FORGE_CAPS = "ForgeCaps";

    /** What the capabilities attached to a stack save now, where Forge's {@code ItemStack.save} wrote it. */
    private static void putCaps(ItemStack stack, CompoundTag out) {
        if (!org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.isBound()) return;
        legacyconnector.v1_20_1.Caps1201.writeBack(stack);
        CompoundTag caps = stack.get(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get());
        if (caps != null && !caps.isEmpty()) out.put(FORGE_CAPS, caps.copy());
        else out.remove(FORGE_CAPS); // a tag that is written again must not keep what the stack had before
    }

    /**
     * Forge's {@code ItemStack(CompoundTag)} read that data back; the capabilities get it when they are attached. It goes before the component written beside it,
     * which a mod that changes a saved stack does not know.
     */
    private static void takeCaps(ItemStack stack, CompoundTag saved) {
        if (stack.isEmpty() || !saved.contains(FORGE_CAPS) || !org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.isBound()) return;
        // an earlier build of the layer did not know the key: written into a tag of an original world, its component is the newer one
        if (!saved.contains(WRITTEN) && stack.has(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get())) return;
        CompoundTag caps = saved.getCompound(FORGE_CAPS);
        if (caps.isEmpty()) stack.remove(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get());
        else stack.set(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get(), caps.copy());
    }

    /** 0 not asked yet, 1 no translated mixin hooks the constructor, 2 one does. The old form is made for such a mod only: every stack of a world is read here. */
    private static byte loadedHooked;

    private static boolean loadedHooked() {
        byte b = loadedHooked;
        if (b == 0) loadedHooked = b = org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets.hooked("net/minecraft/world/item/ItemStack", "lc$loaded",
                "(Lnet/minecraft/nbt/CompoundTag;)V") ? (byte) 2 : (byte) 1;
        return b == 2;
    }

    /** A stack was read from NBT: the injections of 1.20.1 mods into {@code ItemStack(CompoundTag)} run, given the old form of what was read. */
    public static void loaded(ItemStack stack, HolderLookup.Provider provider) {
        if (stack.isEmpty() || !loadedHooked() || !((Object) stack instanceof LegacyNbtHooks1201.Loaded l)) return;
        CompoundTag old = new CompoundTag();
        old.putString("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        old.putByte("Count", (byte) Math.min(stack.getCount(), 127));
        CompoundTag tag = stack.isComponentsPatchEmpty() ? null : getTagCopy(stack, provider);
        if (tag != null) old.put("tag", tag);
        putCaps(stack, old);
        l.lc$loaded(old);
    }

    public static boolean isSameItemSameTags(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    // ------------------------------------------------------------------ display name

    public static boolean hasCustomHoverName(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_NAME);
    }

    public static ItemStack setHoverName(ItemStack stack, Component name) {
        if (name == null) stack.remove(DataComponents.CUSTOM_NAME);
        else stack.set(DataComponents.CUSTOM_NAME, name);
        return stack;
    }

    /** 1.20.1 {@code ItemStack.resetHoverName()}. */
    public static void resetHoverName(ItemStack stack) {
        stack.remove(DataComponents.CUSTOM_NAME);
    }

    // ------------------------------------------------------------------ converted keys

    /**
     * The 1.20.1 {@code BlockEntityTag} of a stack (null when it has none): the block entity data with the parts 1.21.1 keeps in components of their own (a
     * shulker box's contents, a banner's patterns), which mods' tooltips and previews read. The stack's live tag, as in 1.20.1.
     */
    public static CompoundTag blockEntityTag(ItemStack stack) {
        return getTagElement(stack, "BlockEntityTag");
    }

    /** The 1.20.1 {@code Items} list of a container component ({@code Slot} + the 1.20.1 item form per filled slot); null when it holds nothing. */
    static ListTag containerItems(net.minecraft.world.item.component.ItemContainerContents contents) {
        if (contents == null || contents == net.minecraft.world.item.component.ItemContainerContents.EMPTY) return null;
        net.minecraft.core.NonNullList<ItemStack> slots = net.minecraft.core.NonNullList.withSize(contents.getSlots(), ItemStack.EMPTY);
        contents.copyInto(slots);
        ListTag list = new ListTag();
        for (int i = 0; i < slots.size(); i++) {
            ItemStack s = slots.get(i);
            if (s.isEmpty()) continue;
            CompoundTag t = new CompoundTag();
            t.putByte("Slot", (byte) i);
            list.add(save(s, t));
        }
        return list.isEmpty() ? null : list;
    }

    /** The container component of a 1.20.1 {@code Items} list ({@code Slot} per entry; an entry without one takes the next slot). */
    static net.minecraft.world.item.component.ItemContainerContents containerOf(ListTag items) {
        List<ItemStack> slots = new ArrayList<>();
        int next = 0;
        for (int i = 0; i < items.size(); i++) {
            CompoundTag t = items.getCompound(i);
            int slot = t.contains("Slot", Tag.TAG_ANY_NUMERIC) ? t.getByte("Slot") & 255 : next;
            next = slot + 1;
            ItemStack s = of(t);
            if (s.isEmpty()) continue;
            while (slots.size() <= slot) slots.add(ItemStack.EMPTY);
            slots.set(slot, s);
        }
        return net.minecraft.world.item.component.ItemContainerContents.fromItems(slots);
    }

    /**
     * 1.20.1's {@code getItem().canBeDepleted()} (max damage above 0), which gave a stack its {@code Damage} tag: the item's max_damage component. Not
     * {@code isDamageableItem()}: that also asks for the damage component (just removed while converting) and the unbreakable flag, and mods inject
     * into it with handlers that read the stack's tag through this class (a modifier that makes a tool unbreakable), which would recurse.
     */
    private static boolean depletable(ItemStack stack) {
        return stack.has(DataComponents.MAX_DAMAGE);
    }

    /** The entity an item places, for an EntityTag written without an id: a spawn egg's own type, a painting, an item frame, an armor stand. */
    static net.minecraft.world.entity.EntityType<?> entityTypeOf(ItemStack stack) {
        net.minecraft.world.item.Item item = stack.getItem();
        if (item instanceof net.minecraft.world.item.SpawnEggItem egg) return egg.getType(new ItemStack(item));
        if (item == net.minecraft.world.item.Items.PAINTING) return net.minecraft.world.entity.EntityType.PAINTING;
        if (item == net.minecraft.world.item.Items.ITEM_FRAME) return net.minecraft.world.entity.EntityType.ITEM_FRAME;
        if (item == net.minecraft.world.item.Items.GLOW_ITEM_FRAME) return net.minecraft.world.entity.EntityType.GLOW_ITEM_FRAME;
        if (item instanceof net.minecraft.world.item.ArmorStandItem) return net.minecraft.world.entity.EntityType.ARMOR_STAND;
        return null;
    }
}
