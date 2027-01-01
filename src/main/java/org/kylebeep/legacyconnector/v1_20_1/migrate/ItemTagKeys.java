package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.LockCode;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.item.component.MapItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;

/**
 * The keys a 1.14.4 to 1.20.1 stack tag had for data 1.21.1 keeps in components (the plain number keys are {@link LiveItemTag}'s own). Each key reads its
 * value from the components in the old form and writes a changed value back.
 *
 * <p>What a write must not lose: a value the game cannot take (an enchantment or block that no longer exists, a malformed name) is the write's result and stays
 * in the custom data under the same key, where {@link Key#read} finds it again; a part of a component the old form cannot name stays in the component; the
 * parts of a value that did not change are not written at all. Keys with everyday names ({@code pages}, {@code Items}, {@code Effects}...) are vanilla's only
 * on the items vanilla reads them from; on any other item they are the mod's own data.</p>
 */
final class ItemTagKeys {
    private ItemTagKeys() {}

    abstract static class Key {
        final String name;
        /** The components the value comes from. */
        final DataComponentType<?>[] sources;

        Key(String name, DataComponentType<?>... sources) {
            this.name = name;
            this.sources = sources;
        }

        /** Whether the key is vanilla's on this stack. */
        boolean on(ItemStack stack) {
            return true;
        }

        /** Cheap: whether a component of this key differs from the item's default. */
        boolean present(ItemStack stack) {
            if (stack.isComponentsPatchEmpty()) return false;
            for (DataComponentType<?> type : sources) if (own(stack, type) != null) return true;
            return false;
        }

        /** Whether the key's value says this component of the stack whole; what no key says goes under {@link #UNSAID}. */
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            return on(stack) && !earlier();
        }

        /** An earlier name of another key, which is only written: the other key counts when a tag holds both. */
        boolean earlier() {
            return false;
        }

        /** The type the old value has, 0 for any: a value of another type is the mod's own and stays custom data as it is. */
        byte kind() {
            return 0;
        }

        /** What the value is made from, to tell later whether the components changed. */
        Object[] from(ItemStack stack) {
            Object[] out = new Object[sources.length];
            for (int i = 0; i < out.length; i++) out[i] = stack.get(sources[i]);
            return out;
        }

        /** Whether that is still so. */
        boolean from(ItemStack stack, Object[] before) {
            for (int i = 0; i < before.length; i++) if (before[i] != stack.get(sources[i])) return false;
            return true;
        }

        /** The value in the old form, a tag of its own; null when the old tag had no such key. */
        final Tag value(ItemStack stack, Map<String, Tag> custom, HolderLookup.Provider provider) {
            Tag rest = custom.get(name);
            if (rest == null && !present(stack)) return null;
            if (rest != null && kind() != 0 && rest.getId() != kind()) return rest.copy();
            Tag value = read(stack, rest, provider);
            return value == null && emptyCompound(rest) ? rest.copy() : value;
        }

        /**
         * Whether {@link #read} with nothing in the custom data answers a tag, told from the components alone; null when only converting tells.
         * Asked only of a key that is {@link #present} and on the stack.
         */
        Boolean bare(ItemStack stack) {
            return null;
        }

        /** Writes the value ({@code null}: the key was removed) into the components; what they cannot take goes into {@code custom} under the key. */
        void write(ItemStack stack, Map<String, Tag> custom, Tag now, HolderLookup.Provider provider) {
            Tag rest = custom.get(name);
            Tag left;
            if (now != null && kind() != 0 && now.getId() != kind()) {
                convert(stack, rest, null, provider);
                left = now.copy();
            } else {
                left = convert(stack, rest, now, provider);
                // the old tag kept an empty compound a mod put in ({BlockEntityTag:{}}, filled through getTag() afterwards)
                if (left == null && emptyCompound(now)) left = new CompoundTag();
            }
            if (left == null) custom.remove(name);
            else custom.put(name, left);
        }

        private static boolean emptyCompound(Tag tag) {
            return tag instanceof CompoundTag c && c.isEmpty();
        }

        /** The value from the components and {@code rest}, what the custom data holds under the key. */
        abstract Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider);

        /** Writes the value into the components; returns what has to stay in the custom data, or null. */
        abstract Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider);
    }

    /** The keys by name, in the order {@code setTag} writes them. */
    private static volatile Map<String, Key> KEYS = new LinkedHashMap<>();
    private static volatile Key[] ALL;
    static final HideFlagsKey HIDE_FLAGS = new HideFlagsKey();
    /** Everything the stack has that no other key says. */
    static final UnsaidKey UNSAID = new UnsaidKey();

    /** The stack without what {@link #UNSAID} says, for a question about its kind: a copy, or the same stack when there is nothing of the sort. */
    static ItemStack withoutUnsaid(ItemStack stack) {
        if (stack.isEmpty() || !UNSAID.present(stack)) return stack;
        ItemStack out = stack.copy();
        for (var e : UnsaidKey.unsaid(stack).entrySet()) set(out, e.getKey(), null);
        return out;
    }

    /** A tag of a stack without {@link #UNSAID}: the same object when it has none, null when nothing else is in it. */
    static CompoundTag withoutUnsaid(CompoundTag tag) {
        if (tag == null || !tag.contains(UNSAID.name)) return tag;
        CompoundTag out = tag.copy();
        out.remove(UNSAID.name);
        return out.isEmpty() ? null : out;
    }

    static Key key(String name) {
        return KEYS.get(name);
    }

    static Key[] all() {
        return ALL;
    }

    /**
     * A key of a mod whose native build keeps the value in a component of its own ({@link ModTagKeys}). Called while the mods register, before any of them has
     * a stack; {@code old} is null for a key that is only written (an earlier name of another one).
     */
    static synchronized <T> void add(String name, DataComponentType<T> type, java.util.function.UnaryOperator<Tag> now, java.util.function.UnaryOperator<Tag> old) {
        Codec<T> codec = type.codec();
        if (codec == null) return;
        Map<String, Key> keys = new LinkedHashMap<>(KEYS);
        keys.remove(HIDE_FLAGS.name); // stays the last one
        keys.put(name, new OwnKey<T>(name, type, stack -> true) {
            @Override
            boolean present(ItemStack stack) {
                return old != null && super.present(stack);
            }

            @Override
            boolean earlier() {
                return old == null;
            }

            /** What the component could not take (a false flag too) is the value only while there is no component: one set since is the native mod's. */
            @Override
            Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
                Tag component = super.read(stack, null, provider);
                return component != null ? component : rest == null ? null : rest.copy();
            }

            @Override
            Tag from(ItemStack stack, T value, HolderLookup.Provider provider) {
                Tag tag = old == null ? null : codec.encodeStart(ops(provider), value).result().orElse(null);
                return tag == null ? null : old.apply(tag);
            }

            @Override
            T to(ItemStack stack, T before, Tag tag, HolderLookup.Provider provider) {
                Tag converted = now.apply(tag);
                return converted == null ? null : codec.parse(ops(provider), converted).result().orElse(null);
            }
        });
        keys.put(HIDE_FLAGS.name, HIDE_FLAGS);
        KEYS = keys;
        ALL = keys.values().toArray(new Key[0]);
    }

    /** A key like that whose component holds a part of the value only: {@code form} splits it, and what it leaves stays in the custom data under the key. */
    static synchronized <T> void addSplit(String name, DataComponentType<T> type, Predicate<ItemStack> on, ModTagKeys.Split<T> form) {
        Map<String, Key> keys = new LinkedHashMap<>(KEYS);
        keys.remove(HIDE_FLAGS.name); // stays the last one
        keys.put(name, new Key(name, type) {
            @Override
            boolean on(ItemStack stack) {
                return on.test(stack);
            }

            @Override
            Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
                return form.old(own(stack, type), rest);
            }

            @Override
            Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
                T value = now == null ? null : form.component(now);
                set(stack, type, value);
                return now == null ? null : value == null ? now.copy() : form.rest(now);
            }
        });
        keys.put(HIDE_FLAGS.name, HIDE_FLAGS);
        KEYS = keys;
        ALL = keys.values().toArray(new Key[0]);
    }

    // ------------------------------------------------------------------ helpers

    static DynamicOps<Tag> ops(HolderLookup.Provider provider) {
        return (provider == null ? RegistryAccess.EMPTY : provider).createSerializationContext(NbtOps.INSTANCE);
    }

    /** The stack's component when it is the stack's own (not the item's default). */
    static <T> T own(ItemStack stack, DataComponentType<T> type) {
        T value = stack.get(type);
        return value == null || value == stack.getPrototype().get(type) ? null : value;
    }

    /** Sets a component; null gives the stack the item's default again, leaving nothing in its patch, so it stacks with a fresh one. */
    static <T> void set(ItemStack stack, DataComponentType<T> type, T value) {
        T target = value != null ? value : stack.getPrototype().get(type);
        if (Objects.equals(target, stack.get(type))) return;
        if (target == null) stack.remove(type);
        else stack.set(type, target);
    }

    private static CompoundTag compound(Tag tag) {
        return tag instanceof CompoundTag c ? c : null;
    }

    private static CompoundTag copyOf(Tag tag) {
        return tag instanceof CompoundTag c ? c.copy() : new CompoundTag();
    }

    private static Tag nullIfEmpty(CompoundTag tag) {
        return tag.isEmpty() ? null : tag;
    }

    private static Tag nullIfEmpty(ListTag tag) {
        return tag.isEmpty() ? null : tag;
    }

    private static void addAll(ListTag to, Tag rest) {
        if (!(rest instanceof ListTag list)) return;
        for (int i = 0; i < list.size(); i++) if (to.isEmpty() || to.getElementType() == list.getElementType()) to.add(list.get(i).copy());
    }

    private static boolean flag(CompoundTag tag, String key) {
        return tag.get(key) instanceof NumericTag n && n.getAsByte() != 0;
    }

    private static boolean differs(CompoundTag was, CompoundTag now, String key) {
        return !Objects.equals(was.get(key), now.get(key));
    }

    static ResourceLocation blockEntityId(net.minecraft.world.level.block.Block block) {
        return BlockEntityKey.blockEntityId(block);
    }

    static boolean isBanner(ItemStack stack) {
        return BlockEntityKey.isBanner(stack);
    }

    // ------------------------------------------------------------------ enchantments

    private static final class EnchantmentsKey extends Key {
        private final DataComponentType<ItemEnchantments> type;

        EnchantmentsKey(String name, DataComponentType<ItemEnchantments> type) {
            super(name, type);
            this.type = type;
        }

        @Override
        Boolean bare(ItemStack stack) {
            ItemEnchantments e = stack.get(type);
            if (e != null) for (var entry : e.entrySet()) if (entry.getKey().unwrapKey().isPresent()) return true;
            return false;
        }

        @Override
        byte kind() {
            return Tag.TAG_LIST;
        }

        @Override
        boolean present(ItemStack stack) {
            ItemEnchantments e = stack.get(type);
            return e != null && !e.isEmpty();
        }

        @Override
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            return !((ItemEnchantments) value).isEmpty() || stack.getPrototype().getOrDefault(this.type, ItemEnchantments.EMPTY).isEmpty();
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            ItemEnchantments e = stack.get(type);
            if (e != null) {
                for (var entry : e.entrySet()) {
                    ResourceKey<Enchantment> key = entry.getKey().unwrapKey().orElse(null);
                    if (key == null) continue;
                    CompoundTag c = new CompoundTag();
                    c.putString("id", key.location().toString());
                    c.putShort("lvl", (short) entry.getIntValue());
                    list.add(c);
                }
            }
            if (e == null || e.isEmpty()) addAll(list, rest);
            else if (rest instanceof ListTag left) {
                // an entry that waited for a world while the game gave the stack the same enchantment: the game's level counts
                for (Tag t : left) {
                    ResourceLocation id = t instanceof CompoundTag c ? ResourceLocation.tryParse(c.getString("id")) : null;
                    Object now = id == null ? null : HolderCompat.renamedEnchantmentId(id);
                    if (e.keySet().stream().noneMatch(h -> h.unwrapKey().map(k -> k.location().equals(now)).orElse(false))
                            && (list.isEmpty() || list.getElementType() == t.getId())) list.add(t.copy());
                }
            }
            return nullIfEmpty(list);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            ItemEnchantments old = stack.getOrDefault(type, ItemEnchantments.EMPTY);
            ItemEnchantments.Mutable m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            for (var entry : old.entrySet()) if (entry.getKey().unwrapKey().isEmpty()) m.set(entry.getKey(), entry.getIntValue());
            ListTag left = new ListTag();
            if (now instanceof ListTag list) {
                var lookup = list.isEmpty() ? null : MigrateContext.registries().lookup(Registries.ENCHANTMENT).orElse(null);
                for (Tag t : list) {
                    CompoundTag c = compound(t);
                    ResourceLocation id = c == null || !c.contains("id", Tag.TAG_STRING) ? null : ResourceLocation.tryParse(c.getString("id"));
                    Holder<Enchantment> holder = id == null || lookup == null ? null : lookup.get(ResourceKey.create(Registries.ENCHANTMENT,
                            (ResourceLocation) HolderCompat.renamedEnchantmentId(id))).orElse(null);
                    int level = c == null ? 0 : c.getInt("lvl");
                    if (holder != null && level > 0) m.set(holder, level);
                    else left.add(t.copy());
                }
            }
            ItemEnchantments value = m.toImmutable();
            boolean glinted = type == DataComponents.ENCHANTMENTS && rest instanceof ListTag l && !l.isEmpty() && old.isEmpty();
            ItemEnchantments fallback = stack.getPrototype().get(type);
            if (value.isEmpty() && (fallback == null || fallback.isEmpty()) && old.equals(old.withTooltip(true))) set(stack, type, null);
            else set(stack, type, old.equals(old.withTooltip(true)) ? value : value.withTooltip(false));
            if (type == DataComponents.ENCHANTMENTS) {
                // an entry that names no enchantment made the item glint (Enchantments:[{}])
                boolean glints = !left.isEmpty() && value.isEmpty();
                if (glints && !stack.has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                else if (glinted && !glints && Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))) set(stack, DataComponents.ENCHANTMENT_GLINT_OVERRIDE, null);
            }
            return nullIfEmpty(left);
        }
    }

    // ------------------------------------------------------------------ display

    private static final class DisplayKey extends Key {
        DisplayKey() {
            super("display", DataComponents.CUSTOM_NAME, DataComponents.LORE, DataComponents.DYED_COLOR, DataComponents.ITEM_NAME, DataComponents.MAP_COLOR);
        }

        @Override
        Boolean bare(ItemStack stack) {
            ItemLore lore = own(stack, DataComponents.LORE);
            Component itemName = own(stack, DataComponents.ITEM_NAME);
            return own(stack, DataComponents.CUSTOM_NAME) != null || lore != null && !lore.lines().isEmpty() || own(stack, DataComponents.DYED_COLOR) != null
                    || itemName != null && itemName.getContents() instanceof TranslatableContents || isMap(stack) && own(stack, DataComponents.MAP_COLOR) != null;
        }

        @Override
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            if (type == DataComponents.MAP_COLOR) return isMap(stack);
            return type != DataComponents.ITEM_NAME || ((Component) value).getContents() instanceof TranslatableContents t && value.equals(Component.translatable(t.getKey()));
        }

        @Override
        byte kind() {
            return Tag.TAG_COMPOUND;
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            CompoundTag out = copyOf(rest);
            Component name = own(stack, DataComponents.CUSTOM_NAME);
            if (name != null) out.putString("Name", TextJson1201.toJson(name, provider));
            ItemLore lore = own(stack, DataComponents.LORE);
            if (lore != null && !lore.lines().isEmpty()) {
                ListTag lines = new ListTag();
                for (Component line : lore.lines()) lines.add(StringTag.valueOf(TextJson1201.toJson(line, provider)));
                out.put("Lore", lines);
            }
            DyedItemColor dyed = own(stack, DataComponents.DYED_COLOR);
            if (dyed != null) out.putInt("color", dyed.rgb());
            // only a translation key could be named; any other item name stays in its component
            Component itemName = own(stack, DataComponents.ITEM_NAME);
            if (itemName != null && itemName.getContents() instanceof TranslatableContents t) out.putString("LocName", t.getKey());
            if (isMap(stack)) {
                MapItemColor color = own(stack, DataComponents.MAP_COLOR);
                if (color != null) out.putInt("MapColor", color.rgb());
            }
            return nullIfEmpty(out);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag value, HolderLookup.Provider provider) {
            CompoundTag was = copyOf(read(stack, rest, provider));
            CompoundTag now = value == null ? new CompoundTag() : (CompoundTag) value;
            CompoundTag left = now.copy();
            CompoundTag old = copyOf(rest);
            for (String part : List.of("Name", "Lore", "color", "LocName", "MapColor")) {
                if (part.equals("MapColor") && !isMap(stack)) continue;
                left.remove(part);
                if (!differs(was, now, part)) {
                    if (old.contains(part) && !shown(stack, part)) left.put(part, old.get(part));
                    continue;
                }
                Tag t = now.get(part);
                if (!put(stack, part, t, provider) && t != null) left.put(part, t.copy());
            }
            return nullIfEmpty(left);
        }

        private static boolean shown(ItemStack stack, String part) {
            return switch (part) {
                case "Name" -> own(stack, DataComponents.CUSTOM_NAME) != null;
                case "Lore" -> own(stack, DataComponents.LORE) != null;
                case "color" -> own(stack, DataComponents.DYED_COLOR) != null;
                case "LocName" -> own(stack, DataComponents.ITEM_NAME) != null;
                default -> own(stack, DataComponents.MAP_COLOR) != null;
            };
        }

        /** One part into its component (null or a value it cannot take: the component goes); false when the value has to stay in the custom data. */
        private static boolean put(ItemStack stack, String part, Tag t, HolderLookup.Provider provider) {
            switch (part) {
                case "Name" -> {
                    Component name = t instanceof StringTag s ? component(s.getAsString(), provider) : null;
                    set(stack, DataComponents.CUSTOM_NAME, name);
                    return name != null;
                }
                case "Lore" -> {
                    List<Component> lines = new ArrayList<>();
                    if (t instanceof ListTag list) {
                        for (int i = 0; i < list.size() && i < ItemLore.MAX_LINES; i++) {
                            // a line that is no JSON shows as the text it is
                            Component line = component(list.getString(i), provider);
                            lines.add(line != null ? line : Component.literal(list.getString(i)));
                        }
                    }
                    set(stack, DataComponents.LORE, lines.isEmpty() ? null : new ItemLore(lines));
                    return t instanceof ListTag;
                }
                case "color" -> {
                    DyedItemColor old = stack.get(DataComponents.DYED_COLOR);
                    set(stack, DataComponents.DYED_COLOR, t instanceof NumericTag n ? new DyedItemColor(n.getAsInt(), old == null || old.showInTooltip()) : null);
                    return t instanceof NumericTag;
                }
                case "LocName" -> {
                    boolean named = t instanceof StringTag s && !s.getAsString().isEmpty();
                    set(stack, DataComponents.ITEM_NAME, named ? Component.translatable(t.getAsString()) : null);
                    return named;
                }
                default -> {
                    set(stack, DataComponents.MAP_COLOR, t instanceof NumericTag n ? new MapItemColor(n.getAsInt()) : null);
                    return t instanceof NumericTag;
                }
            }
        }
    }

    private static Component component(String json, HolderLookup.Provider provider) {
        try {
            return Component.Serializer.fromJson(MiscCompat.legacyText(com.google.gson.JsonParser.parseString(json)), provider);
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static boolean isMap(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.MapItem;
    }

    // ------------------------------------------------------------------ attribute modifiers

    /** The attribute names of 1.15.2 and older that are more than the snake case spelling of 1.16. */
    static String attributeName(String old) {
        StringBuilder out = new StringBuilder();
        for (char c : old.toCharArray()) {
            if (c >= 'A' && c <= 'Z') out.append('_').append((char) (c + 32));
            else out.append(c);
        }
        String name = out.toString();
        return switch (name) {
            case "horse.jump_strength", "minecraft:horse.jump_strength" -> "minecraft:generic.jump_strength";
            case "forge.swim_speed" -> "forge:swim_speed";
            default -> name;
        };
    }

    private static final class ModifiersKey extends Key {
        ModifiersKey() {
            super("AttributeModifiers", DataComponents.ATTRIBUTE_MODIFIERS);
        }

        /** The stack's own modifiers: a component that only hides the item's default ones ({@code HideFlags}) has none. */
        private static ItemAttributeModifiers modifiers(ItemStack stack) {
            return ownModifiers(stack) ? stack.get(DataComponents.ATTRIBUTE_MODIFIERS) : null;
        }

        @Override
        Boolean bare(ItemStack stack) {
            return modifiers(stack) != null;
        }

        /** The old form knows a modifier by its UUID: an id of today that is not made from one would come back as another. */
        @Override
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            if (modifiers(stack) == null) return true; // the item's own, hidden: HideFlags says it
            for (ItemAttributeModifiers.Entry e : ((ItemAttributeModifiers) value).modifiers()) {
                if (e.attribute().unwrapKey().isEmpty() || !HolderCompat.modifierId(MiddleCompat.modifierUuid(e.modifier())).equals(e.modifier().id())) return false;
            }
            return true;
        }

        @Override
        byte kind() {
            return Tag.TAG_LIST;
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            ItemAttributeModifiers own = modifiers(stack);
            ListTag list = new ListTag();
            if (own != null) {
                for (ItemAttributeModifiers.Entry e : own.modifiers()) {
                    CompoundTag c = new CompoundTag();
                    c.putString("AttributeName", e.attribute().unwrapKey().map(k -> k.location().toString()).orElse(""));
                    c.putString("Name", e.modifier().id().toString());
                    c.putDouble("Amount", e.modifier().amount());
                    c.putInt("Operation", e.modifier().operation().id());
                    c.putUUID("UUID", MiddleCompat.modifierUuid(e.modifier()));
                    if (e.slot() != EquipmentSlotGroup.ANY) c.putString("Slot", e.slot().getSerializedName());
                    list.add(c);
                }
            }
            addAll(list, rest);
            return own != null || rest instanceof ListTag ? list : null;
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            ItemAttributeModifiers own = modifiers(stack);
            ItemAttributeModifiers old = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            if (!(now instanceof ListTag list)) {
                ItemAttributeModifiers fallback = stack.getPrototype().get(DataComponents.ATTRIBUTE_MODIFIERS);
                set(stack, DataComponents.ATTRIBUTE_MODIFIERS, fallback == null || old.showInTooltip() ? null : fallback.withTooltip(false));
                return now == null ? null : now.copy();
            }
            List<ItemAttributeModifiers.Entry> entries = new ArrayList<>();
            ListTag left = new ListTag();
            for (Tag t : list) {
                ItemAttributeModifiers.Entry e = entry(compound(t), own == null ? List.of() : own.modifiers());
                if (e != null) entries.add(e);
                else left.add(t.copy());
            }
            set(stack, DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(entries, old.showInTooltip()));
            // an empty list took the item's default modifiers away; where the item has none the component says nothing, so the list itself stays
            return !left.isEmpty() || (list.isEmpty() && modifiers(stack) == null) ? left : null;
        }

        private static ItemAttributeModifiers.Entry entry(CompoundTag c, List<ItemAttributeModifiers.Entry> known) {
            if (c == null) return null;
            ResourceLocation id = ResourceLocation.tryParse(attributeName(c.getString("AttributeName")));
            var attribute = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
            java.util.UUID uuid = uuid(c, "UUID");
            int operation = c.getInt("Operation");
            if (attribute == null || uuid == null || operation < 0 || operation > 2) return null;
            if (uuid.getMostSignificantBits() == 0 && uuid.getLeastSignificantBits() == 0) return null; // 1.20.1 skipped it too
            EquipmentSlotGroup slot = EquipmentSlotGroup.ANY;
            if (c.contains("Slot", Tag.TAG_STRING)) {
                slot = null;
                for (EquipmentSlotGroup g : EquipmentSlotGroup.values()) if (g.getSerializedName().equals(c.getString("Slot"))) slot = g;
                if (slot == null) return null;
            }
            ResourceLocation name = HolderCompat.modifierId(uuid);
            // a modifier the stack had keeps its id (a native one is only known by the UUID made from it)
            for (ItemAttributeModifiers.Entry e : known) if (MiddleCompat.modifierUuid(e.modifier()).equals(uuid)) name = e.modifier().id();
            return new ItemAttributeModifiers.Entry(attribute, new AttributeModifier(name, c.getDouble("Amount"),
                    AttributeModifier.Operation.BY_ID.apply(operation)), slot);
        }
    }

    /** Whether the stack's modifiers are its own, not the item's default ones (which a {@code HideFlags} write copies to hide them). */
    static boolean ownModifiers(ItemStack stack) {
        ItemAttributeModifiers own = own(stack, DataComponents.ATTRIBUTE_MODIFIERS);
        if (own == null) return false;
        ItemAttributeModifiers fallback = stack.getPrototype().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return !own.modifiers().equals(fallback.modifiers());
    }

    /** A UUID as an int array (1.16 on), as a string, or as the {@code Most}/{@code Least} pair of 1.15.2 and older. */
    static java.util.UUID uuid(CompoundTag c, String key) {
        if (c.hasUUID(key)) return c.getUUID(key);
        if (c.contains(key + "Most", Tag.TAG_ANY_NUMERIC) && c.contains(key + "Least", Tag.TAG_ANY_NUMERIC))
            return new java.util.UUID(c.getLong(key + "Most"), c.getLong(key + "Least"));
        if (c.contains(key, Tag.TAG_STRING)) {
            try {
                return java.util.UUID.fromString(c.getString(key));
            } catch (IllegalArgumentException malformed) {
                return null;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ adventure mode lists

    private static final class BlocksKey extends Key {
        private final DataComponentType<net.minecraft.world.item.AdventureModePredicate> type;

        BlocksKey(String name, DataComponentType<net.minecraft.world.item.AdventureModePredicate> type) {
            super(name, type);
            this.type = type;
        }

        private static List<Tag> predicates(net.minecraft.world.item.AdventureModePredicate p, DynamicOps<Tag> ops) {
            Tag encoded = net.minecraft.world.item.AdventureModePredicate.CODEC.encodeStart(ops, p).result().orElse(null);
            return encoded instanceof CompoundTag c && c.get("predicates") instanceof ListTag list ? list : List.of();
        }

        /** The old spellings of one predicate ({@code id}, {@code #tag}, with {@code [state]} and {@code {nbt}}); empty when they cannot say it. */
        private static List<String> spell(Tag predicate) {
            if (!(predicate instanceof CompoundTag c) || !c.contains("blocks")) return List.of();
            StringBuilder tail = new StringBuilder();
            if (c.get("state") instanceof CompoundTag state) {
                List<String> parts = new ArrayList<>();
                for (String k : new java.util.TreeSet<>(state.getAllKeys())) {
                    if (!(state.get(k) instanceof StringTag v)) return List.of(); // a range of values
                    parts.add(k + "=" + v.getAsString());
                }
                if (!parts.isEmpty()) tail.append('[').append(String.join(",", parts)).append(']');
            }
            if (c.get("nbt") instanceof StringTag nbt) tail.append(nbt.getAsString());
            else if (c.get("nbt") instanceof CompoundTag nbt) tail.append(nbt);
            List<String> out = new ArrayList<>();
            if (c.get("blocks") instanceof ListTag list) for (int i = 0; i < list.size(); i++) out.add(list.getString(i) + tail);
            else out.add(c.getString("blocks") + tail);
            return out;
        }

        /** A list of blocks is written one by one, which is another predicate; what has no words is not written at all. */
        @Override
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            for (Tag p : predicates((net.minecraft.world.item.AdventureModePredicate) value, ops(MigrateContext.provider()))) {
                if (spell(p).size() != 1 || ((CompoundTag) p).get("blocks") instanceof ListTag) return false;
            }
            return true;
        }

        private static Tag parse(String text) {
            int state = text.indexOf('['), nbt = text.indexOf('{');
            if (state >= 0 && nbt >= 0 && nbt < state) state = -1; // a bracket inside the nbt
            int end = state >= 0 ? state : nbt >= 0 ? nbt : text.length();
            CompoundTag out = new CompoundTag();
            out.putString("blocks", text.substring(0, end).trim());
            if (state >= 0) {
                int close = text.indexOf(']', state);
                if (close < 0) return null;
                CompoundTag states = new CompoundTag();
                for (String part : text.substring(state + 1, close).split(",")) {
                    int eq = part.indexOf('=');
                    if (eq > 0) states.putString(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
                }
                out.put("state", states);
            }
            if (nbt >= 0) out.putString("nbt", text.substring(nbt).trim());
            return out;
        }

        @Override
        byte kind() {
            return Tag.TAG_LIST;
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            var own = own(stack, type);
            if (own != null) for (Tag p : predicates(own, ops(provider))) for (String s : spell(p)) list.add(StringTag.valueOf(s));
            addAll(list, rest);
            return nullIfEmpty(list);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            DynamicOps<Tag> ops = ops(provider);
            var old = own(stack, type);
            List<net.minecraft.advancements.critereon.BlockPredicate> out = new ArrayList<>();
            ListTag left = new ListTag();
            if (now instanceof ListTag list) {
                for (int i = 0; i < list.size(); i++) {
                    Tag form = list.get(i) instanceof StringTag s ? parse(s.getAsString()) : null;
                    var p = form == null ? null : net.minecraft.advancements.critereon.BlockPredicate.CODEC.parse(ops, form).result().orElse(null);
                    if (p != null) out.add(p);
                    else left.add(list.get(i).copy());
                }
            }
            if (old != null) for (Tag p : predicates(old, ops)) // one the old form has no words for stays
                if (spell(p).isEmpty()) net.minecraft.advancements.critereon.BlockPredicate.CODEC.parse(ops, p).result().ifPresent(out::add);
            set(stack, type, out.isEmpty() ? null : new net.minecraft.world.item.AdventureModePredicate(out, old == null || old.showInTooltip()));
            return nullIfEmpty(left);
        }
    }

    // ------------------------------------------------------------------ block entity and entity data

    private static final class BlockEntityKey extends Key {
        BlockEntityKey() {
            super("BlockEntityTag", DataComponents.BLOCK_ENTITY_DATA, DataComponents.CONTAINER, DataComponents.BANNER_PATTERNS, DataComponents.BASE_COLOR,
                    DataComponents.LOCK, DataComponents.POT_DECORATIONS, DataComponents.BEES);
        }

        private static boolean isShield(ItemStack stack) {
            return stack.getItem() instanceof net.minecraft.world.item.ShieldItem || stack.has(DataComponents.BASE_COLOR);
        }

        private static boolean isBanner(ItemStack stack) {
            return isShield(stack) || stack.getItem() instanceof net.minecraft.world.item.BannerItem || stack.has(DataComponents.BANNER_PATTERNS);
        }

        /** Whether the item keeps its contents in the container component (shulker boxes, chests, barrels... and any item a mod gave one). */
        private static boolean holdsContainer(ItemStack stack) {
            return stack.has(DataComponents.CONTAINER) || stack.getPrototype().has(DataComponents.CONTAINER);
        }

        /** Whether 1.21.1 keeps this part of the block entity's data in a component of its own on this stack (and loads the placed block from there). */
        private static boolean isPart(ItemStack stack, String part) {
            return switch (part) {
                case "Items", "Lock" -> holdsContainer(stack);
                case "Patterns" -> isBanner(stack);
                case "Base" -> isShield(stack);
                case "sherds" -> stack.has(DataComponents.POT_DECORATIONS) || stack.getPrototype().has(DataComponents.POT_DECORATIONS);
                case "Bees" -> stack.has(DataComponents.BEES) || stack.getPrototype().has(DataComponents.BEES);
                default -> false;
            };
        }

        private static final Map<net.minecraft.world.level.block.Block, ResourceLocation> IDS = new java.util.concurrent.ConcurrentHashMap<>();

        /**
         * The block entity type to name in the component. 1.21.1 only demands that there is one: placing merges the data into whatever block entity the block
         * made ({@code CustomData.loadInto}). A block whose states have different block entities, or none in its default state, therefore gets the one
         * of its default state, else the first type that takes any of its states; the same one every time, so equal stacks stay equal.
         */
        private static ResourceLocation blockEntityId(net.minecraft.world.level.block.Block block) {
            ResourceLocation known = IDS.get(block);
            if (known != null) return known;
            ResourceLocation id = null;
            if (block instanceof net.minecraft.world.level.block.EntityBlock maker) {
                try {
                    var entity = maker.newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
                    if (entity != null) id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType());
                } catch (RuntimeException e) {
                    // a block entity that cannot be made without its world: the types tell
                }
            }
            if (id == null) {
                for (var type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
                    if (block.getStateDefinition().getPossibleStates().stream().noneMatch(type::isValid)) continue;
                    id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
                    break;
                }
            }
            if (id != null) IDS.put(block, id);
            return id;
        }

        private static final List<String> PARTS = List.of("Items", "Lock", "Patterns", "Base", "sherds", "Bees");

        private static Tag readPart(ItemStack stack, String part) {
            switch (part) {
                case "Items" -> {
                    return ItemStackNbt.containerItems(own(stack, DataComponents.CONTAINER));
                }
                case "Lock" -> {
                    LockCode lock = own(stack, DataComponents.LOCK);
                    return lock == null || lock.key().isEmpty() ? null : StringTag.valueOf(lock.key());
                }
                case "Patterns" -> {
                    return Round9Compat.layersTag(own(stack, DataComponents.BANNER_PATTERNS));
                }
                case "Base" -> {
                    DyeColor base = own(stack, DataComponents.BASE_COLOR);
                    return base == null ? null : IntTag.valueOf(base.getId());
                }
                case "sherds" -> {
                    var pot = own(stack, DataComponents.POT_DECORATIONS);
                    return pot == null ? null : net.minecraft.world.level.block.entity.PotDecorations.CODEC.encodeStart(NbtOps.INSTANCE, pot).result().orElse(null);
                }
                default -> {
                    List<BeehiveBlockEntity.Occupant> bees = own(stack, DataComponents.BEES);
                    if (bees == null || bees.isEmpty()) return null;
                    ListTag list = new ListTag();
                    for (BeehiveBlockEntity.Occupant bee : bees) {
                        CompoundTag c = new CompoundTag();
                        c.put("EntityData", bee.entityData().copyTag());
                        c.putInt("TicksInHive", bee.ticksInHive());
                        c.putInt("MinOccupationTicks", bee.minTicksInHive());
                        list.add(c);
                    }
                    return list;
                }
            }
        }

        /** Returns what the component cannot take. */
        private static Tag writePart(ItemStack stack, String part, Tag t) {
            switch (part) {
                case "Items" -> {
                    set(stack, DataComponents.CONTAINER, t instanceof ListTag list && !list.isEmpty() ? ItemStackNbt.containerOf(list) : null);
                    return t instanceof ListTag ? null : t;
                }
                case "Lock" -> {
                    set(stack, DataComponents.LOCK, t instanceof StringTag s && !s.getAsString().isEmpty() ? new LockCode(s.getAsString()) : null);
                    return t instanceof StringTag ? null : t;
                }
                case "Patterns" -> {
                    BannerPatternLayers.Builder layers = new BannerPatternLayers.Builder();
                    ListTag left = new ListTag();
                    boolean any = false;
                    if (t instanceof ListTag list) {
                        for (Tag e : list) {
                            var pattern = e instanceof CompoundTag c && c.contains("Pattern", Tag.TAG_STRING) ? Round9Compat.pattern(c.getString("Pattern")) : null;
                            if (pattern != null) {
                                layers.add(pattern, DyeColor.byId(((CompoundTag) e).getInt("Color")));
                                any = true;
                            } else left.add(e.copy());
                        }
                    }
                    set(stack, DataComponents.BANNER_PATTERNS, any ? layers.build() : null);
                    return t instanceof ListTag ? nullIfEmpty(left) : t;
                }
                case "Base" -> {
                    set(stack, DataComponents.BASE_COLOR, t instanceof NumericTag n ? DyeColor.byId(n.getAsInt()) : null);
                    return t instanceof NumericTag ? null : t;
                }
                case "sherds" -> {
                    var pot = t == null ? null : net.minecraft.world.level.block.entity.PotDecorations.CODEC.parse(NbtOps.INSTANCE, t).result().orElse(null);
                    set(stack, DataComponents.POT_DECORATIONS, pot);
                    return pot == null ? t : null;
                }
                default -> {
                    List<BeehiveBlockEntity.Occupant> bees = new ArrayList<>();
                    if (t instanceof ListTag list) for (int i = 0; i < list.size(); i++) {
                        CompoundTag c = list.getCompound(i);
                        bees.add(new BeehiveBlockEntity.Occupant(CustomData.of(c.getCompound("EntityData")), c.getInt("TicksInHive"), c.getInt("MinOccupationTicks")));
                    }
                    set(stack, DataComponents.BEES, bees.isEmpty() ? null : List.copyOf(bees));
                    return t instanceof ListTag ? null : t;
                }
            }
        }

        @Override
        Boolean bare(ItemStack stack) {
            CustomData data = own(stack, DataComponents.BLOCK_ENTITY_DATA);
            if (data != null && !data.isEmpty()) return true;
            ItemContainerContents contents = own(stack, DataComponents.CONTAINER);
            if (contents != null && contents != ItemContainerContents.EMPTY && contents.nonEmptyItems().iterator().hasNext()) return true;
            LockCode lock = own(stack, DataComponents.LOCK);
            if (lock != null && !lock.key().isEmpty()) return true;
            var layers = own(stack, DataComponents.BANNER_PATTERNS);
            if (layers != null && !layers.layers().isEmpty()) return true;
            if (own(stack, DataComponents.BASE_COLOR) != null || readPart(stack, "sherds") != null) return true;
            var bees = own(stack, DataComponents.BEES);
            return bees != null && !bees.isEmpty();
        }

        @Override
        byte kind() {
            return Tag.TAG_COMPOUND;
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            CompoundTag out = copyOf(rest);
            CustomData data = own(stack, DataComponents.BLOCK_ENTITY_DATA);
            if (data != null) out.merge(data.copyTag());
            for (String part : PARTS) {
                Tag t = readPart(stack, part);
                if (t == null) continue;
                if (part.equals("Patterns")) addAll((ListTag) t, out.get(part));
                else if (part.equals("Items") && out.contains("Items", Tag.TAG_LIST)) continue;
                out.put(part, t);
            }
            return nullIfEmpty(out);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag value, HolderLookup.Provider provider) {
            CompoundTag was = copyOf(read(stack, rest, provider));
            CompoundTag be = value == null ? new CompoundTag() : ((CompoundTag) value).copy();
            CompoundTag old = copyOf(rest);
            CustomData data = own(stack, DataComponents.BLOCK_ENTITY_DATA);
            if (data != null) old.merge(data.copyTag());
            for (String part : PARTS) {
                if (!isPart(stack, part)) continue;
                boolean changed = differs(was, be, part);
                Tag t = be.get(part);
                be.remove(part);
                Tag left = changed ? writePart(stack, part, t) : old.get(part);
                if (left != null) be.put(part, left);
            }
            if (be.isEmpty() || be.size() == 1 && be.contains("id", Tag.TAG_STRING)) {
                // nothing but what the components hold (1.21.1's own BlockItem.setBlockEntityData drops a lone id as well)
                set(stack, DataComponents.BLOCK_ENTITY_DATA, null);
                return null;
            }
            // the component needs the block entity's id, which the old tag often left out
            if (!be.contains("id", Tag.TAG_STRING) && stack.getItem() instanceof net.minecraft.world.item.BlockItem item) {
                ResourceLocation id = blockEntityId(item.getBlock());
                if (id != null) be.putString("id", id.toString());
            }
            if (!be.contains("id", Tag.TAG_STRING)) {
                set(stack, DataComponents.BLOCK_ENTITY_DATA, null);
                return be;
            }
            if (data == null || !data.getUnsafe().equals(be)) set(stack, DataComponents.BLOCK_ENTITY_DATA, CustomData.of(be));
            return null;
        }
    }

    /** Data of the mob in a bucket: 1.20.1 had each of these beside the others in the tag, 1.21.1 has them together in one component. */
    private static final class BucketKey extends Key {
        /** The game's own list (ItemStackComponentizationFix). */
        static final List<String> NAMES = List.of("NoAI", "Silent", "NoGravity", "Glowing", "Invulnerable", "Health", "Age", "Variant", "HuntingCooldown", "BucketVariantTag");

        BucketKey(String name) {
            super(name, DataComponents.BUCKET_ENTITY_DATA);
        }

        @Override
        boolean on(ItemStack stack) {
            return stack.getItem() instanceof net.minecraft.world.item.MobBucketItem;
        }

        @Override
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            return on(stack) && NAMES.containsAll(((CustomData) value).getUnsafe().getAllKeys());
        }

        @Override
        boolean present(ItemStack stack) {
            CustomData data = own(stack, DataComponents.BUCKET_ENTITY_DATA);
            return data != null && data.contains(name);
        }

        @Override
        Boolean bare(ItemStack stack) {
            return true;
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            return present(stack) ? own(stack, DataComponents.BUCKET_ENTITY_DATA).copyTag().get(name) : rest == null ? null : rest.copy();
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            CustomData data = own(stack, DataComponents.BUCKET_ENTITY_DATA);
            CompoundTag all = data == null ? new CompoundTag() : data.copyTag();
            if (now == null) all.remove(name);
            else all.put(name, now.copy());
            set(stack, DataComponents.BUCKET_ENTITY_DATA, all.isEmpty() ? null : CustomData.of(all));
            return null;
        }
    }

    private static final class EntityKey extends Key {
        EntityKey() {
            super("EntityTag", DataComponents.ENTITY_DATA);
        }

        @Override
        Boolean bare(ItemStack stack) {
            CustomData data = own(stack, DataComponents.ENTITY_DATA);
            return data != null && !data.isEmpty();
        }

        @Override
        byte kind() {
            return Tag.TAG_COMPOUND;
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            CustomData data = own(stack, DataComponents.ENTITY_DATA);
            return data != null && !data.isEmpty() ? data.copyTag() : rest == null ? null : rest.copy();
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            if (now instanceof CompoundTag tag && !tag.isEmpty()) {
                // 1.21.1's entity data needs the entity id, which the old EntityTag often left out (a painting's {variant:...}): taken from the item;
                // without one the tag stays custom data
                CompoundTag entity = tag.copy();
                if (!entity.contains("id", Tag.TAG_STRING)) {
                    var type = ItemStackNbt.entityTypeOf(stack);
                    if (type != null) entity.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
                }
                if (entity.contains("id", Tag.TAG_STRING)) {
                    set(stack, DataComponents.ENTITY_DATA, CustomData.of(entity));
                    return null;
                }
            }
            set(stack, DataComponents.ENTITY_DATA, null);
            return now == null ? null : now.copy();
        }
    }

    // ------------------------------------------------------------------ several keys over one component

    /** Keys that are the fields of one component: a write of one settles all of them, with what the custom data holds of the others. */
    private abstract static class Group<T> {
        final DataComponentType<T> type;
        private final String[] names;

        Group(DataComponentType<T> type, String... names) {
            this.type = type;
            this.names = names;
        }

        abstract boolean on(ItemStack stack);

        abstract void read(T value, CompoundTag out, HolderLookup.Provider provider);

        /** Whether the fields make this value again. */
        boolean says(T value) {
            return true;
        }

        /** The component of the fields, null for the item's default; takes the fields it holds out of {@code fields}, what stays there stays custom data. */
        abstract T write(ItemStack stack, T old, CompoundTag fields, HolderLookup.Provider provider);

        private void settle(ItemStack stack, Map<String, Tag> custom, String name, Tag now, HolderLookup.Provider provider) {
            CompoundTag fields = new CompoundTag();
            T own = own(stack, type);
            if (own != null) read(own, fields, provider);
            for (String other : names) if (custom.containsKey(other)) fields.put(other, custom.get(other));
            fields.remove(name);
            CompoundTag without = fields.copy();
            if (now != null) fields.put(name, now.copy());
            T value = fields.isEmpty() ? null : write(stack, own, fields, provider);
            // a value the component's own codec refuses (a page too long) would lose the whole stack when it is saved
            if (value != null && type.codecOrThrow().encodeStart(ops(provider), value).isError()) {
                fields = without;
                value = fields.isEmpty() ? null : write(stack, own, fields, provider);
                if (now != null) fields.put(name, now.copy());
            }
            set(stack, type, value);
            for (String other : names) {
                Tag left = fields.get(other);
                if (left == null) custom.remove(other);
                else custom.put(other, left);
            }
        }

        Key key(String name) {
            return new Key(name, type) {
                @Override
                boolean on(ItemStack stack) {
                    return Group.this.on(stack);
                }

                @Override
                @SuppressWarnings("unchecked")
                boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
                    return on(stack) && Group.this.says((T) value);
                }

                @Override
                Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
                    if (rest != null) return rest.copy(); // what the component could not take is the value
                    T own = own(stack, type);
                    if (own == null) return null;
                    CompoundTag fields = new CompoundTag();
                    Group.this.read(own, fields, provider);
                    return fields.get(name);
                }

                @Override
                void write(ItemStack stack, Map<String, Tag> custom, Tag now, HolderLookup.Provider provider) {
                    settle(stack, custom, name, now, provider);
                }

                @Override
                Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
                    throw new UnsupportedOperationException(); // written as a group
                }
            };
        }
    }

    private static boolean isPotion(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.PotionItem || stack.getItem() instanceof net.minecraft.world.item.TippedArrowItem;
    }

    /** {@code Potion}, {@code CustomPotionColor}, {@code CustomPotionEffects}: PotionUtils read and wrote them on any item. */
    private static final Group<PotionContents> POTION = new Group<>(DataComponents.POTION_CONTENTS, "Potion", "CustomPotionColor", "CustomPotionEffects") {
        @Override
        boolean on(ItemStack stack) {
            return true;
        }

        @Override
        void read(PotionContents value, CompoundTag out, HolderLookup.Provider provider) {
            value.potion().flatMap(Holder::unwrapKey).ifPresent(k -> out.putString("Potion", k.location().toString()));
            value.customColor().ifPresent(c -> out.putInt("CustomPotionColor", c));
            if (!value.customEffects().isEmpty()) {
                ListTag list = new ListTag();
                for (MobEffectInstance effect : value.customEffects()) list.add(effectTag(effect));
                out.put("CustomPotionEffects", list);
            }
        }

        @Override
        PotionContents write(ItemStack stack, PotionContents old, CompoundTag fields, HolderLookup.Provider provider) {
            Optional<Holder<net.minecraft.world.item.alchemy.Potion>> potion = Optional.empty();
            // an id without a namespace on an item that is no potion is taken for the mod's own word
            if (fields.get("Potion") instanceof StringTag s && (isPotion(stack) || s.getAsString().indexOf(':') > 0)) {
                ResourceLocation id = s.getAsString().isEmpty() ? null : ResourceLocation.tryParse(s.getAsString());
                potion = id == null ? Optional.empty() : BuiltInRegistries.POTION.getHolder(id).map(h -> h);
                if (potion.isPresent()) fields.remove("Potion");
            }
            Optional<Integer> color = Optional.empty();
            if (fields.get("CustomPotionColor") instanceof NumericTag n) {
                color = Optional.of(n.getAsInt());
                fields.remove("CustomPotionColor");
            }
            List<MobEffectInstance> effects = new ArrayList<>();
            if (fields.get("CustomPotionEffects") instanceof ListTag list) {
                for (Tag t : list) {
                    MobEffectInstance effect = effect(t, provider);
                    if (effect != null) effects.add(effect);
                }
                // all of them or, with one the game does not know, the list as it is: the component has the ones it knows
                if (effects.size() == list.size()) fields.remove("CustomPotionEffects");
            }
            PotionContents value = new PotionContents(potion, color, List.copyOf(effects));
            return value.equals(PotionContents.EMPTY) ? null : value;
        }
    };

    /** An effect as 1.20.1's {@code MobEffectInstance.save} wrote it (Forge added the id by name). */
    static CompoundTag effectTag(MobEffectInstance effect) {
        CompoundTag c = new CompoundTag();
        c.putInt("Id", legacyId(effect.getEffect().value()));
        effect.getEffect().unwrapKey().ifPresent(k -> c.putString("forge:id", k.location().toString()));
        c.putByte("Amplifier", (byte) effect.getAmplifier());
        c.putInt("Duration", effect.getDuration());
        c.putBoolean("Ambient", effect.isAmbient());
        c.putBoolean("ShowParticles", effect.isVisible());
        c.putBoolean("ShowIcon", effect.showIcon());
        return c;
    }

    /** The number 1.20.1 knew an effect by: its registry counted from 1, 1.21.1's from 0. */
    static int legacyId(MobEffect effect) {
        return BuiltInRegistries.MOB_EFFECT.getId(effect) + 1;
    }

    private static Holder<MobEffect> effectType(CompoundTag c, String nameKey, String idKey) {
        if (c.contains(nameKey, Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(c.getString(nameKey));
            Holder<MobEffect> named = id == null ? null : BuiltInRegistries.MOB_EFFECT.getHolder(id).orElse(null);
            if (named != null) return named;
            return null;
        }
        return c.contains(idKey, Tag.TAG_ANY_NUMERIC) ? BuiltInRegistries.MOB_EFFECT.getHolder((c.getInt(idKey) & (c.contains(idKey, Tag.TAG_BYTE) ? 255 : -1)) - 1)
                .orElse(null) : null;
    }

    /** An effect in the 1.20.1 form or in 1.21.1's (what {@code effect.save(tag)} writes for a mod now); null when it names no effect. */
    static MobEffectInstance effect(Tag tag, HolderLookup.Provider provider) {
        if (!(tag instanceof CompoundTag c)) return null;
        if (c.contains("id", Tag.TAG_STRING)) return MobEffectInstance.CODEC.parse(ops(provider), c).result().orElse(null);
        Holder<MobEffect> type = effectType(c, "forge:id", "Id");
        if (type == null) return null;
        boolean particles = !c.contains("ShowParticles", Tag.TAG_ANY_NUMERIC) || c.getBoolean("ShowParticles");
        return new MobEffectInstance(type, c.getInt("Duration"), Math.max(0, c.getByte("Amplifier")), c.getBoolean("Ambient"), particles,
                c.contains("ShowIcon", Tag.TAG_ANY_NUMERIC) ? c.getBoolean("ShowIcon") : particles);
    }

    private static final WrittenBookContent BLANK = new WrittenBookContent(Filterable.passThrough(""), "", 0, List.of(), false);

    private static final Group<WrittenBookContent> WRITTEN_BOOK = new Group<>(DataComponents.WRITTEN_BOOK_CONTENT,
            "title", "filtered_title", "author", "generation", "resolved", "pages", "filtered_pages") {
        @Override
        boolean on(ItemStack stack) {
            return stack.getItem() instanceof net.minecraft.world.item.WrittenBookItem;
        }

        @Override
        void read(WrittenBookContent value, CompoundTag out, HolderLookup.Provider provider) {
            if (!value.title().raw().isEmpty()) out.putString("title", value.title().raw());
            value.title().filtered().ifPresent(t -> out.putString("filtered_title", t));
            if (!value.author().isEmpty()) out.putString("author", value.author());
            if (value.generation() != 0) out.putInt("generation", value.generation());
            if (value.resolved()) out.putBoolean("resolved", true);
            pages(value.pages(), page -> TextJson1201.toJson(page, provider), out);
        }

        @Override
        WrittenBookContent write(ItemStack stack, WrittenBookContent old, CompoundTag fields, HolderLookup.Provider provider) {
            String title = "", author = "";
            Optional<String> filtered = Optional.empty();
            int generation = 0;
            if (fields.get("title") instanceof StringTag s && s.getAsString().length() <= WrittenBookContent.TITLE_MAX_LENGTH) {
                title = s.getAsString();
                fields.remove("title");
            }
            if (fields.get("filtered_title") instanceof StringTag s && s.getAsString().length() <= WrittenBookContent.TITLE_MAX_LENGTH) {
                filtered = Optional.of(s.getAsString());
                fields.remove("filtered_title");
            }
            if (fields.get("author") instanceof StringTag s) {
                author = s.getAsString();
                fields.remove("author");
            }
            if (fields.get("generation") instanceof NumericTag n && n.getAsInt() >= 0 && n.getAsInt() <= WrittenBookContent.MAX_GENERATION) {
                generation = n.getAsInt();
                fields.remove("generation");
            }
            boolean resolved = flag(fields, "resolved");
            fields.remove("resolved");
            List<Filterable<Component>> pages = pages(fields, text -> {
                Component page = component(text, provider);
                return page != null ? page : Component.literal(text); // 1.20.1 showed a page that is no JSON as its text
            });
            WrittenBookContent value = new WrittenBookContent(new Filterable<>(title, filtered), author, generation, pages, resolved);
            return value.equals(BLANK) ? null : value;
        }
    };

    private static final Group<WritableBookContent> WRITABLE_BOOK = new Group<>(DataComponents.WRITABLE_BOOK_CONTENT, "pages", "filtered_pages") {
        @Override
        boolean on(ItemStack stack) {
            return stack.getItem() instanceof net.minecraft.world.item.WritableBookItem;
        }

        @Override
        void read(WritableBookContent value, CompoundTag out, HolderLookup.Provider provider) {
            pages(value.pages(), page -> page, out);
        }

        @Override
        WritableBookContent write(ItemStack stack, WritableBookContent old, CompoundTag fields, HolderLookup.Provider provider) {
            if (fields.get("pages") instanceof ListTag list && list.size() > WritableBookContent.MAX_PAGES) return null;
            List<Filterable<String>> pages = pages(fields, text -> text);
            return pages.isEmpty() ? null : new WritableBookContent(pages);
        }
    };

    private static <T> void pages(List<Filterable<T>> pages, java.util.function.Function<T, String> text, CompoundTag out) {
        if (pages.isEmpty()) return;
        ListTag list = new ListTag();
        CompoundTag filtered = new CompoundTag();
        for (int i = 0; i < pages.size(); i++) {
            list.add(StringTag.valueOf(text.apply(pages.get(i).raw())));
            if (pages.get(i).filtered().isPresent()) filtered.putString(String.valueOf(i), text.apply(pages.get(i).filtered().get()));
        }
        out.put("pages", list);
        if (!filtered.isEmpty()) out.put("filtered_pages", filtered);
    }

    private static <T> List<Filterable<T>> pages(CompoundTag fields, java.util.function.Function<String, T> page) {
        if (!(fields.get("pages") instanceof ListTag list)) return List.of();
        CompoundTag filtered = copyOf(fields.get("filtered_pages"));
        List<Filterable<T>> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String key = String.valueOf(i);
            out.add(new Filterable<>(page.apply(list.getString(i)), filtered.contains(key, Tag.TAG_STRING) ? Optional.of(page.apply(filtered.getString(key))) : Optional.empty()));
            filtered.remove(key);
        }
        fields.remove("pages");
        if (filtered.isEmpty()) fields.remove("filtered_pages");
        else fields.put("filtered_pages", filtered);
        return out;
    }

    private static final Group<LodestoneTracker> LODESTONE = new Group<>(DataComponents.LODESTONE_TRACKER,
            "LodestonePos", "LodestoneDimension", "LodestoneTracked") {
        @Override
        boolean on(ItemStack stack) {
            return stack.getItem() instanceof net.minecraft.world.item.CompassItem;
        }

        @Override
        boolean says(LodestoneTracker value) {
            return value.target().isPresent(); // the flag alone makes no lodestone compass
        }

        @Override
        void read(LodestoneTracker value, CompoundTag out, HolderLookup.Provider provider) {
            value.target().ifPresent(t -> {
                CompoundTag pos = new CompoundTag();
                pos.putInt("X", t.pos().getX());
                pos.putInt("Y", t.pos().getY());
                pos.putInt("Z", t.pos().getZ());
                out.put("LodestonePos", pos);
                out.putString("LodestoneDimension", t.dimension().location().toString());
            });
            out.putBoolean("LodestoneTracked", value.tracked());
        }

        @Override
        LodestoneTracker write(ItemStack stack, LodestoneTracker old, CompoundTag fields, HolderLookup.Provider provider) {
            ResourceLocation dimension = fields.contains("LodestoneDimension", Tag.TAG_STRING) ? ResourceLocation.tryParse(fields.getString("LodestoneDimension")) : null;
            CompoundTag pos = compound(fields.get("LodestonePos"));
            boolean tracked = !fields.contains("LodestoneTracked") || flag(fields, "LodestoneTracked");
            if (pos == null || dimension == null) {
                // a compass whose lodestone is gone kept its dimension; the flag alone made no lodestone compass
                if (!fields.contains("LodestonePos") && !fields.contains("LodestoneDimension") && (old == null || old.target().isPresent())) return null;
                fields.remove("LodestoneTracked");
                return new LodestoneTracker(Optional.empty(), tracked);
            }
            fields.remove("LodestonePos");
            fields.remove("LodestoneDimension");
            fields.remove("LodestoneTracked");
            return new LodestoneTracker(Optional.of(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    new BlockPos(pos.getInt("X"), pos.getInt("Y"), pos.getInt("Z")))), tracked);
        }
    };

    // ------------------------------------------------------------------ keys of one item

    /** A key that is the whole value of a component on the items {@code on} accepts. */
    private abstract static class OwnKey<T> extends Key {
        private final DataComponentType<T> type;
        private final Predicate<ItemStack> on;

        OwnKey(String name, DataComponentType<T> type, Predicate<ItemStack> on) {
            super(name, type);
            this.type = type;
            this.on = on;
        }

        @Override
        boolean on(ItemStack stack) {
            return on.test(stack);
        }

        abstract Tag from(ItemStack stack, T value, HolderLookup.Provider provider);

        /** The component of the value; null when it cannot be one (it then stays in the custom data). */
        abstract T to(ItemStack stack, T old, Tag now, HolderLookup.Provider provider);

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            if (rest != null) return rest.copy();
            T own = own(stack, type);
            return own == null ? null : from(stack, own, provider);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            T value = now == null ? null : to(stack, own(stack, type), now, provider);
            set(stack, type, value);
            return now != null && value == null ? now.copy() : null;
        }
    }

    /** A key whose old form is the component's own saved form. */
    private static <T> Key same(String name, DataComponentType<T> type, Codec<T> codec, Predicate<ItemStack> on) {
        return new OwnKey<T>(name, type, on) {
            @Override
            Tag from(ItemStack stack, T value, HolderLookup.Provider provider) {
                return codec.encodeStart(ops(provider), value).result().orElse(null);
            }

            @Override
            T to(ItemStack stack, T old, Tag now, HolderLookup.Provider provider) {
                return codec.parse(ops(provider), now).result().orElse(null);
            }
        };
    }

    private static final Key BLOCK_STATE = new OwnKey<net.minecraft.world.item.component.BlockItemStateProperties>("BlockStateTag", DataComponents.BLOCK_STATE, stack -> true) {
        @Override
        Tag from(ItemStack stack, net.minecraft.world.item.component.BlockItemStateProperties value, HolderLookup.Provider provider) {
            CompoundTag c = new CompoundTag();
            value.properties().forEach(c::putString);
            return nullIfEmpty(c);
        }

        @Override
        net.minecraft.world.item.component.BlockItemStateProperties to(ItemStack stack, net.minecraft.world.item.component.BlockItemStateProperties old, Tag now,
                HolderLookup.Provider provider) {
            if (!(now instanceof CompoundTag c)) return null;
            Map<String, String> states = new HashMap<>();
            for (String k : c.getAllKeys()) states.put(k, c.get(k).getAsString()); // numbers were read as their text too
            return new net.minecraft.world.item.component.BlockItemStateProperties(Map.copyOf(states));
        }
    };

    private static final Key TRIM = new OwnKey<net.minecraft.world.item.armortrim.ArmorTrim>("Trim", DataComponents.TRIM, stack -> true) {
        @Override
        Tag from(ItemStack stack, net.minecraft.world.item.armortrim.ArmorTrim value, HolderLookup.Provider provider) {
            return net.minecraft.world.item.armortrim.ArmorTrim.CODEC.encodeStart(ops(provider), value.withTooltip(true)).result().orElse(null);
        }

        @Override
        net.minecraft.world.item.armortrim.ArmorTrim to(ItemStack stack, net.minecraft.world.item.armortrim.ArmorTrim old, Tag now, HolderLookup.Provider provider) {
            var trim = net.minecraft.world.item.armortrim.ArmorTrim.CODEC.parse(ops(provider), now).result().orElse(null);
            return trim != null && old != null && !old.equals(old.withTooltip(true)) ? trim.withTooltip(false) : trim;
        }
    };

    private static CompoundTag explosionTag(FireworkExplosion e) {
        CompoundTag c = new CompoundTag();
        DroppedMembers1201.writeFireworkShape(e.shape(), c);
        c.putIntArray("Colors", e.colors().toIntArray());
        if (!e.fadeColors().isEmpty()) c.putIntArray("FadeColors", e.fadeColors().toIntArray());
        if (e.hasTrail()) c.putBoolean("Trail", true);
        if (e.hasTwinkle()) c.putBoolean("Flicker", true);
        return c;
    }

    private static FireworkExplosion explosion(CompoundTag c) {
        return new FireworkExplosion(DroppedMembers1201.fireworkShape(c), new IntArrayList(c.getIntArray("Colors")),
                new IntArrayList(c.getIntArray("FadeColors")), c.getBoolean("Trail"), c.getBoolean("Flicker"));
    }

    private static final Key FIREWORKS = new OwnKey<Fireworks>("Fireworks", DataComponents.FIREWORKS,
            stack -> stack.getItem() instanceof net.minecraft.world.item.FireworkRocketItem) {
        @Override
        Tag from(ItemStack stack, Fireworks value, HolderLookup.Provider provider) {
            CompoundTag c = new CompoundTag();
            c.putByte("Flight", (byte) value.flightDuration());
            if (!value.explosions().isEmpty()) {
                ListTag list = new ListTag();
                for (FireworkExplosion e : value.explosions()) list.add(explosionTag(e));
                c.put("Explosions", list);
            }
            return c;
        }

        @Override
        Fireworks to(ItemStack stack, Fireworks old, Tag now, HolderLookup.Provider provider) {
            if (!(now instanceof CompoundTag c)) return null;
            ListTag list = c.getList("Explosions", Tag.TAG_COMPOUND);
            List<FireworkExplosion> out = new ArrayList<>();
            for (int i = 0; i < list.size() && i < Fireworks.MAX_EXPLOSIONS; i++) out.add(explosion(list.getCompound(i)));
            return new Fireworks(c.getByte("Flight") & 255, List.copyOf(out));
        }
    };

    private static final Key EXPLOSION = new OwnKey<FireworkExplosion>("Explosion", DataComponents.FIREWORK_EXPLOSION,
            stack -> stack.getItem() instanceof net.minecraft.world.item.FireworkStarItem) {
        @Override
        Tag from(ItemStack stack, FireworkExplosion value, HolderLookup.Provider provider) {
            return explosionTag(value);
        }

        @Override
        FireworkExplosion to(ItemStack stack, FireworkExplosion old, Tag now, HolderLookup.Provider provider) {
            return now instanceof CompoundTag c ? explosion(c) : null;
        }
    };

    private static final Key SKULL_OWNER = new OwnKey<ResolvableProfile>("SkullOwner", DataComponents.PROFILE,
            stack -> stack.getItem() instanceof net.minecraft.world.item.PlayerHeadItem) {
        @Override
        Tag from(ItemStack stack, ResolvableProfile value, HolderLookup.Provider provider) {
            if (value.id().isEmpty() && value.properties().isEmpty()) return value.name().map(n -> (Tag) StringTag.valueOf(n)).orElseGet(CompoundTag::new);
            CompoundTag c = new CompoundTag();
            value.name().ifPresent(n -> c.putString("Name", n));
            value.id().ifPresent(id -> c.putUUID("Id", id));
            if (!value.properties().isEmpty()) {
                CompoundTag properties = new CompoundTag();
                for (String name : value.properties().keySet()) {
                    ListTag list = new ListTag();
                    for (com.mojang.authlib.properties.Property p : value.properties().get(name)) {
                        CompoundTag t = new CompoundTag();
                        t.putString("Value", p.value());
                        if (p.signature() != null) t.putString("Signature", p.signature());
                        list.add(t);
                    }
                    properties.put(name, list);
                }
                c.put("Properties", properties);
            }
            return c;
        }

        @Override
        ResolvableProfile to(ItemStack stack, ResolvableProfile old, Tag now, HolderLookup.Provider provider) {
            var properties = new com.mojang.authlib.properties.PropertyMap();
            String name;
            java.util.UUID id = null;
            if (now instanceof StringTag s) name = s.getAsString();
            else if (now instanceof CompoundTag c) {
                name = c.getString("Name");
                id = uuid(c, "Id");
                CompoundTag all = c.getCompound("Properties");
                for (String key : all.getAllKeys()) {
                    ListTag list = all.getList(key, Tag.TAG_COMPOUND);
                    for (int i = 0; i < list.size(); i++) {
                        CompoundTag p = list.getCompound(i);
                        properties.put(key, new com.mojang.authlib.properties.Property(key, p.getString("Value"),
                                p.contains("Signature", Tag.TAG_STRING) ? p.getString("Signature") : null));
                    }
                }
            } else return null;
            if (!name.isEmpty() && !net.minecraft.util.StringUtil.isValidPlayerName(name)) return null;
            if (name.isEmpty() && id == null && properties.isEmpty()) return null;
            return new ResolvableProfile(name.isEmpty() ? Optional.empty() : Optional.of(name), Optional.ofNullable(id), properties);
        }
    };

    private static ListTag stacks(Iterable<ItemStack> stacks) {
        ListTag list = new ListTag();
        for (ItemStack s : stacks) if (!s.isEmpty()) list.add(ItemStackNbt.save(s, new CompoundTag()));
        return list;
    }

    private static List<ItemStack> stacks(ListTag list) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            ItemStack s = ItemStackNbt.of(list.getCompound(i));
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    /** {@code ChargedProjectiles} and {@code Charged}: 1.20.1 wrote the list first and asked only the flag; 1.21.1's crossbow is charged while it has projectiles. */
    private static final Group<net.minecraft.world.item.component.ChargedProjectiles> CROSSBOW = new Group<>(DataComponents.CHARGED_PROJECTILES,
            "ChargedProjectiles", "Charged") {
        @Override
        boolean on(ItemStack stack) {
            return stack.getItem() instanceof net.minecraft.world.item.CrossbowItem;
        }

        @Override
        void read(net.minecraft.world.item.component.ChargedProjectiles value, CompoundTag out, HolderLookup.Provider provider) {
            if (value.isEmpty()) return;
            out.put("ChargedProjectiles", stacks(value.getItems()));
            out.putBoolean("Charged", true);
        }

        @Override
        net.minecraft.world.item.component.ChargedProjectiles write(ItemStack stack, net.minecraft.world.item.component.ChargedProjectiles old, CompoundTag fields,
                HolderLookup.Provider provider) {
            boolean charged = flag(fields, "Charged");
            if (!charged && fields.get("Charged") instanceof NumericTag) fields.remove("Charged");
            if (!(fields.get("ChargedProjectiles") instanceof ListTag list)) return null;
            List<ItemStack> projectiles = charged ? stacks(list) : List.of();
            if (list.isEmpty()) fields.remove("ChargedProjectiles");
            if (projectiles.isEmpty()) return null; // not loaded: the list, or the flag alone, waits in the custom data
            fields.remove("ChargedProjectiles");
            fields.remove("Charged");
            return net.minecraft.world.item.component.ChargedProjectiles.of(projectiles);
        }
    };

    private static final Key BUNDLE = new OwnKey<net.minecraft.world.item.component.BundleContents>("Items", DataComponents.BUNDLE_CONTENTS,
            stack -> stack.getItem() instanceof net.minecraft.world.item.BundleItem) {
        @Override
        Tag from(ItemStack stack, net.minecraft.world.item.component.BundleContents value, HolderLookup.Provider provider) {
            return nullIfEmpty(stacks(value.items()));
        }

        @Override
        net.minecraft.world.item.component.BundleContents to(ItemStack stack, net.minecraft.world.item.component.BundleContents old, Tag now, HolderLookup.Provider provider) {
            return now instanceof ListTag list ? new net.minecraft.world.item.component.BundleContents(stacks(list)) : null;
        }
    };

    private static final Key STEW = new OwnKey<SuspiciousStewEffects>("Effects", DataComponents.SUSPICIOUS_STEW_EFFECTS,
            stack -> stack.getItem() instanceof net.minecraft.world.item.SuspiciousStewItem) {
        @Override
        Tag from(ItemStack stack, SuspiciousStewEffects value, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            for (SuspiciousStewEffects.Entry e : value.effects()) {
                CompoundTag c = new CompoundTag();
                c.putInt("EffectId", legacyId(e.effect().value()));
                e.effect().unwrapKey().ifPresent(k -> c.putString("forge:effect_id", k.location().toString()));
                c.putInt("EffectDuration", e.duration());
                list.add(c);
            }
            return nullIfEmpty(list);
        }

        @Override
        SuspiciousStewEffects to(ItemStack stack, SuspiciousStewEffects old, Tag now, HolderLookup.Provider provider) {
            if (!(now instanceof ListTag list)) return null;
            List<SuspiciousStewEffects.Entry> out = new ArrayList<>();
            for (Tag t : list) {
                Holder<MobEffect> type = t instanceof CompoundTag c ? effectType(c, "forge:effect_id", "EffectId") : null;
                if (type == null) return null;
                CompoundTag c = (CompoundTag) t;
                out.add(new SuspiciousStewEffects.Entry(type, c.contains("EffectDuration", Tag.TAG_ANY_NUMERIC) ? c.getInt("EffectDuration")
                        : 160)); // 1.20.1's default as well
            }
            return new SuspiciousStewEffects(List.copyOf(out));
        }
    };

    /** The map decorations by the number 1.20.1 saved. */
    private static final List<String> DECORATIONS = List.of("player", "frame", "red_marker", "blue_marker", "target_x", "target_point", "player_off_map", "player_off_limits",
            "mansion", "monument", "banner_white", "banner_orange", "banner_magenta", "banner_light_blue", "banner_yellow", "banner_lime", "banner_pink", "banner_gray",
            "banner_light_gray", "banner_cyan", "banner_purple", "banner_blue", "banner_brown", "banner_green", "banner_red", "banner_black", "red_x", "village_desert",
            "village_plains", "village_savanna", "village_snowy", "village_taiga", "jungle_temple", "swamp_hut");

    private static final class DecorationsKey extends Key {
        DecorationsKey() {
            super("Decorations", DataComponents.MAP_DECORATIONS);
        }

        @Override
        byte kind() {
            return Tag.TAG_LIST;
        }

        @Override
        boolean on(ItemStack stack) {
            return isMap(stack);
        }

        @Override
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            return on(stack) && ((MapDecorations) value).decorations().values().stream().allMatch(e -> number(e) >= 0);
        }

        private static int number(MapDecorations.Entry e) {
            return e.type().unwrapKey().filter(k -> k.location().getNamespace().equals("minecraft")).map(k -> DECORATIONS.indexOf(k.location().getPath())).orElse(-1);
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            MapDecorations own = own(stack, DataComponents.MAP_DECORATIONS);
            if (own != null) own.decorations().forEach((id, e) -> {
                int number = number(e);
                if (number < 0) return;
                CompoundTag c = new CompoundTag();
                c.putString("id", id);
                c.putByte("type", (byte) number);
                c.putDouble("x", e.x());
                c.putDouble("z", e.z());
                c.putDouble("rot", e.rotation());
                list.add(c);
            });
            addAll(list, rest);
            return nullIfEmpty(list);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            Map<String, MapDecorations.Entry> out = new HashMap<>();
            MapDecorations own = own(stack, DataComponents.MAP_DECORATIONS);
            if (own != null) own.decorations().forEach((id, e) -> {
                if (number(e) < 0) out.put(id, e);
            });
            ListTag left = new ListTag();
            if (now instanceof ListTag list) {
                for (Tag t : list) {
                    CompoundTag c = compound(t);
                    int number = c == null || !c.contains("type", Tag.TAG_ANY_NUMERIC) ? -1 : c.getByte("type");
                    var type = number < 0 || number >= DECORATIONS.size() ? null
                            : BuiltInRegistries.MAP_DECORATION_TYPE.getHolder(ResourceLocation.withDefaultNamespace(DECORATIONS.get(number))).orElse(null);
                    if (type == null) left.add(t.copy());
                    else out.put(c.getString("id"), new MapDecorations.Entry(type, c.getDouble("x"), c.getDouble("z"), (float) c.getDouble("rot")));
                }
            }
            set(stack, DataComponents.MAP_DECORATIONS, out.isEmpty() ? null : new MapDecorations(Map.copyOf(out)));
            return nullIfEmpty(left);
        }
    }

    // ------------------------------------------------------------------ hide flags

    /**
     * {@code HideFlags}: one bit per part of the tooltip; 1.21.1 keeps each in the component the part shows. A bit whose component the stack lacks stays in
     * the custom data, and hides the component once it comes ({@link LiveItemTag} applies the flags again after such a write).
     */
    static final class HideFlagsKey extends Key {
        HideFlagsKey() {
            super("HideFlags", DataComponents.ENCHANTMENTS, DataComponents.STORED_ENCHANTMENTS, DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.UNBREAKABLE,
                    DataComponents.CAN_BREAK, DataComponents.CAN_PLACE_ON, DataComponents.HIDE_ADDITIONAL_TOOLTIP, DataComponents.DYED_COLOR, DataComponents.TRIM);
        }

        /** Of the other components it says only whether they are hidden. */
        @Override
        boolean says(ItemStack stack, DataComponentType<?> type, Object value) {
            return type == DataComponents.HIDE_ADDITIONAL_TOOLTIP;
        }

        private static final int ALL_BITS = 255;

        private static int flags(ItemStack stack, Tag rest) {
            int flags = rest instanceof NumericTag n ? n.getAsInt() : 0;
            if (stack.isComponentsPatchEmpty()) return flags;
            for (LegacyTooltipPart part : LegacyTooltipPart.values()) if (hidden(stack, part)) flags |= part.getMask();
            return flags;
        }

        private static boolean hidden(ItemStack stack, LegacyTooltipPart part) {
            return switch (part) {
                case ENCHANTMENTS -> own(stack, DataComponents.ENCHANTMENTS) instanceof ItemEnchantments e && !e.equals(e.withTooltip(true));
                case MODIFIERS -> own(stack, DataComponents.ATTRIBUTE_MODIFIERS) instanceof ItemAttributeModifiers m && !m.showInTooltip();
                case UNBREAKABLE -> own(stack, DataComponents.UNBREAKABLE) instanceof Unbreakable u && !u.showInTooltip();
                case CAN_DESTROY -> own(stack, DataComponents.CAN_BREAK) instanceof net.minecraft.world.item.AdventureModePredicate p && !p.showInTooltip();
                case CAN_PLACE_ON -> own(stack, DataComponents.CAN_PLACE_ON) instanceof net.minecraft.world.item.AdventureModePredicate p && !p.showInTooltip();
                case ADDITIONAL -> own(stack, DataComponents.HIDE_ADDITIONAL_TOOLTIP) != null;
                case DYE -> own(stack, DataComponents.DYED_COLOR) instanceof DyedItemColor d && !d.showInTooltip();
                case UPGRADES -> own(stack, DataComponents.TRIM) instanceof net.minecraft.world.item.armortrim.ArmorTrim t && !t.equals(t.withTooltip(true));
            };
        }

        /** Shows or hides one part; false when the stack has no component to hide. */
        private static boolean apply(ItemStack stack, LegacyTooltipPart part, boolean hide) {
            switch (part) {
                case ENCHANTMENTS -> {
                    set(stack, DataComponents.ENCHANTMENTS, stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).withTooltip(!hide));
                    return true;
                }
                case MODIFIERS -> {
                    set(stack, DataComponents.ATTRIBUTE_MODIFIERS, stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).withTooltip(!hide));
                    return true;
                }
                case UNBREAKABLE -> {
                    Unbreakable u = stack.get(DataComponents.UNBREAKABLE);
                    if (u != null) set(stack, DataComponents.UNBREAKABLE, u.withTooltip(!hide));
                    return u != null;
                }
                case CAN_DESTROY -> {
                    var p = stack.get(DataComponents.CAN_BREAK);
                    if (p != null) set(stack, DataComponents.CAN_BREAK, p.withTooltip(!hide));
                    return p != null;
                }
                case CAN_PLACE_ON -> {
                    var p = stack.get(DataComponents.CAN_PLACE_ON);
                    if (p != null) set(stack, DataComponents.CAN_PLACE_ON, p.withTooltip(!hide));
                    return p != null;
                }
                case ADDITIONAL -> {
                    set(stack, DataComponents.HIDE_ADDITIONAL_TOOLTIP, hide ? net.minecraft.util.Unit.INSTANCE : null);
                    // an enchanted book's list was the "additional" part; 1.21.1 shows it from its component
                    ItemEnchantments stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
                    if (stored != null) set(stack, DataComponents.STORED_ENCHANTMENTS, stored.withTooltip(!hide));
                    return true;
                }
                case DYE -> {
                    DyedItemColor d = stack.get(DataComponents.DYED_COLOR);
                    if (d != null) set(stack, DataComponents.DYED_COLOR, d.withTooltip(!hide));
                    return d != null;
                }
                default -> {
                    var t = stack.get(DataComponents.TRIM);
                    if (t != null) set(stack, DataComponents.TRIM, t.withTooltip(!hide));
                    return t != null;
                }
            }
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            if (rest != null && !(rest instanceof NumericTag)) return rest.copy();
            int flags = flags(stack, rest);
            return flags == 0 ? null : IntTag.valueOf(flags);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            int flags = now instanceof NumericTag n ? n.getAsInt() : 0;
            int left = flags & ~ALL_BITS;
            for (LegacyTooltipPart part : LegacyTooltipPart.values()) {
                boolean hide = (flags & part.getMask()) != 0;
                if (hide == hidden(stack, part)) continue;
                if (!apply(stack, part, hide) && hide) left |= part.getMask();
            }
            return now != null && !(now instanceof NumericTag) ? now.copy() : left == 0 ? null : IntTag.valueOf(left);
        }

        /** The stack's flags as 1.20.1's {@code getHideFlags} answered them. */
        static int of(ItemStack stack) {
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            return flags(stack, data == null ? null : data.getUnsafe().get("HideFlags"));
        }
    }

    // ------------------------------------------------------------------ what no other key says

    /**
     * The components no key of the old tag says: those 1.21.1 added (an ominous bottle's level, a stack size of the stack's own), those of today's mods, and a part
     * only half said (an item name that is no translation). A mod that keeps an item as id and tag, or compares two by them, lost these and took such items
     * for the same. They are in the tag in the component form, under the name the 1.12.2 stacks use as well.
     *
     * <p>A tag without the key leaves the components alone ({@link LiveItemTag#replace}); only the key itself taken out of a stack's tag takes them away. What cannot be
     * read (its mod is gone) waits in the custom data.</p>
     */
    static final class UnsaidKey extends Key {
        private static volatile Key[] of;
        private static volatile Map<DataComponentType<?>, List<Key>> sayers = Map.of();

        UnsaidKey() {
            super("mcc$components");
        }

        private static List<Key> sayers(DataComponentType<?> type) {
            Key[] all = ALL;
            if (of != all) {
                Map<DataComponentType<?>, List<Key>> by = new java.util.IdentityHashMap<>();
                for (Key key : all) for (DataComponentType<?> source : key.sources) by.computeIfAbsent(source, t -> new ArrayList<>()).add(key);
                sayers = by;
                of = all;
            }
            return sayers.getOrDefault(type, List.of());
        }

        /** Never under this key: the custom data is the tag itself, Forge's capability data stands beside the tag, a trade's rule is not the stack's. */
        private static boolean apart(DataComponentType<?> type) {
            var caps = org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS;
            return type == DataComponents.CUSTOM_DATA || type == org.kylebeep.legacyconnector.core.data.CompatComponents.TRADE_RULE || caps.isBound() && type == caps.get();
        }

        private static boolean unsaid(ItemStack stack, DataComponentType<?> type, Optional<?> value) {
            if (type.isTransient() || apart(type)) return false;
            if (value.isEmpty()) return true; // a default of the item taken away
            if (LiveItemTag.says(stack, type)) return false;
            // the glint of an Enchantments list that names none comes from that key
            if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE && Boolean.TRUE.equals(value.get())) {
                CustomData data = stack.get(DataComponents.CUSTOM_DATA);
                if (data != null && data.getUnsafe().get("Enchantments") instanceof ListTag list && !list.isEmpty()) return false;
            }
            for (Key key : sayers(type)) if (key.says(stack, type, value.get())) return false;
            return true;
        }

        private static DataComponentPatch unsaid(ItemStack stack) {
            if (stack.isComponentsPatchEmpty()) return DataComponentPatch.EMPTY;
            DataComponentPatch patch = stack.getComponentsPatch();
            for (var e : patch.entrySet()) if (unsaid(stack, e.getKey(), e.getValue())) return patch.forget(t -> !unsaid(stack, t, patch.get(t)));
            return DataComponentPatch.EMPTY;
        }

        @Override
        boolean present(ItemStack stack) {
            if (stack.isComponentsPatchEmpty()) return false;
            for (var e : stack.getComponentsPatch().entrySet()) if (unsaid(stack, e.getKey(), e.getValue())) return true;
            return false;
        }

        @Override
        Boolean bare(ItemStack stack) {
            return true;
        }

        @Override
        Object[] from(ItemStack stack) {
            return new Object[] {unsaid(stack)};
        }

        @Override
        boolean from(ItemStack stack, Object[] before) {
            return before[0].equals(unsaid(stack));
        }

        @Override
        byte kind() {
            return Tag.TAG_COMPOUND;
        }

        @Override
        Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
            CompoundTag out = copyOf(rest);
            if (org.kylebeep.legacyconnector.core.data.PatchTags.write(unsaid(stack)) instanceof CompoundTag own) for (String key : own.getAllKeys()) out.put(key, own.get(key));
            return nullIfEmpty(out);
        }

        @Override
        Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
            DataComponentPatch read = org.kylebeep.legacyconnector.core.data.PatchTags.read(now), parts = read.forget(UnsaidKey::apart);
            for (var e : unsaid(stack).entrySet()) if (parts.get(e.getKey()) == null) set(stack, e.getKey(), null);
            stack.applyComponents(parts);
            if (!(now instanceof CompoundTag tag)) return null;
            CompoundTag left = tag.copy();
            for (var e : read.entrySet()) {
                ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(e.getKey());
                for (String key : tag.getAllKeys()) {
                    String name = key.startsWith("!") ? key.substring(1) : key;
                    if (id != null && id.equals(ResourceLocation.tryParse(name))) left.remove(key);
                }
            }
            return nullIfEmpty(left);
        }
    }

    /** Whether a write of this key may bring a component that {@code HideFlags} hides. */
    static boolean hideable(Key key) {
        return HIDEABLE.contains(key.name);
    }

    private static final java.util.Set<String> HIDEABLE = java.util.Set.of("Enchantments", "StoredEnchantments", "display", "AttributeModifiers", "CanDestroy", "CanPlaceOn", "Trim");

    // ------------------------------------------------------------------ the table

    static {
        Key instrument = same("instrument", DataComponents.INSTRUMENT, net.minecraft.world.item.Instrument.CODEC,
                stack -> stack.getItem() instanceof net.minecraft.world.item.InstrumentItem);
        for (Key key : new Key[] {
                new DisplayKey(),
                new EnchantmentsKey("Enchantments", DataComponents.ENCHANTMENTS),
                new EnchantmentsKey("StoredEnchantments", DataComponents.STORED_ENCHANTMENTS),
                new ModifiersKey(),
                new BlocksKey("CanDestroy", DataComponents.CAN_BREAK),
                new BlocksKey("CanPlaceOn", DataComponents.CAN_PLACE_ON),
                new BlockEntityKey(),
                new EntityKey(),
                BLOCK_STATE,
                TRIM,
                POTION.key("Potion"), POTION.key("CustomPotionColor"), POTION.key("CustomPotionEffects"),
                WRITTEN_BOOK.key("title"), WRITTEN_BOOK.key("filtered_title"), WRITTEN_BOOK.key("author"), WRITTEN_BOOK.key("generation"), WRITTEN_BOOK.key("resolved"),
                either("pages"), either("filtered_pages"),
                FIREWORKS, EXPLOSION, SKULL_OWNER, CROSSBOW.key("ChargedProjectiles"), CROSSBOW.key("Charged"), BUNDLE, STEW, new DecorationsKey(),
                LODESTONE.key("LodestoneDimension"), LODESTONE.key("LodestonePos"), LODESTONE.key("LodestoneTracked"),
                instrument,
                same("Recipes", DataComponents.RECIPES, ResourceLocation.CODEC.listOf(), stack -> stack.getItem() instanceof net.minecraft.world.item.KnowledgeBookItem),
                same("DebugProperty", DataComponents.DEBUG_STICK_STATE, net.minecraft.world.item.component.DebugStickState.CODEC,
                        stack -> stack.getItem() instanceof net.minecraft.world.item.DebugStickItem),
                HIDE_FLAGS}) KEYS.put(key.name, key);
        KEYS.remove(HIDE_FLAGS.name); // stays the last one
        for (String name : BucketKey.NAMES) KEYS.put(name, new BucketKey(name));
        KEYS.put(UNSAID.name, UNSAID);
        KEYS.put(HIDE_FLAGS.name, HIDE_FLAGS);
        ALL = KEYS.values().toArray(new Key[0]);
    }

    /** A book key that a written book and a book and quill both have. */
    private static Key either(String name) {
        Key written = WRITTEN_BOOK.key(name), quill = WRITABLE_BOOK.key(name);
        return new Key(name, DataComponents.WRITTEN_BOOK_CONTENT, DataComponents.WRITABLE_BOOK_CONTENT) {
            @Override
            boolean on(ItemStack stack) {
                return written.on(stack) || quill.on(stack);
            }

            @Override
            Tag read(ItemStack stack, Tag rest, HolderLookup.Provider provider) {
                return (written.on(stack) ? written : quill).read(stack, rest, provider);
            }

            @Override
            void write(ItemStack stack, Map<String, Tag> custom, Tag now, HolderLookup.Provider provider) {
                (written.on(stack) ? written : quill).write(stack, custom, now, provider);
            }

            @Override
            Tag convert(ItemStack stack, Tag rest, Tag now, HolderLookup.Provider provider) {
                throw new UnsupportedOperationException(); // written as a group
            }
        };
    }
}
