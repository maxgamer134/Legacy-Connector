package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.EnchantmentIds;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.12.2 mod enchantments -> data-driven modern enchantments. 1.21 enchantments live in a data pack registry, so each mod enchantment is
 * written as an enchantment file of its modern id (its weight, levels, costs, slots and translation key from the legacy object), the items
 * it applies to as an item tag (the legacy {@code canApply} over every item; the enchanting table's items as {@code primary_items} when
 * {@code canApplyAtEnchantingTable} answers differently), and it joins the enchanting-table, loot and treasure tags as
 * the legacy flags say. That gives the enchantment its enchanted books (creative tab, loot, villagers) and lets it be put on items; the
 * legacy code reads its level back through {@code EnchantmentHelper}.
 */
public final class Enchantments1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Enchantments1122");

    private Enchantments1122() {}

    private static volatile EnchantmentIds.Ids ids = EnchantmentIds.Ids.NONE;
    private static volatile int named;
    private static boolean naming;

    /** The game's enchantments since 1.13, and those with another name today. */
    private static final Set<String> LATER = Set.of("sweeping_edge", "impaling", "riptide", "loyalty", "channeling", "multishot", "piercing", "quick_charge",
            "soul_speed", "swift_sneak", "density", "breach", "wind_burst");

    /**
     * Whether a name is one of the game's own enchantments. A mod's registered as {@code new ResourceLocation("tb.tainted")} is in the game's namespace too
     * (Thaumic Bases' three are): {@code minecraft:} alone does not tell.
     */
    static boolean ofGame(String namespace, String path) {
        return "minecraft".equals(namespace) && (Registries1122.ENCHANTMENTS.mcc$gameHas(path) || LATER.contains(path));
    }

    /**
     * The modern id of a legacy enchantment's registry name. The mod chose that name as an id, so it stays; only where it is a translation key
     * ({@code setRegistryName(modid, getName())}: {@code enchantment.as.nightvision}) the enchantment is named by {@link EnchantmentIds}.
     */
    public static ResourceLocation modernId(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        ResourceLocation former = formerId(name);
        if (former == null || "minecraft".equals(former.getNamespace())) return former;
        ResourceLocation id = ids.now().get(former);
        if (id == null && Registries1122.ENCHANTMENTS.containsKey(name) && named != Registries1122.ENCHANTMENTS.getValues().size()) id = name(false).now().get(former);
        return id == null ? former : id;
    }

    /** The enchantments by today's id and the ids by enchantment, as long as the registry and the given ids are the same. */
    private record Index(java.util.List<Enchantment> registered, EnchantmentIds.Ids ids, Map<ResourceLocation, Enchantment> byId, Map<Enchantment, ResourceLocation> idOf) {}

    private static volatile Index index;

    /**
     * Asked for every enchantment of every stack that comes over from the game (a recipe viewer makes tens of thousands of them for the anvil), so neither
     * the names are translated nor the enchantments searched each time.
     */
    private static Index index() {
        Enchantment.getEnchantmentByID(0); // the game's register when their holder class loads
        Index known = index;
        // the registry gives the same list until something changes in it
        var registered = Registries1122.ENCHANTMENTS.getValues();
        if (known != null && known.registered == registered && known.ids == ids) return known;
        Map<ResourceLocation, Enchantment> byId = new java.util.HashMap<>();
        Map<Enchantment, ResourceLocation> idOf = new java.util.IdentityHashMap<>();
        for (boolean again = true; again;) {
            EnchantmentIds.Ids before = ids;
            byId.clear();
            idOf.clear();
            for (Enchantment e : registered) {
                ResourceLocation id = todaysId(e);
                if (id == null) continue;
                byId.putIfAbsent(id, e);
                idOf.put(e, id);
            }
            known = new Index(registered, before, byId, idOf);
            again = before != ids; // asking gave the mods' enchantments their ids
        }
        return index = known;
    }

    private static ResourceLocation todaysId(Enchantment enchantment) {
        var name = enchantment == null ? null : enchantment.getRegistryName();
        if (name == null) return null;
        if ("minecraft".equals(name.getNamespace()) && "sweeping".equals(name.getPath())) return ResourceLocation.withDefaultNamespace("sweeping_edge");
        return modernId(name);
    }

    /** The id the game has a legacy enchantment under, or null. */
    static ResourceLocation idOf(Enchantment enchantment) {
        if (enchantment == null) return null;
        ResourceLocation id = index().idOf.get(enchantment);
        return id != null ? id : todaysId(enchantment); // one that is not registered
    }

    /** The legacy enchantment the game has under this id, or had under it earlier; null for none. */
    static Enchantment byId(ResourceLocation id) {
        if (id == null) return null;
        Index index = index();
        return index.byId.get(index.ids.current(id));
    }

    /** The ids of every mod enchantment there is now, with those they had. */
    public static EnchantmentIds.Ids ids() {
        return name(true);
    }

    /** The id earlier builds gave: the registry name as it is. */
    private static ResourceLocation formerId(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        return name == null ? null : ResourceLocation.tryBuild(UnitIds1122.modernModId(name.getNamespace()), Ids.normalizePath(name.getPath()));
    }

    private static synchronized EnchantmentIds.Ids name(boolean anew) {
        var all = Registries1122.ENCHANTMENTS.getValues();
        if (naming || !anew && named == all.size()) return ids;
        naming = true;
        try {
            Map<ResourceLocation, EnchantmentIds.Unnamed> unnamed = new TreeMap<>();
            for (Enchantment e : all) {
                var name = e == null ? null : e.getRegistryName();
                ResourceLocation former = formerId(name);
                if (former == null || "minecraft".equals(former.getNamespace()) || unnamed.containsKey(former)) continue;
                String key = null;
                Map<String, String> english = Map.of();
                if (name.getPath().indexOf('.') >= 0) {
                    key = safe(e::getName, name.getPath());
                    if (key.endsWith(".null")) key = name.getPath(); // it was given no name
                    english = EnchantmentIds.english(org.kylebeep.legacyconnector.core.LegacyMods.byLegacyId(name.getNamespace(), "1.12.2"));
                }
                unnamed.put(former, new EnchantmentIds.Unnamed(former, name.getNamespace(), key, e.getClass().getSimpleName(), english));
            }
            ids = EnchantmentIds.assign(unnamed.values());
            named = all.size();
            return ids;
        } finally {
            naming = false;
        }
    }

    /** The mods' enchantments that called themselves treasure at registration: the table's tag was written without them. */
    private static final java.util.Set<net.minecraft.resources.ResourceLocation> TREASURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Whether the enchantment is a 1.12.2 mod's and says of its being a treasure something else now than at registration. */
    private static boolean treasureChanged(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder) {
        var id = holder.unwrapKey().map(net.minecraft.resources.ResourceKey::location).orElse(null);
        if (id == null || ofGame(id.getNamespace(), id.getPath())) return false;
        Enchantment e = org.kylebeep.legacyconnector.v1_12_2.adapter.ItemCallbacks1122.legacyEnchantment(holder);
        if (e == null) return false;
        boolean then = TREASURES.contains(id);
        return safe(e::isTreasureEnchantment, then) != then;
    }

    /**
     * What an enchanting table offers, {@code offered} being the tag's: 1.12.2's table asked every enchantment at each use whether it is a treasure and
     * left those out. Only an answer that changed since the tag was written counts, so what a data pack did to the tag stays.
     */
    public static java.util.List<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> atTable(
            java.util.List<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> offered,
            net.minecraft.core.Registry<net.minecraft.world.item.enchantment.Enchantment> registry) {
        var now = new java.util.ArrayList<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>>(offered.size());
        for (var holder : offered) {
            var id = holder.unwrapKey().map(net.minecraft.resources.ResourceKey::location).orElse(null);
            if (id == null || TREASURES.contains(id) || !treasureChanged(holder)) now.add(holder);
        }
        for (var id : TREASURES) {
            var holder = registry.getHolder(id).orElse(null);
            if (holder != null && !now.contains(holder) && treasureChanged(holder)) now.add(holder);
        }
        return now;
    }

    /** The level a mod's enchantment gets at a table of that power on the item, asked now; 0 for none, {@code LiveEnchantments.NOT_ASKED} when it is no 1.12.2 mod's. */
    public static int tableLevel(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder, int power, net.minecraft.world.item.ItemStack stack,
            boolean book) {
        var key = holder.unwrapKey().orElse(null);
        if (key == null || ofGame(key.location().getNamespace(), key.location().getPath())) return org.kylebeep.legacyconnector.core.LiveEnchantments.NOT_ASKED;
        Enchantment e = org.kylebeep.legacyconnector.v1_12_2.adapter.ItemCallbacks1122.legacyEnchantment(holder);
        if (e == null) return org.kylebeep.legacyconnector.core.LiveEnchantments.NOT_ASKED;
        try {
            if (!e.canApplyAtEnchantingTable(Stacks1122.fromModern(stack)) && !(book && e.isAllowedOnBooks())) return 0;
            return org.kylebeep.legacyconnector.core.LiveEnchantments.level(power, e.getMinLevel(), e.getMaxLevel(), e::getMinEnchantability, e::getMaxEnchantability);
        } catch (RuntimeException | LinkageError ex) {
            failed(key.location().toString(), ex);
            return org.kylebeep.legacyconnector.core.LiveEnchantments.NOT_ASKED;
        }
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        name(true);
        Map<String, Set<String>> tags = new TreeMap<>();
        int n = 0;
        for (Enchantment enchantment : Registries1122.ENCHANTMENTS.getValues()) {
            var name = enchantment == null ? null : enchantment.getRegistryName();
            if (name == null || ofGame(name.getNamespace(), name.getPath())) continue;
            ResourceLocation id = modernId(name);
            if (id == null) continue;
            try {
                String itemsTag = id.getNamespace() + ":enchantable/" + id.getPath();
                Set<String> table = items(enchantment::canApplyAtEnchantingTable);
                Set<String> items = items(enchantment::canApply);
                items.addAll(table); // 1.21.1 enchants no item outside supported_items, 1.12 asked the table's rule alone
                put(out, "data/" + id.getNamespace() + "/tags/item/enchantable/" + id.getPath() + ".json", itemTag(items));
                JsonObject definition = json(enchantment, "#" + itemsTag);
                if (!table.equals(items)) {
                    String tableTag = id.getNamespace() + ":enchantable/table/" + id.getPath();
                    put(out, "data/" + id.getNamespace() + "/tags/item/enchantable/table/" + id.getPath() + ".json", itemTag(table));
                    definition.addProperty("primary_items", "#" + tableTag);
                }
                org.kylebeep.legacyconnector.core.data.CompatEnchantments.writeExclusive(definition, excluded(enchantment));
                boolean books = safe(enchantment::isAllowedOnBooks, true);
                if (!books) org.kylebeep.legacyconnector.core.data.CompatEnchantments.writeNotOnBooks(definition);
                put(out, "data/" + id.getNamespace() + "/enchantment/" + id.getPath() + ".json", definition);
                String key = id.toString();
                boolean treasure = safe(enchantment::isTreasureEnchantment, false);
                if (treasure) TREASURES.add(id);
                else TREASURES.remove(id);
                if (treasure) tags.computeIfAbsent("treasure", k -> new LinkedHashSet<>()).add(key);
                else if (books || !table.isEmpty()) tags.computeIfAbsent("in_enchanting_table", k -> new LinkedHashSet<>()).add(key);
                if (books) {
                    tags.computeIfAbsent("on_random_loot", k -> new LinkedHashSet<>()).add(key);
                    tags.computeIfAbsent("tradeable", k -> new LinkedHashSet<>()).add(key);
                }
                if (safe(enchantment::isCurse, false)) tags.computeIfAbsent("curse", k -> new LinkedHashSet<>()).add(key);
                n++;
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                LOG.warn("Could not generate the enchantment {}: {}", name, e.toString());
            }
        }
        for (var e : tags.entrySet()) {
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            JsonArray values = new JsonArray();
            for (String v : e.getValue()) values.add(v);
            tag.add("values", values);
            put(out, "data/minecraft/tags/enchantment/" + e.getKey() + ".json", tag);
        }
        if (n > 0) LOG.info("1.12.2: generated {} mod enchantment(s)", n);
    }

    /** The modern ids of the registered enchantments (vanilla's and mods') that may not be on one item with this one. */
    private static Set<String> excluded(Enchantment enchantment) {
        Set<String> out = new java.util.TreeSet<>();
        Enchantment.getEnchantmentByLocation("minecraft:sharpness"); // vanilla's register when their holder class loads
        for (Enchantment other : Registries1122.ENCHANTMENTS.getValues()) {
            if (other == null || other == enchantment || other.getRegistryName() == null || safe(() -> enchantment.isCompatibleWith(other), true)) continue;
            ResourceLocation id = modernId(other.getRegistryName());
            if (id == null) continue;
            out.add(id.toString().equals("minecraft:sweeping") ? "minecraft:sweeping_edge" : id.toString());
        }
        return out;
    }

    private static JsonObject json(Enchantment enchantment, String itemsTag) {
        JsonObject o = new JsonObject();
        JsonObject description = new JsonObject();
        String key = safe(enchantment::getName, null);
        description.addProperty("translate", key != null ? key : "enchantment." + enchantment.getRegistryName().getPath());
        o.add("description", description);
        o.addProperty("supported_items", itemsTag);
        var rarity = enchantment.getRarity();
        o.addProperty("weight", Math.max(1, Math.min(1024, rarity == null ? 1 : rarity.getWeight())));
        int max = Math.max(1, Math.min(255, safe(enchantment::getMaxLevel, 1)));
        o.addProperty("max_level", max);
        o.add("min_cost", cost(enchantment, true));
        o.add("max_cost", cost(enchantment, false));
        o.addProperty("anvil_cost", rarity == null || rarity.ordinal() > legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.Rarity.VERY_RARE.ordinal() ? 4 : switch (rarity) {
            case COMMON -> 1;
            case UNCOMMON -> 2;
            case RARE -> 4;
            case VERY_RARE -> 8;
        });
        JsonArray slots = new JsonArray();
        EntityEquipmentSlot[] legacySlots = enchantment.mcc$slots();
        Set<String> names = new LinkedHashSet<>();
        if (legacySlots != null) for (EntityEquipmentSlot slot : legacySlots) if (slot != null) names.add(slot.getName());
        if (names.isEmpty()) names.add("any");
        for (String s : names) slots.add(s);
        o.add("slots", slots);
        org.kylebeep.legacyconnector.core.data.CompatEnchantments.writeMinLevel(o, safe(enchantment::getMinLevel, 1), max);
        return o;
    }

    /** A legacy cost curve as the modern linear one: the cost at level 1 and the step from level 1 to 2. */
    private static JsonObject cost(Enchantment enchantment, boolean min) {
        int one = safeCost(enchantment, min, 1);
        int two = safeCost(enchantment, min, 2);
        JsonObject o = new JsonObject();
        o.addProperty("base", one);
        o.addProperty("per_level_above_first", two - one);
        return o;
    }

    /**
     * What an item needs at least, or at most, for the level. The old game asked when an enchanting table chose, the layer when it writes the data: a method
     * that never returns (a script's enchantment whose minimum asks for the maximum, which asks for the minimum) may not end the start. Without an answer
     * it is what the original's base class says: 1 + 10 * level, and 5 more at most.
     */
    static int safeCost(Enchantment enchantment, boolean min, int level) {
        try {
            return min ? enchantment.getMinEnchantability(level) : enchantment.getMaxEnchantability(level);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            return 1 + 10 * level + (min ? 0 : 5);
        }
    }

    private static JsonObject itemTag(Set<String> items) {
        JsonObject tag = new JsonObject();
        JsonArray values = new JsonArray();
        for (String item : items) values.add(item);
        tag.add("values", values);
        return tag;
    }

    /** The modern ids of every item whose stack passes one of the enchantment's rules (each subtype item of a legacy item with subtypes). */
    private static Set<String> items(java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> rule) {
        Set<String> out = new java.util.TreeSet<>();
        for (Item item : Registries1122.ITEMS.getValues()) {
            if (item == null) continue;
            boolean applies;
            try {
                applies = rule.test(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item));
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                applies = false;
            }
            if (!applies) continue;
            var variants = ItemBridge1122.variants(item);
            if (variants != null && !variants.isEmpty()) {
                for (var modern : variants.values()) add(out, modern);
            } else if (item.mcc$modern instanceof net.minecraft.world.item.Item modern) {
                add(out, modern);
            }
        }
        return out;
    }

    private static void add(Set<String> out, net.minecraft.world.item.Item modern) {
        if (modern == null || modern == net.minecraft.world.item.Items.AIR) return;
        var key = BuiltInRegistries.ITEM.getKey(modern);
        if (key != null) out.add(key.toString());
    }

    private static <T> T safe(Supplier<T> s, T fallback) {
        try {
            T v = s.get();
            return v != null ? v : fallback;
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            return fallback;
        }
    }

    /**
     * The extra melee damage of the weapon's mod enchantments against the target ({@code Enchantment.calcDamageByCreature}): 1.12 added it to a player's
     * and a mob's own hit, not to projectiles. Vanilla's enchantments are left out, 1.21.1 adds theirs from their data.
     */
    public static float meleeBonus(net.minecraft.world.item.ItemStack tool, net.minecraft.world.entity.Entity target) {
        float bonus = 0.0F;
        legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute kind = null;
        for (var e : tool.getTagEnchantments().entrySet()) {
            var key = e.getKey().unwrapKey().orElse(null);
            if (key == null || ofGame(key.location().getNamespace(), key.location().getPath())) continue;
            try {
                Enchantment legacy = org.kylebeep.legacyconnector.v1_12_2.adapter.ItemCallbacks1122.legacyEnchantment(e.getKey());
                if (legacy == null) continue;
                if (kind == null) {
                    kind = EntityBridge1122.wrap(target) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living ? living.getCreatureAttribute()
                            : legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEFINED;
                }
                bonus += legacy.calcDamageByCreature(e.getIntValue(), kind);
            } catch (RuntimeException | LinkageError ex) {
                if (FAILED.add(key.location())) LOG.warn("{} failed while adding its melee damage: {}", key.location(), ex.toString());
            }
        }
        return bonus;
    }

    /** The protection points of the mod enchantments on the entity's armour ({@code Enchantment.calcModifierDamage}), through the shim's helper. */
    public static float protection(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> armour = new java.util.ArrayList<>(4);
        for (var stack : entity.getArmorSlots()) if (!stack.isEmpty() && !stack.getTagEnchantments().isEmpty()) armour.add(Stacks1122.view(stack));
        if (armour.isEmpty()) return 0.0F;
        try {
            return protection(armour, legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source));
        } catch (RuntimeException | LinkageError ex) {
            failed("protection", ex);
            return 0.0F;
        }
    }

    static int protection(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> armour, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        int[] points = new int[1];
        org.kylebeep.legacyconnector.core.EnchantmentCalls.run(armour,
                () -> points[0] = legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentModifierDamage(armour, source));
        return points[0];
    }

    /** What the mod enchantments of both sides do after a hit: the hurt entity's {@code onUserHurt}, then the attacker's {@code onEntityDamaged}. */
    public static void afterHit(net.minecraft.world.entity.Entity target, net.minecraft.world.entity.LivingEntity attacker, boolean askHurt, boolean askAttacker) {
        try {
            if (EntityBridge1122.wrap(attacker) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase by) afterHit(EntityBridge1122.wrap(target), by, askHurt, askAttacker);
        } catch (RuntimeException | LinkageError ex) {
            failed("after-hit effects", ex);
        } finally {
            Stacks1122.flushViews();
        }
    }

    static void afterHit(legacyconnector.v1_12_2.net.minecraft.entity.Entity target, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase attacker) {
        afterHit(target, attacker, true, true);
    }

    private static void afterHit(legacyconnector.v1_12_2.net.minecraft.entity.Entity target, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase attacker, boolean askHurt,
            boolean askAttacker) {
        if (askHurt && target instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase hurt) {
            org.kylebeep.legacyconnector.core.EnchantmentCalls.run(hurt,
                    () -> legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.applyThornEnchantments(hurt, attacker));
        }
        if (askAttacker) org.kylebeep.legacyconnector.core.EnchantmentCalls.run(attacker,
                () -> legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.applyArthropodEnchantments(attacker, target));
    }

    /** One enchantment's hook in the engine's call: vanilla's have their data effects, and a failure is told once and stays with that enchantment. */
    public static void engineCall(Enchantment enchantment, Runnable hook) {
        var name = enchantment.getRegistryName();
        if (name == null || ofGame(name.getNamespace(), name.getPath())) return;
        try {
            hook.run();
        } catch (RuntimeException | LinkageError ex) {
            failed(name.toString(), ex);
        }
    }

    /** Whether the enchantment is a 1.8.9 mod's: that version still rolled the protection points. */
    public static boolean rolledProtection(Enchantment enchantment) {
        return org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(enchantment.getClass()).startsWith("1.8");
    }

    private static final Set<String> FAILED_CALLS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void failed(String what, Throwable ex) {
        if (FAILED_CALLS.add(what)) LOG.warn("a mod enchantment's combat hook failed ({}): {}", what, ex.toString());
    }

    private static final Set<ResourceLocation> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    /** The name a 1.12.2 mod's enchantment gives itself ({@code getTranslatedName(level)} of its own) for the tooltip; null when it leaves that to the game. */
    public static net.minecraft.network.chat.Component ownName(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder, int level) {
        var key = holder.unwrapKey().orElse(null);
        if (key == null || "minecraft".equals(key.location().getNamespace())) return null;
        try {
            int number = StoredEnchantments1122.NAMES.legacy(key.location());
            Enchantment e = number < 0 ? null : Enchantment.getEnchantmentByID(number);
            if (e == null || !org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710.overridesTranslatedName(e.getClass())) return null;
            return org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710.tooltipName(e.getTranslatedName(level));
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }
}
