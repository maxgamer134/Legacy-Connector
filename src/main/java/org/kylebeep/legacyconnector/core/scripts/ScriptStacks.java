package org.kylebeep.legacyconnector.core.scripts;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Legacy script stacks and liquids in modern form, through the layer's own conversions: an item with a legacy data tag is built as the
 * legacy stack of its version and converted the way the layer converts every legacy stack (1.12.2: {@code Stacks1122.toModern}, display
 * names, lore, enchantments, potions, books; 1.7.10: the stack's own modern form, its tag as custom data, plus names, lore and
 * enchantments). Used by the script recipe JSON ({@link ScriptRecipeJson#game}).
 */
public final class ScriptStacks {
    private ScriptStacks() {}

    /** The vanilla enchantments' legacy numeric ids (the same in 1.7.10 and 1.12.2) and their modern names. */
    public static final Map<Integer, String> VANILLA_ENCHANTMENTS = Map.ofEntries(
            Map.entry(0, "protection"), Map.entry(1, "fire_protection"), Map.entry(2, "feather_falling"), Map.entry(3, "blast_protection"),
            Map.entry(4, "projectile_protection"), Map.entry(5, "respiration"), Map.entry(6, "aqua_affinity"), Map.entry(7, "thorns"),
            Map.entry(8, "depth_strider"), Map.entry(9, "frost_walker"), Map.entry(10, "binding_curse"), Map.entry(16, "sharpness"),
            Map.entry(17, "smite"), Map.entry(18, "bane_of_arthropods"), Map.entry(19, "knockback"), Map.entry(20, "fire_aspect"),
            Map.entry(21, "looting"), Map.entry(22, "sweeping_edge"), Map.entry(32, "efficiency"), Map.entry(33, "silk_touch"),
            Map.entry(34, "unbreaking"), Map.entry(35, "fortune"), Map.entry(48, "power"), Map.entry(49, "punch"), Map.entry(50, "flame"),
            Map.entry(51, "infinity"), Map.entry(61, "luck_of_the_sea"), Map.entry(62, "lure"), Map.entry(70, "mending"),
            Map.entry(71, "vanishing_curse"));

    /** The registries of the data load scripts run in (enchantments are data driven), when the script host knows them. */
    private static volatile RegistryAccess scriptRegistries;

    /** Set by a script host before its scripts run: the registries of that data load (before a server exists on the first load). */
    public static void registries(RegistryAccess access) {
        scriptRegistries = access;
    }

    /** The legacy data tag (maps, lists, strings, numbers, booleans) as NBT; whole numbers become ints, as legacy tags held them. */
    public static Tag toNbt(Object v) {
        if (v instanceof Map<?, ?> m) {
            CompoundTag t = new CompoundTag();
            for (var e : m.entrySet()) {
                Tag x = toNbt(e.getValue());
                if (x != null) t.put(String.valueOf(e.getKey()), x);
            }
            return t;
        }
        if (v instanceof List<?> l) {
            ListTag t = new ListTag();
            for (Object o : l) {
                Tag x = toNbt(o);
                if (x != null && (t.isEmpty() || org.kylebeep.legacyconnector.core.OldNbt.elementType(t) == x.getId())) t.add(x);
            }
            return t;
        }
        if (v instanceof String s) return StringTag.valueOf(s);
        if (v instanceof Boolean b) return ByteTag.valueOf(b);
        if (v instanceof Byte b) return ByteTag.valueOf(b);
        if (v instanceof Short s) return ShortTag.valueOf(s);
        if (v instanceof Integer i) return IntTag.valueOf(i);
        if (v instanceof Long l) return l == (int) (long) l ? IntTag.valueOf((int) (long) l) : LongTag.valueOf(l);
        if (v instanceof Float f) return FloatTag.valueOf(f);
        if (v instanceof Number n) {
            double d = n.doubleValue();
            if (d == Math.rint(d) && d >= Integer.MIN_VALUE && d <= Integer.MAX_VALUE) return IntTag.valueOf((int) d);
            return DoubleTag.valueOf(d);
        }
        return v == null ? null : StringTag.valueOf(String.valueOf(v));
    }

    /**
     * NBT as the values of a legacy data tag (the reverse of {@link #toNbt}): compounds as maps in key order, lists and arrays as lists,
     * numbers as their Java type, strings.
     */
    public static Object fromNbt(Tag t) {
        if (t instanceof CompoundTag c) {
            Map<String, Object> out = new java.util.LinkedHashMap<>();
            for (String key : c.keySet()) out.put(key, fromNbt(c.get(key)));
            return out;
        }
        if (t instanceof net.minecraft.nbt.CollectionTag<?> l) {
            List<Object> out = new java.util.ArrayList<>();
            for (Tag x : l) out.add(fromNbt(x));
            return out;
        }
        if (t instanceof StringTag s) return org.kylebeep.legacyconnector.core.OldNbt.string(s);
        if (t instanceof ByteTag b) return b.getAsByte();
        if (t instanceof ShortTag s) return s.getAsShort();
        if (t instanceof IntTag i) return i.getAsInt();
        if (t instanceof LongTag l) return l.getAsLong();
        if (t instanceof FloatTag f) return f.getAsFloat();
        if (t instanceof DoubleTag d) return d.getAsDouble();
        return null;
    }

    /** A modern stack as a legacy script saw it: the name its version spells, metadata, count and data tag (null: none). */
    public record LegacyStack(String name, int meta, int count, Map<String, Object> tag) {}

    /**
     * {@code stack} as a script of {@code version} saw it: a legacy mod's or the game's item through the layer's legacy stack of that version
     * (name, metadata and tag as legacy code reads them), any other item by its modern id, its damage and its custom data.
     */
    @SuppressWarnings("unchecked")
    public static LegacyStack legacy(String version, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        try {
            if (version.startsWith("1.12")) {
                var l = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
                if (l != null && !l.isEmpty()) {
                    var name = legacyconnector.v1_12_2.net.minecraft.item.Item.REGISTRY.getNameForObject(l.getItem());
                    if (name != null) {
                        var tag = l.getTagCompound();
                        return new LegacyStack(name.toString(), l.mcc$rawDamage(), stack.getCount(),
                                tag == null ? null : (Map<String, Object>) fromNbt(tag.mcc$modern()));
                    }
                }
            } else if (version.startsWith("1.7")) {
                var l = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
                if (l != null && l.getItem() != null) {
                    String name = legacyconnector.v1_7_10.net.minecraft.item.Item.itemRegistry.getNameForObject(l.getItem());
                    if (name != null) {
                        var tag = l.getTagCompound();
                        return new LegacyStack(name, l.getItemDamage(), stack.getCount(),
                                tag == null ? null : (Map<String, Object>) fromNbt(tag.mcc$modern()));
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // no legacy view of that version: the modern item below
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return new LegacyStack(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.isDamageableItem() ? stack.getDamageValue() : 0,
                stack.getCount(), data == null ? null : (Map<String, Object>) fromNbt(data.copyTag()));
    }

    /** The modern stack a script item with that legacy tag is, or null when there is no such item. */
    public static ItemStack stack(String version, String name, int meta, Map<String, Object> tag) {
        String full = name.indexOf(':') < 0 ? "minecraft:" + name : name;
        int m = Math.max(0, meta);
        CompoundTag nbt = tag == null ? new CompoundTag() : (CompoundTag) toNbt(tag);
        ItemStack out = null;
        try {
            if (version.startsWith("1.7")) {
                var item = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.byName(full);
                if (item != null) {
                    var legacy = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, m);
                    legacy.setTagCompound(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(nbt.copy()));
                    out = legacy.mcc$modern().copy();
                    vanillaParts(nbt, out);
                }
            } else if (version.startsWith("1.12")) {
                var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId(full);
                if (item != null) {
                    var legacy = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, 1, m);
                    legacy.setTagCompound(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(nbt.copy()));
                    out = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(legacy);
                    // what the conversion left in the custom data (enchantments when no 1.12.2 mod filled the legacy registry)
                    if (out != null && !out.isEmpty()) vanillaParts(nbt, out);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            out = null; // not a legacy item of that version: the modern registry below
        }
        if (out == null || out.isEmpty() || out.is(Items.BARRIER)) {
            String id = ItemLookup.modernId(name, meta, version);
            Identifier key = id == null ? null : Identifier.tryParse(id);
            Item item = key == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(key);
            if (item == Items.AIR) return null;
            out = new ItemStack(item);
            if (!nbt.isEmpty()) out.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
            vanillaParts(nbt, out);
        }
        return out;
    }

    /** Names, lore and enchantments the legacy tag held, as their components (both legacy versions use the same tag layout for them). */
    private static void vanillaParts(CompoundTag nbt, ItemStack out) {
        if (!set(out, DataComponents.CUSTOM_NAME) && !set(out, DataComponents.LORE))
            org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.displayToModern(nbt, out);
        try {
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(nbt, "ench", Tag.TAG_LIST) && !set(out, DataComponents.ENCHANTMENTS)
                    || org.kylebeep.legacyconnector.core.OldNbt.contains(nbt, "StoredEnchantments", Tag.TAG_LIST) && !set(out, DataComponents.STORED_ENCHANTMENTS))
                org.kylebeep.legacyconnector.v1_12_2.bridge.StoredEnchantments1122.anyToModern(nbt, out);
        } catch (RuntimeException | LinkageError e) {
            // no legacy enchantment registry of that version (no such mods loaded): the vanilla ids below
        }
        vanillaEnchantments(nbt, out, "ench", DataComponents.ENCHANTMENTS);
        vanillaEnchantments(nbt, out, "StoredEnchantments", DataComponents.STORED_ENCHANTMENTS);
    }

    /**
     * A legacy enchantment list no registry could convert yet (scripts run before the world's data-driven registries exist), written as the
     * component by name: the recipe is read later, with the world's registries. Only lists of vanilla ids, all of them known.
     */
    private static boolean enchantmentsByName(CompoundTag data, String key, DataComponentType<?> type, JsonObject result, JsonObject match) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(data, key, Tag.TAG_LIST)) return false;
        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(data, key, Tag.TAG_COMPOUND);
        JsonObject levels = new JsonObject();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompoundOrEmpty(i);
            String name = org.kylebeep.legacyconnector.core.OldNbt.contains(e, "id", Tag.TAG_STRING) ? e.getStringOr("id", "") : VANILLA_ENCHANTMENTS.get((int) e.getShortOr("id", (short) 0));
            if (name == null) return false;
            String id = name.indexOf(':') < 0 ? "minecraft:" + name : name;
            if (!id.startsWith("minecraft:") || !VANILLA_ENCHANTMENTS.containsValue(id.substring("minecraft:".length()))) return false;
            int level = e.getShortOr("lvl", (short) 0);
            if (level > 0) levels.addProperty(id, level);
        }
        if (levels.isEmpty()) return false;
        JsonObject component = new JsonObject();
        component.add("levels", levels);
        String typeId = String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type));
        result.add(typeId, component);
        match.add(typeId, component.deepCopy());
        // the result keeps its custom data whole, as a converted stack does (legacy code reads the tag); only the match drops the list
        return true;
    }

    /**
     * A legacy enchantment list the layer's conversion left alone (its legacy registry is empty when no mod of that version is loaded):
     * the vanilla ids by their fixed numbers, through this data load's enchantment registry. Only when every entry is known, so a list
     * is never half converted; otherwise it stays in the custom data.
     */
    private static void vanillaEnchantments(CompoundTag nbt, ItemStack out, String key, DataComponentType<net.minecraft.world.item.enchantment.ItemEnchantments> type) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(nbt, key, Tag.TAG_LIST)) return;
        // a conversion that ran may still have written an empty list (its legacy registry knew none of the ids)
        var current = out.get(type);
        if (current != null && !current.isEmpty()) return;
        var registry = access().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT).orElse(null);
        if (registry == null) return;
        ListTag list = org.kylebeep.legacyconnector.core.OldNbt.list(nbt, key, Tag.TAG_COMPOUND);
        var result = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompoundOrEmpty(i);
            String name = org.kylebeep.legacyconnector.core.OldNbt.contains(e, "id", Tag.TAG_STRING) ? e.getStringOr("id", "") : VANILLA_ENCHANTMENTS.get((int) e.getShortOr("id", (short) 0));
            Identifier id = name == null ? null : Identifier.tryParse(name.indexOf(':') < 0 ? "minecraft:" + name : name);
            var holder = id == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<net.minecraft.world.item.enchantment.Enchantment>>empty()
                    : registry.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id));
            if (holder.isEmpty()) return;
            int level = e.getShortOr("lvl", (short) 0);
            if (level > 0) result.set(holder.get(), level);
        }
        out.set(type, result.toImmutable());
    }

    /**
     * True when the stack sets that component itself (its patch): every item has an empty lore and empty enchantments by default, so
     * {@code has} cannot tell whether the tag's names or enchantments were converted.
     */
    static boolean set(ItemStack stack, DataComponentType<?> type) {
        var value = stack.getComponentsPatch().getPatch(type);
        return value != null && value.isPresent();
    }

    /** What a script item with that legacy tag becomes as a recipe result and as an ingredient, or null. */
    public static ScriptRecipeJson.TagForm tagged(String version, String name, int meta, Map<String, Object> tag) {
        // the legacy enchantment conversion reads the layer's current registries: the same ones this writes with
        try {
            org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.remember(access());
        } catch (RuntimeException | LinkageError ignored) {
            // no layer context (tests without the 1.20.1 runtime)
        }
        ItemStack stack = stack(version, name, meta, tag);
        if (stack == null) return null;
        DynamicOps<JsonElement> ops = ops();
        JsonObject result = new JsonObject();
        JsonObject match = new JsonObject();
        CompoundTag data = null;
        for (var entry : stack.getComponentsPatch().entrySet()) {
            DataComponentType<?> type = entry.getKey();
            Identifier typeId = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (typeId == null) continue;
            if (entry.getValue().isEmpty()) {
                result.add("!" + typeId, new JsonObject());
                continue;
            }
            JsonElement value = encode(ops, type, entry.getValue().get());
            if (value == null) continue; // a component no codec can write here: the stack keeps it, a recipe cannot name it
            result.add(typeId.toString(), value);
            if (type == DataComponents.CUSTOM_DATA) data = ((CustomData) entry.getValue().get()).copyTag();
            else if (type != DataComponents.DAMAGE) match.add(typeId.toString(), value);
        }
        if (data != null) {
            // what became components above is matched as those components; the rest of the tag must be in the ingredient's custom data
            if (set(stack, DataComponents.CUSTOM_NAME) || set(stack, DataComponents.LORE)) {
                CompoundTag display = data.getCompoundOrEmpty("display").copy();
                if (set(stack, DataComponents.CUSTOM_NAME)) display.remove("Name");
                if (set(stack, DataComponents.LORE)) display.remove("Lore");
                if (display.isEmpty()) data.remove("display");
                else data.put("display", display);
            }
            if (set(stack, DataComponents.ENCHANTMENTS)) data.remove("ench");
            else if (enchantmentsByName(data, "ench", DataComponents.ENCHANTMENTS, result, match)) data.remove("ench");
            if (set(stack, DataComponents.STORED_ENCHANTMENTS)) data.remove("StoredEnchantments");
            else if (enchantmentsByName(data, "StoredEnchantments", DataComponents.STORED_ENCHANTMENTS, result, match)) data.remove("StoredEnchantments");
        }
        String partial = data == null || data.isEmpty() ? null : data.toString();
        return new ScriptRecipeJson.TagForm(result, match, partial);
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonElement encode(DynamicOps<JsonElement> ops, DataComponentType<T> type, Object value) {
        if (type.codec() == null) return null;
        try {
            return type.codec().encodeStart(ops, (T) value).result().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** JSON ops with the running server's registries (enchantments are data driven), or the built-in ones before a server exists. */
    private static DynamicOps<JsonElement> ops() {
        return RegistryOps.create(JsonOps.INSTANCE, access());
    }

    /**
     * The registries stacks are built and written with: the running server's, else the data load's the script host named, else the built-in
     * ones. One access for both, since a data-driven holder (an enchantment) only encodes in the registries it came from.
     */
    private static RegistryAccess access() {
        try {
            var server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) return server.registryAccess();
        } catch (RuntimeException | LinkageError ignored) {
            // no server
        }
        RegistryAccess access = scriptRegistries;
        return access != null ? access : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    /** The modern fluid id of a legacy liquid name (the legacy fluid registry of the version, then modern ids), or null. */
    public static String fluid(String version, String liquid) {
        if (liquid == null || liquid.isEmpty()) return null;
        Fluid f = null;
        try {
            if (version.startsWith("1.7")) {
                var legacy = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getFluid(liquid);
                if (legacy != null) f = org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge.modernOf(legacy);
            } else if (version.startsWith("1.12")) {
                var legacy = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluid(liquid);
                if (legacy != null) f = org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.modernOf(legacy);
            }
        } catch (RuntimeException | LinkageError e) {
            f = null;
        }
        if (f == null || f == Fluids.EMPTY) {
            Identifier id = Identifier.tryParse(liquid.indexOf(':') < 0 ? "minecraft:" + liquid.toLowerCase(Locale.ROOT) : liquid);
            if (id != null && BuiltInRegistries.FLUID.containsKey(id)) f = BuiltInRegistries.FLUID.getValue(id);
        }
        if (f == null || f == Fluids.EMPTY) return null;
        return BuiltInRegistries.FLUID.getKey(f).toString();
    }

    /** {@link #fluid(String, String)} for a 1.7.10 or modern name. */
    public static String fluid(String liquid) {
        return fluid("1.7.10", liquid);
    }

    static {
        // the closed world's registries
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            scriptRegistries = null;
        });
    }
}
