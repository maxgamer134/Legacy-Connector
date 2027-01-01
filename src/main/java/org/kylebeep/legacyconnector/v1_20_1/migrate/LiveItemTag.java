package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.Unbreakable;

/**
 * The tag {@code getTag} and {@code getOrCreateTag} hand a 1.14.4 to 1.20.1 mod: the stack's live custom data, plus the keys that tag held for data
 * 1.21.1 keeps in components. Reading or writing one of those goes to its component: the number keys ({@code Damage}, {@code RepairCost},
 * {@code Unbreakable}, {@code CustomModelData}, a map item's {@code map}) here, all others through {@link ItemTagKeys}. Every other key is the custom data
 * itself (the map is shared, writes land in the stack).
 *
 * <p>A component key is converted when it is asked for, not when the tag is handed out. What is handed out for it stays live, as the one tag of 1.20.1 was:
 * a write into a nested tag or list at any depth writes the component, and a component the game changes meanwhile shows in the nested tag a mod holds. Not
 * seen is a write into a tag the mod made itself after it put it in.</p>
 *
 * <p>{@code Damage} is a component only for items built with durability; on other items it stays plain custom data, as 1.20.1 kept it. A number key a mod
 * wrote before this view existed (in custom data) reads as itself and moves to its component on the next write or merge.</p>
 */
public final class LiveItemTag extends CompoundTag {
    private static final String DAMAGE = "Damage";
    private static final String REPAIR_COST = "RepairCost";
    private static final String UNBREAKABLE = "Unbreakable";
    private static final String CUSTOM_MODEL_DATA = "CustomModelData";
    /** A filled map's id (1.20.1 and older: {@code map} in the stack tag; 1.21.1: the map id component); routed only on a map item. */
    private static final String MAP = "map";
    private static final String[] ROUTED = {DAMAGE, REPAIR_COST, UNBREAKABLE, CUSTOM_MODEL_DATA, MAP};

    private final ItemStack stack;
    /** The component keys handed out so far. */
    private Map<String, Shown> seen;

    LiveItemTag(ItemStack stack, CompoundTag live) {
        super(live.tags);
        this.stack = stack;
    }

    /**
     * A view of a stack that has no custom data yet: it reads like the 1.20.1 tag, and the stack gets custom data only once the mod writes a key of its own
     * into it, sharing this view's map. A read adds nothing, so the stack still stacks and compares with a fresh one, as it did before the mod looked.
     */
    static LiveItemTag pending(ItemStack stack) {
        LiveItemTag tag = new LiveItemTag(stack, new CompoundTag());
        tag.pendingAttach = true;
        return tag;
    }

    private boolean pendingAttach;

    /** A plain tag over the same map as {@code tag} (the custom data a pending view attaches to its stack). */
    static CompoundTag sharing(CompoundTag tag) {
        return new Shared(tag);
    }

    private static final class Shared extends CompoundTag {
        Shared(CompoundTag tag) {
            super(tag.tags);
        }
    }

    /** After a write into the map: a pending view whose map now holds something becomes the stack's custom data. */
    private void settle() {
        if (!pendingAttach || tags.isEmpty()) return;
        pendingAttach = false;
        ItemStackNbt.attachShared(stack, this);
    }

    /** The stack this view reads and writes. */
    ItemStack stack() {
        return stack;
    }

    /** Whether a tag is one of the layer's views (code that asks for the exact class of a tag gets a copy instead). */
    static boolean isView(Tag tag) {
        return tag instanceof LiveItemTag || tag instanceof Nested || tag instanceof NestedList;
    }

    // ------------------------------------------------------------------ the keys that are components

    /** The component key of this name on this stack, or null. */
    private ItemTagKeys.Key bridged(String name) {
        ItemTagKeys.Key key = ItemTagKeys.key(name);
        return key != null && key.on(stack) ? key : null;
    }

    boolean isComponentKey(String name) {
        return bridged(name) != null;
    }

    /** The key's value as a live tag; null when the stack has none. */
    private Tag shown(ItemTagKeys.Key key) {
        Shown s = seen == null ? null : seen.get(key.name);
        if (s != null) {
            s.refresh();
            return s.absent ? null : s.view;
        }
        if (!tags.containsKey(key.name) && !key.present(stack)) return null;
        Tag value = key.value(stack, tags, MigrateContext.provider());
        return value == null ? null : show(key, value, false).view;
    }

    private Shown show(ItemTagKeys.Key key, Tag value, boolean absent) {
        Shown s = new Shown(key, value, absent);
        if (seen == null) seen = new HashMap<>();
        Shown before = seen.put(key.name, s);
        if (before != null) before.detached = true;
        return s;
    }

    /** The shared map. */
    Map<String, Tag> tags() {
        return tags;
    }

    void writeKey(ItemTagKeys.Key key, Tag value) {
        HolderLookup.Provider provider = MigrateContext.provider();
        Tag flags = ItemTagKeys.hideable(key) ? ItemTagKeys.HIDE_FLAGS.value(stack, tags, provider) : null;
        key.write(stack, tags, value, provider);
        if (flags != null) ItemTagKeys.HIDE_FLAGS.write(stack, tags, flags, provider);
        settle();
        if (WaitingItemData.concerns(key.name)) WaitingItemData.written(stack);
    }

    /** One component key's value as handed out, and the components it was read from. */
    private final class Shown {
        private final ItemTagKeys.Key key;
        private Tag view;
        /** The stack has no such key (any more): the view a mod holds is empty until it is written. */
        private boolean absent;
        /** Another tag took the key's place: this one is the mod's own now. */
        private boolean detached;
        /** Being written: the view is what is written, the components are half done. */
        private boolean writing;
        private Object[] from;
        private Tag rest;

        Shown(ItemTagKeys.Key key, Tag value, boolean absent) {
            this.key = key;
            this.absent = absent;
            this.view = wrap(value);
            remember();
        }

        private Tag wrap(Tag value) {
            if (value instanceof CompoundTag c) return new Nested(c.tags, this, true);
            if (value instanceof net.minecraft.nbt.ListTag l) return new NestedList(l, this, true, null);
            return value;
        }

        private void remember() {
            from = key.from(stack);
            rest = tags.get(key.name);
        }

        private boolean current() {
            return rest == tags.get(key.name) && key.from(stack, from);
        }

        /** Takes over what the game changed in the components since; the nested tags a mod holds stay the same objects. */
        void refresh() {
            if (detached || writing || current()) return;
            Tag fresh = key.value(stack, tags, MigrateContext.provider());
            absent = fresh == null;
            if (view instanceof Nested n && (fresh == null || fresh instanceof CompoundTag)) n.sync((CompoundTag) fresh);
            else if (view instanceof NestedList l && (fresh == null || fresh instanceof net.minecraft.nbt.ListTag)) l.sync((net.minecraft.nbt.ListTag) fresh);
            else if (fresh != null) view = wrap(fresh);
            remember();
        }

        void flush() {
            if (detached) return;
            absent = false;
            writing = true;
            try {
                writeKey(key, view);
            } finally {
                writing = false;
            }
            remember();
        }
    }

    /** Whether the tag also holds the key that {@code earlier} is an old name of. */
    private static boolean currentKeyIn(CompoundTag tag, ItemTagKeys.Key earlier, ItemStack stack) {
        for (ItemTagKeys.Key key : ItemTagKeys.all()) {
            if (!key.earlier() && key.sources.length == 1 && key.sources[0] == earlier.sources[0] && tag.tags.containsKey(key.name) && key.on(stack)) return true;
        }
        return false;
    }

    /** Everything {@code setTag} does: the stack's data becomes {@code tag} (null: none). Only what differs from the stack's own is written. */
    public static void replace(ItemStack stack, CompoundTag tag) {
        WaitingItemData.adopt(stack);
        boolean emptyTag = tag != null && tag.isEmpty();
        CompoundTag source = tag == null ? new CompoundTag() : tag.copy();
        net.minecraft.world.item.component.CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        Map<String, Tag> before = data == null ? Map.of() : data.getUnsafe().tags;
        LiveItemTag old = new LiveItemTag(stack, new CompoundTag());
        HolderLookup.Provider provider = MigrateContext.provider();
        Map<String, Tag> custom = new HashMap<>();
        // what no other key says comes first: the others may need it (Damage a max_damage of the stack's own) and write over it. A tag without it takes nothing
        // away: a mod that makes a tag of its own does not know of it
        ItemTagKeys.Key unsaid = ItemTagKeys.UNSAID;
        if (before.containsKey(unsaid.name)) custom.put(unsaid.name, before.get(unsaid.name));
        Tag parts = source.get(unsaid.name);
        source.remove(unsaid.name);
        if (parts != null && !parts.equals(unsaid.value(stack, before, provider))) unsaid.write(stack, custom, parts, provider);
        for (String key : ROUTED) {
            if (!old.routes(key)) continue;
            if (source.get(key) instanceof NumericTag n) {
                Integer value = old.readComponent(key);
                if (value == null || value != n.getAsInt()) old.write(key, n.getAsInt());
                source.remove(key);
            } else {
                old.clear(key);
            }
        }
        Map<ItemTagKeys.Key, Tag> changed = new LinkedHashMap<>();
        Tag flags = null;
        for (ItemTagKeys.Key key : ItemTagKeys.all()) {
            if (key == unsaid) continue;
            Tag rest = before.get(key.name), now = source.get(key.name);
            if (now == null && rest == null && !key.present(stack) || !key.on(stack)) continue;
            if (rest != null) custom.put(key.name, rest);
            if (key == ItemTagKeys.HIDE_FLAGS) flags = now;
            if (now != null && key.earlier() && currentKeyIn(source, key, stack)) {
                custom.put(key.name, now); // 1.20.1 read the current key and left this one alone
                source.remove(key.name);
                continue;
            }
            if (!Objects.equals(key.value(stack, before, provider), now)) changed.put(key, now);
            source.remove(key.name);
        }
        custom.putAll(source.tags);
        // the removals first: the value of one key may be in the component another one leaves (a key and its earlier name)
        for (boolean removals : new boolean[] {true, false}) {
            for (Map.Entry<ItemTagKeys.Key, Tag> e : changed.entrySet()) {
                if (e.getKey() != ItemTagKeys.HIDE_FLAGS && e.getValue() == null == removals) e.getKey().write(stack, custom, e.getValue(), provider);
            }
        }
        // last: a component written above may be one the flags hide
        if (flags != null || changed.containsKey(ItemTagKeys.HIDE_FLAGS)) ItemTagKeys.HIDE_FLAGS.write(stack, custom, flags, provider);
        if (custom.isEmpty() && !emptyTag) stack.remove(DataComponents.CUSTOM_DATA);
        else if (data == null || !before.equals(custom)) {
            CompoundTag rest = new CompoundTag();
            rest.tags.putAll(custom);
            stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(rest)); // setTag(new CompoundTag()) leaves an empty tag, not none
        }
        WaitingItemData.written(stack);
    }

    // ------------------------------------------------------------------ the number keys

    /** The number keys that are components on 1.21.1 (true also when the stack lacks the value). */
    static boolean isRoutedKey(String key) {
        return DAMAGE.equals(key) || REPAIR_COST.equals(key) || UNBREAKABLE.equals(key) || CUSTOM_MODEL_DATA.equals(key) || MAP.equals(key);
    }

    private boolean routes(String key) {
        return routes(stack, key);
    }

    /** Whether this number key is a component on this stack. */
    static boolean routes(ItemStack stack, String key) {
        if (!isRoutedKey(key)) return false;
        if (MAP.equals(key)) return stack.getItem() instanceof net.minecraft.world.item.MapItem;
        return !DAMAGE.equals(key) || stack.has(DataComponents.MAX_DAMAGE) || LegacyDurability1201.declares(stack.getItem());
    }

    /** Whether a number key says this component of the stack. */
    static boolean says(ItemStack stack, net.minecraft.core.component.DataComponentType<?> type) {
        return type == DataComponents.REPAIR_COST || type == DataComponents.UNBREAKABLE || type == DataComponents.CUSTOM_MODEL_DATA
                || type == DataComponents.DAMAGE && routes(stack, DAMAGE) || type == DataComponents.MAP_ID && routes(stack, MAP);
    }

    /** The component's value as the 1.20.1 tag held it; null when 1.20.1 would have had no such key. */
    private Integer read(String key) {
        Integer component = readComponent(key);
        // a number key still sitting in the shared custom data (written before this view existed) reads as itself: a read changes nothing
        if ((component == null || (DAMAGE.equals(key) && component == 0)) && super.get(key) instanceof NumericTag n) return n.getAsInt();
        return component;
    }

    private Integer readComponent(String key) {
        switch (key) {
            case DAMAGE -> {
                return stack.getOrDefault(DataComponents.DAMAGE, 0);
            }
            case REPAIR_COST -> {
                int cost = stack.getOrDefault(DataComponents.REPAIR_COST, 0);
                return cost > 0 ? cost : null;
            }
            case UNBREAKABLE -> {
                return stack.has(DataComponents.UNBREAKABLE) ? 1 : null;
            }
            case MAP -> {
                net.minecraft.world.level.saveddata.maps.MapId id = stack.get(DataComponents.MAP_ID);
                return id == null ? null : id.id();
            }
            default -> {
                CustomModelData cmd = stack.get(DataComponents.CUSTOM_MODEL_DATA);
                return cmd == null ? null : cmd.value();
            }
        }
    }

    /** Sets the component directly (never through {@code setDamageValue}: mods hook it and write back through this tag). */
    private void write(String key, int value) {
        super.remove(key);
        switch (key) {
            case DAMAGE -> stack.set(DataComponents.DAMAGE, Math.max(0, value));
            case REPAIR_COST -> {
                ItemTagKeys.set(stack, DataComponents.REPAIR_COST, value > 0 ? value : null);
            }
            case UNBREAKABLE -> {
                if (value != 0) {
                    boolean hidden = tags.get("HideFlags") instanceof NumericTag n && (n.getAsInt() & LegacyTooltipPart.UNBREAKABLE.getMask()) != 0;
                    if (!stack.has(DataComponents.UNBREAKABLE)) stack.set(DataComponents.UNBREAKABLE, new Unbreakable(!hidden));
                } else stack.remove(DataComponents.UNBREAKABLE);
            }
            case MAP -> stack.set(DataComponents.MAP_ID, new net.minecraft.world.level.saveddata.maps.MapId(value));
            default -> stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(value));
        }
    }

    private void clear(String key) {
        super.remove(key);
        switch (key) {
            case DAMAGE -> stack.set(DataComponents.DAMAGE, 0);
            case REPAIR_COST -> ItemTagKeys.set(stack, DataComponents.REPAIR_COST, null);
            case UNBREAKABLE -> stack.remove(DataComponents.UNBREAKABLE);
            case MAP -> stack.remove(DataComponents.MAP_ID);
            default -> stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        }
    }

    /** Moves number keys that sit in the shared map (written before, or merged in) to their components. */
    void absorb() {
        for (String key : ROUTED) {
            if (routes(key) && super.get(key) instanceof NumericTag n) write(key, n.getAsInt());
        }
    }

    /** The number keys of a stack into a plain tag; {@code Damage} only when there is some. */
    static void addNumbers(ItemStack stack, CompoundTag out) {
        LiveItemTag view = new LiveItemTag(stack, new CompoundTag());
        for (String key : ROUTED) {
            Integer value = view.routes(key) ? view.readComponent(key) : null;
            if (value != null && (value != 0 || !DAMAGE.equals(key))) out.put(key, tagOf(key, value));
        }
    }

    private static Tag tagOf(String key, int value) {
        return UNBREAKABLE.equals(key) ? ByteTag.valueOf(value != 0) : IntTag.valueOf(value);
    }

    // ------------------------------------------------------------------ writes

    @Override
    public Tag put(String key, Tag value) {
        ItemTagKeys.Key component = bridged(key);
        if (component != null) {
            Tag old = shown(component);
            if (old != null && old == value) {
                seen.get(key).flush(); // the tag it handed out, put back
                return old;
            }
            Tag own = isView(value) ? value.copy() : value;
            Tag before = old == null ? null : old.copy();
            writeKey(component, own);
            show(component, own, false);
            return before;
        }
        if (routes(key) && value instanceof NumericTag n) {
            Integer old = read(key);
            write(key, n.getAsInt());
            return old == null ? null : tagOf(key, old);
        }
        Tag old = super.put(key, value);
        settle();
        return old;
    }

    @Override
    public void putByte(String key, byte value) {
        if (routes(key)) write(key, value);
        else if (bridged(key) != null) put(key, net.minecraft.nbt.ByteTag.valueOf(value));
        else {
            super.putByte(key, value);
            settle();
        }
    }

    @Override
    public void putShort(String key, short value) {
        if (routes(key)) write(key, value);
        else if (bridged(key) != null) put(key, net.minecraft.nbt.ShortTag.valueOf(value));
        else {
            super.putShort(key, value);
            settle();
        }
    }

    @Override
    public void putInt(String key, int value) {
        if (routes(key)) write(key, value);
        else if (bridged(key) != null) put(key, net.minecraft.nbt.IntTag.valueOf(value));
        else {
            super.putInt(key, value);
            settle();
        }
    }

    @Override
    public void putLong(String key, long value) {
        if (routes(key)) write(key, (int) value);
        else if (bridged(key) != null) put(key, net.minecraft.nbt.LongTag.valueOf(value));
        else {
            super.putLong(key, value);
            settle();
        }
    }

    @Override
    public void putFloat(String key, float value) {
        if (routes(key)) write(key, (int) value);
        else if (bridged(key) != null) put(key, net.minecraft.nbt.FloatTag.valueOf(value));
        else {
            super.putFloat(key, value);
            settle();
        }
    }

    @Override
    public void putDouble(String key, double value) {
        if (routes(key)) write(key, (int) value);
        else if (bridged(key) != null) put(key, net.minecraft.nbt.DoubleTag.valueOf(value));
        else {
            super.putDouble(key, value);
            settle();
        }
    }

    @Override
    public void putBoolean(String key, boolean value) {
        if (routes(key)) write(key, value ? 1 : 0);
        else if (bridged(key) != null) put(key, net.minecraft.nbt.ByteTag.valueOf(value));
        else {
            super.putBoolean(key, value);
            settle();
        }
    }

    @Override
    public void remove(String key) {
        ItemTagKeys.Key component = bridged(key);
        if (component != null) {
            writeKey(component, null);
            Shown before = seen == null ? null : seen.remove(key);
            if (before != null) before.detached = true;
        } else if (routes(key)) clear(key);
        else super.remove(key);
    }

    @Override
    public CompoundTag merge(CompoundTag other) {
        super.merge(other); // through getCompound and put of this class
        absorb();
        settle();
        return this;
    }

    @Override
    public void putString(String key, String value) {
        if (bridged(key) != null) {
            put(key, net.minecraft.nbt.StringTag.valueOf(value));
            return;
        }
        super.putString(key, value);
        settle();
    }

    @Override
    public void putUUID(String key, java.util.UUID value) {
        if (bridged(key) != null) {
            put(key, net.minecraft.nbt.NbtUtils.createUUID(value));
            return;
        }
        super.putUUID(key, value);
        settle();
    }

    @Override
    public void putIntArray(String key, int[] value) {
        if (bridged(key) != null) {
            put(key, new net.minecraft.nbt.IntArrayTag(value));
            return;
        }
        super.putIntArray(key, value);
        settle();
    }

    @Override
    public void putIntArray(String key, java.util.List<Integer> value) {
        if (bridged(key) != null) {
            put(key, new net.minecraft.nbt.IntArrayTag(value));
            return;
        }
        super.putIntArray(key, value);
        settle();
    }

    @Override
    public void putByteArray(String key, byte[] value) {
        if (bridged(key) != null) {
            put(key, new net.minecraft.nbt.ByteArrayTag(value));
            return;
        }
        super.putByteArray(key, value);
        settle();
    }

    @Override
    public void putByteArray(String key, java.util.List<Byte> value) {
        if (bridged(key) != null) {
            put(key, new net.minecraft.nbt.ByteArrayTag(value));
            return;
        }
        super.putByteArray(key, value);
        settle();
    }

    @Override
    public void putLongArray(String key, long[] value) {
        if (bridged(key) != null) {
            put(key, new net.minecraft.nbt.LongArrayTag(value));
            return;
        }
        super.putLongArray(key, value);
        settle();
    }

    @Override
    public void putLongArray(String key, java.util.List<Long> value) {
        if (bridged(key) != null) {
            put(key, new net.minecraft.nbt.LongArrayTag(value));
            return;
        }
        super.putLongArray(key, value);
        settle();
    }

    /**
     * A plain tag with what this view reads: its own keys, the component keys it shows and the routed numbers ({@code Damage}...). For code that must not
     * see the view's class (a JSON serializer picks its adapter by the exact class, and a reflective one would walk into the stack).
     */
    CompoundTag plain() {
        CompoundTag out = new CompoundTag();
        java.util.Set<String> keys = new java.util.LinkedHashSet<>(getAllKeys());
        keys.addAll(java.util.Arrays.asList(ROUTED));
        for (String k : keys) {
            Tag t = get(k);
            if (t != null) out.put(k, t.copy());
        }
        return out;
    }

    // ------------------------------------------------------------------ reads

    @Override
    public Tag get(String key) {
        ItemTagKeys.Key component = bridged(key);
        if (component != null) return shown(component);
        if (!routes(key)) return super.get(key);
        Integer v = read(key);
        return v == null ? null : tagOf(key, v);
    }

    @Override
    public byte getTagType(String key) {
        ItemTagKeys.Key component = bridged(key);
        if (component != null) {
            Tag t = shown(component);
            return t == null ? 0 : t.getId();
        }
        if (!routes(key)) return super.getTagType(key);
        return read(key) == null ? 0 : UNBREAKABLE.equals(key) ? Tag.TAG_BYTE : Tag.TAG_INT;
    }

    @Override
    public boolean contains(String key) {
        ItemTagKeys.Key component = bridged(key);
        if (component != null) return shown(component) != null;
        return routes(key) ? read(key) != null : super.contains(key);
    }

    @Override
    public CompoundTag getCompound(String key) {
        ItemTagKeys.Key component = bridged(key);
        if (component == null) return super.getCompound(key);
        Tag t = shown(component);
        // an absent key gives an empty tag that comes to the stack with its first write
        if (t == null) t = show(component, new CompoundTag(), true).view;
        return t instanceof CompoundTag c ? c : new CompoundTag();
    }

    @Override
    public net.minecraft.nbt.ListTag getList(String key, int type) {
        ItemTagKeys.Key component = bridged(key);
        if (component == null) return super.getList(key, type);
        Tag t = shown(component);
        if (t == null) t = show(component, new net.minecraft.nbt.ListTag(), true).view;
        return ofType(t, type);
    }

    /** As {@code CompoundTag.getList} answers: an empty list for no list, or for one of another element type. */
    private static net.minecraft.nbt.ListTag ofType(Tag t, int type) {
        return t instanceof net.minecraft.nbt.ListTag l && (l.isEmpty() || l.getElementType() == type) ? l : new net.minecraft.nbt.ListTag();
    }

    /** A compound inside a component key's value (or the value itself): the same entries, and every write goes into the component. */
    private static final class Nested extends CompoundTag {
        private final Shown root;
        private final boolean top;

        Nested(Map<String, Tag> entries, Shown root, boolean top) {
            super(entries);
            this.root = root;
            this.top = top;
        }

        private void before() {
            if (top) root.refresh();
        }

        void sync(CompoundTag fresh) {
            if (fresh == null) {
                tags.clear();
                return;
            }
            merge(tags, fresh.tags);
        }

        /** In place: a nested tag a mod holds takes over the new content. */
        private static void merge(Map<String, Tag> into, Map<String, Tag> fresh) {
            into.keySet().retainAll(fresh.keySet());
            for (Map.Entry<String, Tag> e : fresh.entrySet()) {
                Tag held = into.get(e.getKey());
                if (e.getValue().equals(held)) continue;
                if (held instanceof CompoundTag c && e.getValue() instanceof CompoundTag f) merge(c.tags, f.tags);
                else if (held instanceof NestedList l && e.getValue() instanceof net.minecraft.nbt.ListTag f) l.sync(f);
                else into.put(e.getKey(), e.getValue());
            }
        }

        private Tag nested(String k) {
            Tag t = tags.get(k);
            if (t instanceof CompoundTag c) return new Nested(c.tags, root, false);
            return t instanceof net.minecraft.nbt.ListTag l ? list(k, l) : t;
        }

        private net.minecraft.nbt.ListTag list(String k, net.minecraft.nbt.ListTag stored) {
            if (stored instanceof NestedList l && l.root == root) return l;
            NestedList l = new NestedList(stored == null ? new net.minecraft.nbt.ListTag() : stored, root, false, null);
            if (stored == null) l.attach = () -> tags.put(k, l); // an absent list is added on its first change
            else tags.put(k, l);
            return l;
        }

        @Override
        public Tag get(String k) {
            before();
            return nested(k);
        }

        @Override
        public CompoundTag getCompound(String k) {
            return get(k) instanceof CompoundTag c ? c : new CompoundTag();
        }

        @Override
        public net.minecraft.nbt.ListTag getList(String k, int type) {
            Tag t = get(k);
            return t == null ? list(k, null) : ofType(t, type);
        }

        @Override
        public byte getTagType(String k) {
            before();
            return super.getTagType(k);
        }

        @Override
        public boolean contains(String k) {
            before();
            return super.contains(k);
        }

        @Override
        public Set<String> getAllKeys() {
            before();
            return super.getAllKeys();
        }

        @Override
        public int size() {
            before();
            return super.size();
        }

        @Override
        public boolean isEmpty() {
            before();
            return super.isEmpty();
        }

        @Override
        public Tag put(String k, Tag value) {
            before();
            Tag old = super.put(k, value);
            root.flush();
            return old;
        }

        @Override
        public void putByte(String k, byte value) {
            before();
            super.putByte(k, value);
            root.flush();
        }

        @Override
        public void putShort(String k, short value) {
            before();
            super.putShort(k, value);
            root.flush();
        }

        @Override
        public void putInt(String k, int value) {
            before();
            super.putInt(k, value);
            root.flush();
        }

        @Override
        public void putLong(String k, long value) {
            before();
            super.putLong(k, value);
            root.flush();
        }

        @Override
        public void putFloat(String k, float value) {
            before();
            super.putFloat(k, value);
            root.flush();
        }

        @Override
        public void putDouble(String k, double value) {
            before();
            super.putDouble(k, value);
            root.flush();
        }

        @Override
        public void putBoolean(String k, boolean value) {
            before();
            super.putBoolean(k, value);
            root.flush();
        }

        @Override
        public void putString(String k, String value) {
            before();
            super.putString(k, value);
            root.flush();
        }

        @Override
        public void putUUID(String k, java.util.UUID value) {
            before();
            super.putUUID(k, value);
            root.flush();
        }

        @Override
        public void putIntArray(String k, int[] value) {
            before();
            super.putIntArray(k, value);
            root.flush();
        }

        @Override
        public void putIntArray(String k, java.util.List<Integer> value) {
            before();
            super.putIntArray(k, value);
            root.flush();
        }

        @Override
        public void putByteArray(String k, byte[] value) {
            before();
            super.putByteArray(k, value);
            root.flush();
        }

        @Override
        public void putByteArray(String k, java.util.List<Byte> value) {
            before();
            super.putByteArray(k, value);
            root.flush();
        }

        @Override
        public void putLongArray(String k, long[] value) {
            before();
            super.putLongArray(k, value);
            root.flush();
        }

        @Override
        public void putLongArray(String k, java.util.List<Long> value) {
            before();
            super.putLongArray(k, value);
            root.flush();
        }

        @Override
        public void remove(String k) {
            before();
            if (tags.remove(k) != null) root.flush();
        }
    }

    /**
     * A list inside a component key's value (or the value itself): the same entries, and every change goes into the component. Every mutator of
     * {@code ListTag} ends in one of the overridden methods.
     */
    private static final class NestedList extends net.minecraft.nbt.ListTag {
        private final Shown root;
        private final boolean top;
        private Runnable attach;
        private boolean ready;

        NestedList(net.minecraft.nbt.ListTag from, Shown root, boolean top, Runnable attach) {
            this.root = root;
            this.top = top;
            this.attach = attach;
            fill(from);
        }

        private void fill(net.minecraft.nbt.ListTag from) {
            ready = false;
            for (int i = 0; i < from.size(); i++) super.addTag(i, from.get(i));
            ready = true;
        }

        void sync(net.minecraft.nbt.ListTag fresh) {
            if (fresh != null && fresh.equals(this)) return;
            ready = false;
            super.clear();
            if (fresh != null) fill(fresh);
            ready = true;
        }

        private void before() {
            if (top && ready) root.refresh();
        }

        private void changed() {
            if (!ready) return;
            if (attach != null) {
                attach.run();
                attach = null;
            }
            root.flush();
        }

        private Tag nested(Tag t) {
            return t instanceof CompoundTag c && !(t instanceof Nested) ? new Nested(c.tags, root, false) : t;
        }

        @Override
        public Tag get(int index) {
            before();
            return nested(super.get(index));
        }

        @Override
        public CompoundTag getCompound(int index) {
            before();
            return (CompoundTag) nested(super.getCompound(index));
        }

        @Override
        public int size() {
            before();
            return super.size();
        }

        @Override
        public boolean isEmpty() {
            before();
            return super.isEmpty();
        }

        @Override
        public void add(int index, Tag tag) {
            before();
            super.add(index, tag);
            changed();
        }

        @Override
        public Tag set(int index, Tag tag) {
            before();
            Tag old = super.set(index, tag);
            changed();
            return old;
        }

        @Override
        public Tag remove(int index) {
            before();
            Tag old = super.remove(index);
            changed();
            return old;
        }

        @Override
        public boolean addTag(int index, Tag tag) {
            before();
            boolean done = super.addTag(index, tag);
            if (done) changed();
            return done;
        }

        @Override
        public boolean setTag(int index, Tag tag) {
            before();
            boolean done = super.setTag(index, tag);
            if (done) changed();
            return done;
        }

        @Override
        public void clear() {
            before();
            super.clear();
            changed();
        }
    }

    /** The value of a component key that is a number; null for any other key or value. */
    private NumericTag number(String key) {
        ItemTagKeys.Key component = bridged(key);
        return component != null && shown(component) instanceof NumericTag n ? n : null;
    }

    @Override
    public String getString(String key) {
        ItemTagKeys.Key component = bridged(key);
        if (component == null) return super.getString(key);
        return shown(component) instanceof net.minecraft.nbt.StringTag s ? s.getAsString() : "";
    }

    @Override
    public byte getByte(String key) {
        if (routes(key)) return (byte) value(key);
        NumericTag n = number(key);
        return n != null ? n.getAsByte() : bridged(key) != null ? 0 : super.getByte(key);
    }

    @Override
    public short getShort(String key) {
        if (routes(key)) return (short) value(key);
        NumericTag n = number(key);
        return n != null ? n.getAsShort() : bridged(key) != null ? 0 : super.getShort(key);
    }

    @Override
    public int getInt(String key) {
        if (routes(key)) return value(key);
        NumericTag n = number(key);
        return n != null ? n.getAsInt() : bridged(key) != null ? 0 : super.getInt(key);
    }

    @Override
    public long getLong(String key) {
        if (routes(key)) return value(key);
        NumericTag n = number(key);
        return n != null ? n.getAsLong() : bridged(key) != null ? 0 : super.getLong(key);
    }

    @Override
    public float getFloat(String key) {
        if (routes(key)) return value(key);
        NumericTag n = number(key);
        return n != null ? n.getAsFloat() : bridged(key) != null ? 0 : super.getFloat(key);
    }

    @Override
    public double getDouble(String key) {
        if (routes(key)) return value(key);
        NumericTag n = number(key);
        return n != null ? n.getAsDouble() : bridged(key) != null ? 0 : super.getDouble(key);
    }

    @Override
    public boolean getBoolean(String key) {
        return routes(key) ? value(key) != 0 : getByte(key) != 0;
    }

    private int value(String key) {
        Integer v = read(key);
        return v == null ? 0 : v;
    }

    @Override
    public Set<String> getAllKeys() {
        Set<String> keys = null;
        for (ItemTagKeys.Key key : ItemTagKeys.all()) {
            if (tags.containsKey(key.name) || !key.present(stack) || !key.on(stack) || shown(key) == null) continue;
            if (keys == null) keys = new HashSet<>(super.getAllKeys());
            keys.add(key.name);
        }
        for (String key : ROUTED) {
            if (routes(key) && read(key) != null) {
                if (keys == null) keys = new HashSet<>(super.getAllKeys());
                keys.add(key);
            }
        }
        return keys == null ? super.getAllKeys() : keys;
    }

    @Override
    public int size() {
        return getAllKeys().size();
    }

    @Override
    public boolean isEmpty() {
        return tags.isEmpty() && !holdsMore();
    }

    /** True when the 1.20.1 tag held more than the shared map: a shown compound key or a number key that lives in a component. */
    private boolean holdsMore() {
        if (!stack.isComponentsPatchEmpty() || !stack.getPrototype().getOrDefault(DataComponents.ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty())
            for (ItemTagKeys.Key key : ItemTagKeys.all()) {
                if (!key.present(stack) || !key.on(stack)) continue;
                // handed out before, or with a rest in the custom data: as before
                Boolean told = (seen == null || !seen.containsKey(key.name)) && !tags.containsKey(key.name) ? key.bare(stack) : null;
                if (told != null ? told : shown(key) != null) return true;
            }
        for (String key : ROUTED) {
            if (routes(key) && super.get(key) == null && read(key) != null) return true;
        }
        return false;
    }

    /** Written (a packet, a file) and printed ({@code toString} visits) with every key the 1.20.1 tag had, {@code Damage} included. */
    @Override
    public void write(java.io.DataOutput output) throws java.io.IOException {
        if (holdsMore()) copy().write(output);
        else super.write(output);
    }

    @Override
    public void accept(net.minecraft.nbt.TagVisitor visitor) {
        if (holdsMore()) copy().accept(visitor);
        else super.accept(visitor);
    }

    @Override
    public net.minecraft.nbt.StreamTagVisitor.ValueResult accept(net.minecraft.nbt.StreamTagVisitor visitor) {
        return holdsMore() ? copy().accept(visitor) : super.accept(visitor);
    }

    /**
     * Compared as the 1.20.1 tag: with its number keys. Two swords that differ only in damage have different tags, and the tag equals its own copy
     * (mods merge or match stacks by comparing tags).
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof CompoundTag tag)) return false;
        CompoundTag theirs = tag instanceof LiveItemTag live ? live.copy() : tag;
        return copy().equals(theirs);
    }

    @Override
    public int hashCode() {
        return copy().hashCode();
    }

    /** A plain copy with the number keys in it, as a copy of the 1.20.1 tag had them. */
    @Override
    public CompoundTag copy() {
        CompoundTag out = super.copy();
        for (ItemTagKeys.Key key : ItemTagKeys.all()) {
            if (!key.present(stack) || !key.on(stack)) continue;
            Tag t = shown(key);
            if (t != null) out.put(key.name, t.copy());
        }
        for (String key : ROUTED) {
            if (!routes(key)) continue;
            Integer v = read(key);
            if (v != null) out.put(key, tagOf(key, v));
        }
        return out;
    }
}
