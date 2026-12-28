package org.kylebeep.legacyconnector.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * The enchantment lists of the versions with numeric ids ({@code ench} and {@code StoredEnchantments}: entries {@code {id, lvl}}, 1.4.7 to 1.12.2) and the
 * game's enchantment components. The component is the truth for every enchantment both sides know. What only one side can express stays where it is: an
 * enchantment the old version cannot name stays in the component when a mod writes its list, and an entry the game has no place for (an unknown id, a level
 * above 255, a list written before a world with its enchantment registry exists) stays in the stack's custom data.
 */
public final class EnchantmentLists {
    private EnchantmentLists() {}

    /** The enchantment ids of one old version. */
    public interface Names {
        /** The modern id of a legacy numeric id, or null when nothing has that id. */
        Identifier modern(int id);

        /** The legacy numeric id of a modern enchantment, or -1 when the old version cannot name it. */
        int legacy(Identifier id);

        /** The level the game gets for an entry's {@code lvl}; 0 or less for none. */
        default int level(int lvl) {
            return lvl;
        }
    }

    /** The old versions that are hosted, by the keys their lists are under. */
    private record Version(Names names, Map<String, DataComponentType<ItemEnchantments>> keys) {}

    /** The keys of every numeric-id version's lists. */
    private static final Map<String, DataComponentType<ItemEnchantments>> KEYS = Map.of("ench", net.minecraft.core.component.DataComponents.ENCHANTMENTS,
            "StoredEnchantments", net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);

    private static final List<Version> VERSIONS = new CopyOnWriteArrayList<>();
    /** Whether a list was ever written without a world: until then no stack can have one waiting. */
    private static volatile boolean waiting;

    public static void host(Names names, Map<String, DataComponentType<ItemEnchantments>> keys) {
        VERSIONS.add(new Version(names, keys));
    }

    /**
     * After {@code ItemStack.copy()}: a recipe hands out copies of a result its mod wrote while it loaded, and nothing of the mod need ever look at them. A
     * list that means something else in another hosted version stays for the mod to read.
     */
    public static void copied(ItemStack copy) {
        if (!waiting || copy.isComponentsPatchEmpty()) return;
        CustomData data = copy.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null || !hasList(data) || registry() == null) return;
        for (Version version : VERSIONS) {
            for (var key : version.keys.entrySet()) {
                if (data.tag.get(key.getKey()) instanceof ListTag list && sameForAll(list)) adopt(copy, key.getKey(), key.getValue(), version.names);
            }
            data = copy.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        }
    }

    /** Whether the custom data has a list under a hosted version's key: the cheap question, asked first as every copied stack with custom data gets it. */
    private static boolean hasList(CustomData data) {
        for (Version version : VERSIONS) for (String key : version.keys.keySet()) if (data.contains(key)) return true;
        return false;
    }

    private static boolean sameForAll(ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "id", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) return false;
            Identifier first = VERSIONS.get(0).names.modern(entry.getShortOr("id", (short) 0));
            for (Version version : VERSIONS) if (!Objects.equals(first, version.names.modern(entry.getShortOr("id", (short) 0)))) return false;
        }
        return true;
    }

    /** The enchantment registry of the side this thread runs on, or null: it is data-driven and does not exist before a world or connection. */
    public static Registry<Enchantment> registry() {
        return MigrateContext.registries().lookup(Registries.ENCHANTMENT).orElse(null);
    }

    private static Identifier id(Map.Entry<net.minecraft.core.Holder<Enchantment>, Integer> entry) {
        return entry.getKey().unwrapKey().map(ResourceKey::identifier).orElse(null);
    }

    private static boolean registered(Registry<Enchantment> registry, Identifier id) {
        return registry.get(ResourceKey.create(Registries.ENCHANTMENT, id)).isPresent();
    }

    /** Whether the old version can name this enchantment. */
    public static boolean named(Identifier id, Names names) {
        return id != null && names.legacy(id) >= 0;
    }

    /**
     * Makes the stack's component say what the list says; enchantments the old version cannot name are kept.
     *
     * @return false when there is no enchantment registry yet, so the list has to be kept and written again later
     */
    public static boolean toModern(ListTag list, ItemStack stack, DataComponentType<ItemEnchantments> type, Names names) {
        ItemEnchantments old = stack.getOrDefault(type, ItemEnchantments.EMPTY);
        if (list.isEmpty() && old.isEmpty()) return true;
        Registry<Enchantment> registry = registry();
        if (registry == null && !list.isEmpty()) {
            waiting = true;
            return false;
        }
        var result = new ItemEnchantments.Mutable(old);
        for (var entry : old.entrySet()) {
            Identifier id = id(entry);
            if (named(id, names) && (registry == null || registered(registry, id))) result.set(entry.getKey(), 0);
        }
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "id", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) continue;
            Identifier id = names.modern(entry.getShortOr("id", (short) 0));
            int level = names.level(entry.getShortOr("lvl", (short) 0));
            if (id == null || level <= 0) continue;
            registry.get(ResourceKey.create(Registries.ENCHANTMENT, id)).ifPresent(holder -> result.set(holder, level));
        }
        set(stack, type, result.toImmutable());
        return true;
    }

    private static void set(ItemStack stack, DataComponentType<ItemEnchantments> type, ItemEnchantments value) {
        // an item without the component by default gets rid of it again: an empty one would be a difference to a fresh stack
        if (value.isEmpty() && !stack.getPrototype().has(type)) stack.remove(type);
        else stack.set(type, value);
    }

    /**
     * The list a mod of the old version sees: the component's enchantments it can name, and the entries of {@code existing} the game has no place for.
     * An entry of {@code existing} the component has too keeps its form and its place, with the component's level. Null for no list.
     */
    public static ListTag merge(ItemStack stack, ListTag existing, DataComponentType<ItemEnchantments> type, Names names) {
        ItemEnchantments component = stack.get(type);
        var patch = stack.getComponentsPatch().getPatch(type);
        if ((component == null || component.isEmpty()) && patch == null) return existing;
        boolean removed = component == null && patch != null && patch.isEmpty();
        Map<Integer, Integer> levels = new TreeMap<>();
        if (component != null) {
            for (var entry : component.entrySet()) {
                Identifier id = id(entry);
                int numeric = id == null ? -1 : names.legacy(id);
                if (numeric >= 0 && numeric <= Short.MAX_VALUE) levels.put(numeric, entry.getIntValue());
            }
        }
        ListTag result = new ListTag();
        Set<Integer> emitted = new HashSet<>();
        if (existing != null) {
            Registry<Enchantment> registry = registry();
            Map<Integer, Integer> lastLevels = new HashMap<>();
            for (int i = 0; i < existing.size(); i++) {
                CompoundTag entry = existing.getCompoundOrEmpty(i);
                if (org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "id", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) lastLevels.put((int) entry.getShortOr("id", (short) 0), given(entry, names));
            }
            for (int i = 0; i < existing.size(); i++) {
                CompoundTag entry = existing.getCompoundOrEmpty(i);
                int numeric = entry.getShortOr("id", (short) 0);
                Identifier id = org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "id", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) ? names.modern(numeric) : null;
                Integer level = id == null ? null : levels.get(numeric);
                if (level != null) {
                    CompoundTag copy = entry.copy();
                    if (!level.equals(lastLevels.get(numeric))) copy.putShort("lvl", level.shortValue());
                    result.add(copy);
                    emitted.add(numeric);
                } else if (id == null || !removed && (registry == null || !registered(registry, id))) {
                    result.add(entry.copy());
                }
            }
        }
        for (var level : levels.entrySet()) {
            if (emitted.contains(level.getKey())) continue;
            CompoundTag entry = new CompoundTag();
            entry.putShort("id", level.getKey().shortValue());
            entry.putShort("lvl", level.getValue().shortValue());
            result.add(entry);
        }
        if (!result.isEmpty()) return result;
        return existing != null && existing.isEmpty() ? existing : null;
    }

    /** The level the component gets for an entry ({@code ItemEnchantments} holds 255 at most). */
    private static int given(CompoundTag entry, Names names) {
        return Math.min(names.level(entry.getShortOr("lvl", (short) 0)), 255);
    }

    /** True for an entry the component expresses completely, once it is written there. */
    private static boolean expressed(CompoundTag entry, Registry<Enchantment> registry, Names names) {
        if (entry.size() != 2 || !org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "id", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) || !org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "lvl", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) return false;
        int level = entry.getShortOr("lvl", (short) 0);
        Identifier id = level < 1 || level > 255 ? null : names.modern(entry.getShortOr("id", (short) 0));
        return id != null && registered(registry, id);
    }

    /** What of a list has to stay in the custom data after {@link #toModern}: the entries the component does not express. Null for nothing. */
    public static ListTag unexpressed(ListTag list, Names names) {
        Registry<Enchantment> registry = registry();
        if (list == null || list.isEmpty() || registry == null) return list; // an empty list makes an item glint
        ListTag rest = new ListTag();
        for (int i = 0; i < list.size(); i++) {
            if (!expressed(list.getCompoundOrEmpty(i), registry, names)) rest.add(list.getCompoundOrEmpty(i).copy());
        }
        return rest.isEmpty() ? null : rest;
    }

    /**
     * Writes a list that waits in the custom data (set before a world existed, or by code that knows no components) to the component, and leaves in the
     * custom data only what the component does not express. Does nothing, at the cost of one key lookup, for a stack without such a list.
     */
    public static void adopt(ItemStack stack, String key, DataComponentType<ItemEnchantments> type, Names names) {
        CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(key) || registry() == null) return;
        if (!(data.tag.get(key) instanceof ListTag list) || Objects.equals(unexpressed(list, names), list)) return;
        ListTag all = merge(stack, list, type, names);
        if (!toModern(all == null ? new ListTag() : all, stack, type, names)) return;
        store(stack, key, unexpressed(all, names));
    }

    /**
     * Takes the lists of a version that wait for a world out of the stack's custom data and returns what their components will say, by name. An entry no
     * component expresses stays. Empty once there is a registry: the lists have been written to the components then.
     */
    public static Map<DataComponentType<ItemEnchantments>, Map<Identifier, Integer>> takeWaiting(ItemStack stack, Names names) {
        Map<DataComponentType<ItemEnchantments>, Map<Identifier, Integer>> out = new java.util.LinkedHashMap<>();
        if (registry() != null) return out;
        for (var key : KEYS.entrySet()) {
            CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (data == null || !(data.tag.get(key.getKey()) instanceof ListTag list)) continue;
            Map<Identifier, Integer> levels = new java.util.LinkedHashMap<>();
            ListTag rest = new ListTag();
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompoundOrEmpty(i);
                Identifier id = org.kylebeep.legacyconnector.core.OldNbt.contains(entry, "id", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) ? names.modern(entry.getShortOr("id", (short) 0)) : null;
                int level = given(entry, names);
                if (id != null && level > 0) levels.put(id, level);
                if (id == null || level <= 0 || entry.size() != 2 || entry.getShortOr("lvl", (short) 0) > 255) rest.add(entry.copy());
            }
            if (levels.isEmpty()) continue;
            out.put(key.getValue(), levels);
            store(stack, key.getKey(), rest.isEmpty() ? null : rest);
        }
        return out;
    }

    /** Puts the list in the stack's custom data (null takes the key away, and the custom data with it when nothing else is in it). */
    public static void store(ItemStack stack, String key, ListTag list) {
        CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        if (Objects.equals(tag.get(key), list)) return;
        if (list == null) tag.remove(key);
        else tag.put(key, list);
        if (tag.isEmpty()) stack.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        else stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
