package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.EnchantmentIds;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mod enchantments of 1.4.7 to 1.7.10 (numeric ids in {@code Enchantment.enchantmentsList}) as data-driven modern enchantments, as
 * {@code Enchantments1122} does for 1.12.2. 1.21 enchantments live in a data pack registry, so each mod enchantment is written as an
 * enchantment file of a modern id (mod namespace, its own name: {@link EnchantmentIds}), its weight, levels, costs and translation key taken from the legacy object,
 * the items it applies to as an item tag (the legacy {@code canApply} over every item), and it joins the enchanting table, loot and trade tags.
 * That puts it in the creative tab's books and JEI, lets the table and loot offer it, and keeps it on the stack as a modern component;
 * {@link EnchantmentTags} translates between that component and the legacy
 * {@code ench} list (numeric id) the mod's own code reads.
 */
public final class Enchantments1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Enchantments1710");

    /** The ids of the enchantments in {@code Enchantment.enchantmentsList} as it was: {@code seen} by number, {@code ids} by number, {@code numbers} back. */
    private record Named(Enchantment[] seen, int made, Map<Integer, ResourceLocation> ids, Map<ResourceLocation, Integer> numbers, EnchantmentIds.Ids all) {
        boolean current() {
            // the ids up to the last one used (32768 places in a pack with raised limits); one made since then may lie above
            return made == Enchantment.mcc$made && java.util.Arrays.equals(seen, 0, seen.length, Enchantment.enchantmentsList, 0, seen.length);
        }
    }

    private static volatile Named named = new Named(new Enchantment[0], -1, Map.of(), Map.of(), EnchantmentIds.Ids.NONE);
    private static boolean naming;

    private Enchantments1710() {}

    /** An enchantment of the layer's own shim (vanilla's, at their 1.7.10 ids) rather than one a mod made. */
    private static boolean vanilla(Enchantment e) {
        return e.getClass().getName().startsWith("legacyconnector.");
    }

    /**
     * The modern id of a mod enchantment (null for vanilla's, which {@code ItemBridge} maps itself): {@link EnchantmentIds}. All of them are named together,
     * again when there are others than before.
     */
    public static ResourceLocation modernId(Enchantment e) {
        if (e == null || vanilla(e)) return null;
        Named n = named;
        if (e.effectId < 0 || e.effectId >= n.seen.length || n.seen[e.effectId] != e && !n.current()) n = name(false);
        ResourceLocation id = n.ids.get(e.effectId);
        // one a mod took out of the list again: not registered, but it still answers something
        return id != null ? id : formerId(e.effectId, "legacy", safe(e::getName, null), n.numbers.keySet());
    }

    /** The ids of every mod enchantment there is now, with those they had. */
    public static EnchantmentIds.Ids ids() {
        return name(true).all;
    }

    private static synchronized Named name(boolean anew) {
        if (naming || !anew && named.current()) return named;
        naming = true;
        try {
            int made = Enchantment.mcc$made, last = Enchantment.enchantmentsList.length;
            while (last > 256 && Enchantment.enchantmentsList[last - 1] == null) last--;
            Enchantment[] seen = java.util.Arrays.copyOf(Enchantment.enchantmentsList, last);
            Map<Integer, EnchantmentIds.Unnamed> unnamed = new TreeMap<>();
            Set<ResourceLocation> formers = new java.util.HashSet<>();
            Map<ResourceLocation, java.util.List<EnchantmentIds.Unnamed>> elsewhere = new java.util.HashMap<>();
            for (Enchantment e : seen) {
                if (e == null || vanilla(e) || unnamed.containsKey(e.effectId)) continue;
                org.kylebeep.legacyconnector.core.LegacyModRecord owner = null;
                try {
                    owner = BlockBridge.implicitOwner(e);
                } catch (RuntimeException | LinkageError ex) {
                    // no owner: the shared namespace
                }
                String key = safe(e::getName, null);
                ResourceLocation former = formerId(e.effectId, owner != null && owner.legacyId != null ? Ids.modernModId(owner.contentId) : "legacy", key, formers);
                formers.add(former);
                unnamed.put(e.effectId, new EnchantmentIds.Unnamed(former, owner == null ? null : owner.legacyId, key == null ? "" : key,
                        e.getClass().getSimpleName(), EnchantmentIds.english(owner)));
                // earlier builds took one of these mods by chance, another one in the next start
                if (legacyconnector.v1_6_4.net.minecraft.util.Ids.constructedBy(e) != null) continue;
                for (var other : BlockBridge.possibleOwners(e.getClass())) {
                    if (other == owner || other.legacyId == null) continue;
                    elsewhere.computeIfAbsent(former, k -> new java.util.ArrayList<>()).add(new EnchantmentIds.Unnamed(
                            formerId(e.effectId, Ids.modernModId(other.contentId), key, Set.of()), other.legacyId, key == null ? "" : key,
                            e.getClass().getSimpleName(), EnchantmentIds.english(other)));
                }
            }
            EnchantmentIds.Ids all = EnchantmentIds.withFormerOwners(EnchantmentIds.assign(unnamed.values()), elsewhere);
            Map<Integer, ResourceLocation> ids = new java.util.HashMap<>();
            Map<ResourceLocation, Integer> numbers = new java.util.HashMap<>();
            unnamed.forEach((number, e) -> {
                ResourceLocation id = all.now().get(e.former());
                ids.put(number, id);
                numbers.put(id, number);
            });
            return named = new Named(seen, made, ids, numbers, all);
        } finally {
            naming = false;
        }
    }

    /** The id earlier builds gave: the translation key in lower case, with the number behind it when another enchantment had that id. */
    static ResourceLocation formerId(int number, String namespace, String key, Set<ResourceLocation> taken) {
        String path = key == null ? "" : Ids.normalizePath(key.startsWith("enchantment.") ? key.substring("enchantment.".length()) : key).replace('/', '_');
        if (path.isEmpty() || path.equals("null")) path = "enchantment_" + number;
        ResourceLocation id = ResourceLocation.tryBuild(namespace, path);
        if (id == null || taken.contains(id)) id = ResourceLocation.tryBuild(namespace, path + "_" + number);
        return id == null || taken.contains(id) ? ResourceLocation.fromNamespaceAndPath("legacy", "enchantment_" + number) : id;
    }

    /** The legacy numeric id of a mod enchantment's modern id, or of one it had before; -1 when it is none of the mod enchantments. */
    public static int legacyId(ResourceLocation id) {
        if (id == null || "minecraft".equals(id.getNamespace())) return -1;
        Named n = named;
        Integer number = n.numbers.get(n.all.current(id));
        // asked for every tag read of a stack with a modern mod's enchantment: they are named again only when there are others than before
        if (number == null && !n.current()) number = (n = name(false)).numbers.get(n.all.current(id));
        return number == null ? -1 : number;
    }

    /**
     * The name a mod enchantment gives itself at {@code level}: 1.4.7 to 1.7.10 tooltips asked {@code Enchantment.getTranslatedName(level)}, which mods
     * override to answer a fixed English name without a language entry. The modern tooltip asks {@code Enchantment.getFullname}, which only reads the
     * translation key, so such an enchantment showed its raw key. Null when the enchantment is not a mod's or does not override the method.
     */
    public static net.minecraft.network.chat.Component legacyName(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder, int level) {
        try {
            var key = holder.unwrapKey().orElse(null);
            if (key == null) return null;
            ResourceLocation id = key.location();
            int legacy = legacyId(id);
            if (legacy < 0 || legacy >= Enchantment.enchantmentsList.length) return null;
            Enchantment e = Enchantment.enchantmentsList[legacy];
            if (e == null || vanilla(e) || !overridesTranslatedName(e.getClass())) return null;
            String name = e.getTranslatedName(level);
            return tooltipName(name);
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    /** An old name as the tooltip's line: GuiScreen put grey before every line but the first; colour codes in the name win over it. */
    public static net.minecraft.network.chat.Component tooltipName(String name) {
        return name == null ? null : net.minecraft.network.chat.Component.literal(name).withStyle(net.minecraft.ChatFormatting.GRAY);
    }

    /** Whether the mod's class, or one above it that is no class of the game, has its own {@code getTranslatedName(level)}. */
    public static boolean overridesTranslatedName(Class<?> c) {
        for (; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "getTranslatedName", int.class)) return true;
        }
        return false;
    }

    /** The level a mod's enchantment gets at a table of that power on the item, asked now; 0 for none, {@code LiveEnchantments.NOT_ASKED} when it is no 1.7.10 mod's. */
    public static int tableLevel(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder, int power, net.minecraft.world.item.ItemStack stack,
            boolean book) {
        var key = holder.unwrapKey().orElse(null);
        int id = key == null ? -1 : legacyId(key.location());
        Enchantment e = id < 0 || id >= Enchantment.enchantmentsList.length ? null : Enchantment.enchantmentsList[id];
        if (e == null || vanilla(e)) return org.kylebeep.legacyconnector.core.LiveEnchantments.NOT_ASKED;
        try {
            if (!e.canApplyAtEnchantingTable(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack)) && !(book && e.isAllowedOnBooks())) return 0;
            return org.kylebeep.legacyconnector.core.LiveEnchantments.level(power, e.getMinLevel(), e.getMaxLevel(), e::getMinEnchantability, e::getMaxEnchantability);
        } catch (RuntimeException | LinkageError ex) {
            return org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("getMinEnchantability", e, ex, org.kylebeep.legacyconnector.core.LiveEnchantments.NOT_ASKED);
        }
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        name(true);
        Map<String, Set<String>> tags = new TreeMap<>();
        int n = 0;
        List<Asked> stacks = null;
        for (Enchantment enchantment : Enchantment.enchantmentsList) {
            ResourceLocation id = modernId(enchantment);
            if (id == null) continue;
            if (stacks == null) stacks = askedStacks();
            try {
                String itemsTag = id.getNamespace() + ":enchantable/" + id.getPath();
                Set<String> table = items(stacks, enchantment::canApplyAtEnchantingTable);
                Set<String> items = items(stacks, enchantment::canApply);
                items.addAll(table); // 1.21.1 enchants no item outside supported_items, 1.7.10 asked the table's rule alone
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
                if (books || !table.isEmpty()) tags.computeIfAbsent("in_enchanting_table", k -> new LinkedHashSet<>()).add(key);
                if (books) {
                    tags.computeIfAbsent("on_random_loot", k -> new LinkedHashSet<>()).add(key);
                    tags.computeIfAbsent("tradeable", k -> new LinkedHashSet<>()).add(key);
                }
                n++;
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                LOG.warn("Could not generate the enchantment {}: {}", id, e.toString());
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
        if (n > 0) LOG.info("1.4.7-1.7.10: generated {} mod enchantment(s)", n);
    }

    /** The modern ids of the enchantments (vanilla's and mods') that may not be on one item with this one; 1.7.10 asked both sides. */
    private static Set<String> excluded(Enchantment enchantment) {
        Set<String> out = new java.util.TreeSet<>();
        for (Enchantment other : Enchantment.enchantmentsList) {
            if (other == null || other == enchantment
                    || safe(() -> enchantment.canApplyTogether(other) && other.canApplyTogether(enchantment), true)) continue;
            ResourceLocation id = vanilla(other) ? EnchantmentTags.vanillaId(other.effectId) : modernId(other);
            if (id != null) out.add(id.toString());
        }
        return out;
    }

    private static JsonObject json(Enchantment enchantment, String itemsTag) {
        JsonObject o = new JsonObject();
        JsonObject description = new JsonObject();
        String key = safe(enchantment::getName, null);
        description.addProperty("translate", key != null ? key : "enchantment.enchantment_" + enchantment.effectId);
        o.add("description", description);
        o.addProperty("supported_items", itemsTag);
        o.addProperty("weight", Math.max(1, Math.min(1024, safe(enchantment::getWeight, 1))));
        int max = Math.max(1, Math.min(255, safe(enchantment::getMaxLevel, 1)));
        o.addProperty("max_level", max);
        o.add("min_cost", cost(enchantment, true));
        o.add("max_cost", cost(enchantment, false));
        o.addProperty("anvil_cost", 4);
        JsonArray slots = new JsonArray();
        slots.add("any");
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

    /** One item the enchantments' rules are asked about, with the stack they get: made once for all of them, anew when a rule changed it. */
    private static final class Asked {
        final String id;
        private final net.minecraft.world.item.Item item;
        private net.minecraft.world.item.ItemStack modern;
        private legacyconnector.v1_7_10.net.minecraft.item.ItemStack legacy;
        private net.minecraft.core.component.DataComponentPatch data;

        Asked(String id, net.minecraft.world.item.Item item) {
            this.id = id;
            this.item = item;
        }

        boolean passes(java.util.function.Predicate<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> rule) {
            try {
                if (modern == null) {
                    modern = new net.minecraft.world.item.ItemStack(item);
                    legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modern);
                    data = modern.getComponentsPatch();
                }
                return legacy != null && rule.test(legacy);
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                return false;
            } finally {
                if (modern != null && !untouched()) modern = null;
            }
        }

        private boolean untouched() {
            try {
                return legacy == null || legacy.mcc$modern() == modern && modern.getItem() == item && modern.getCount() == 1 && modern.getComponentsPatch().equals(data);
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }
    }

    /** The vanilla items and every legacy mod item. */
    private static List<Asked> askedStacks() {
        List<Asked> out = new java.util.ArrayList<>();
        for (net.minecraft.world.item.Item modern : BuiltInRegistries.ITEM) {
            var key = BuiltInRegistries.ITEM.getKey(modern);
            if (key == null || modern == net.minecraft.world.item.Items.AIR) continue;
            boolean ours = modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;
            if (ours || "minecraft".equals(key.getNamespace())) out.add(new Asked(key.toString(), modern));
        }
        return out;
    }

    /** The modern ids of every item whose stack passes one of the enchantment's rules. */
    private static Set<String> items(List<Asked> stacks, java.util.function.Predicate<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> rule) {
        Set<String> out = new TreeSet<>();
        for (Asked asked : stacks) if (asked.passes(rule)) out.add(asked.id);
        return out;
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
     * The extra melee damage of the weapon's mod enchantments against the target ({@code Enchantment.func_152376_a} by creature kind; 1.6.4 and older
     * mods override {@code calcModifierLiving(level, target)}). 1.7.10 added it to a hit on a living entity, not to projectiles. Vanilla's enchantments
     * are left out, 1.21.1 adds theirs from their data. Up to 1.5.2 the sum was the most a hit could add ({@link #hit}).
     */
    public static float meleeBonus(net.minecraft.world.item.ItemStack tool, net.minecraft.world.entity.Entity target) {
        if (!(target instanceof net.minecraft.world.entity.LivingEntity)) return 0.0F;
        java.util.List<Map.Entry<Enchantment, Integer>> own = new java.util.ArrayList<>();
        for (var e : tool.getTagEnchantments().entrySet()) {
            var key = e.getKey().unwrapKey().orElse(null);
            if (key == null || "minecraft".equals(key.location().getNamespace())) continue;
            int id = legacyId(key.location());
            Enchantment legacy = id < 0 ? null : Enchantment.enchantmentsList[id];
            if (legacy != null) own.add(Map.entry(legacy, e.getIntValue()));
        }
        if (own.isEmpty() || !(EntityBridge.wrap(target) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living)) return 0.0F;
        return dealt(own, living, java.util.concurrent.ThreadLocalRandom.current()::nextInt);
    }

    /** What a hit with these enchantments adds. Those of mods for 1.5.2 and older add up to the most they deal: 1 to the sum, drawn once for all of them. */
    static float dealt(java.util.List<Map.Entry<Enchantment, Integer>> own, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase target,
            java.util.function.IntUnaryOperator nextInt) {
        float bonus = 0.0F;
        int before16 = 0;
        for (var e : own) {
            Enchantment enchantment = e.getKey();
            try {
                float damage = damage(enchantment, e.getValue(), target);
                if (legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(enchantment.getClass())) before16 += (int) damage;
                else bonus += damage;
            } catch (RuntimeException | LinkageError ex) {
                failed("melee damage of " + enchantment.getClass().getName(), ex);
            }
        }
        return bonus + hit(before16, nextInt);
    }

    /** What one hit adds where the enchantments of mods for 1.5.2 and older give {@code sum} together: 1 to the sum, drawn once ({@code EnchantmentHelper}). */
    static int hit(int sum, java.util.function.IntUnaryOperator nextInt) {
        return sum > 0 ? 1 + nextInt.applyAsInt(sum) : 0;
    }

    /** The protection points of the mod enchantments the entity wears ({@code Enchantment.calcModifierDamage}), through the shim's helper. */
    public static float protection(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        boolean any = false;
        for (var stack : entity.getAllSlots()) if (!stack.isEmpty()) any = true;
        if (!any) return 0.0F;
        try {
            var living = EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase l ? l : null;
            return living == null ? 0.0F : protection(living.getLastActiveItems(), legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source));
        } catch (RuntimeException | LinkageError ex) {
            failed("protection", ex);
            return 0.0F;
        }
    }

    static int protection(legacyconnector.v1_7_10.net.minecraft.item.ItemStack[] worn, legacyconnector.v1_7_10.net.minecraft.util.DamageSource source) {
        int[] points = new int[1];
        org.kylebeep.legacyconnector.core.EnchantmentCalls.run(worn,
                () -> points[0] = legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentModifierDamage(worn, source));
        return points[0];
    }

    /**
     * What the mod enchantments of both sides do after a hit: the hurt entity's {@code func_151367_b}, then the attacker's {@code func_151368_a} (1.7.x;
     * 1.6.4 and older had no such hooks, their mods' enchantments do not override them).
     */
    public static void afterHit(net.minecraft.world.entity.Entity target, net.minecraft.world.entity.LivingEntity attacker, boolean askHurt, boolean askAttacker) {
        try {
            if (EntityBridge.wrap(attacker) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase by) afterHit(EntityBridge.wrap(target), by, askHurt, askAttacker);
        } catch (RuntimeException | LinkageError ex) {
            failed("after-hit effects", ex);
        }
    }

    static void afterHit(legacyconnector.v1_7_10.net.minecraft.entity.Entity target, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase attacker) {
        afterHit(target, attacker, true, true);
    }

    private static void afterHit(legacyconnector.v1_7_10.net.minecraft.entity.Entity target, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase attacker, boolean askHurt,
            boolean askAttacker) {
        if (askHurt && target instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase hurt) {
            org.kylebeep.legacyconnector.core.EnchantmentCalls.run(hurt,
                    () -> legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.func_151384_a(hurt, attacker));
        }
        if (askAttacker) org.kylebeep.legacyconnector.core.EnchantmentCalls.run(attacker,
                () -> legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.func_151385_b(attacker, target));
    }

    /** One enchantment's hook in the engine's call: vanilla's have their data effects, and a failure is told once and stays with that enchantment. */
    public static void engineCall(Enchantment enchantment, Runnable hook) {
        if (vanilla(enchantment)) return;
        try {
            hook.run();
        } catch (RuntimeException | LinkageError ex) {
            failed(enchantment.getClass().getName(), ex);
        }
    }

    private static final Set<String> FAILED_CALLS = ConcurrentHashMap.newKeySet();

    private static void failed(String what, Throwable ex) {
        if (FAILED_CALLS.add(what)) LOG.warn("a mod enchantment's combat hook failed ({}): {}", what, ex.toString());
    }

    private static final Map<Class<?>, java.util.Optional<java.lang.reflect.Method>> BY_TARGET = new ConcurrentHashMap<>();

    static float damage(Enchantment enchantment, int level, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase target) {
        java.lang.reflect.Method old = BY_TARGET.computeIfAbsent(enchantment.getClass(), Enchantments1710::byTarget).orElse(null);
        if (old == null && legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(enchantment.getClass())) return ownDamageBefore16(enchantment, level, target);
        if (old == null) return enchantment.func_152376_a(level, target.getCreatureAttribute());
        if (!old.getParameterTypes()[1].isInstance(target)) return 0.0F;
        try {
            return ((Number) old.invoke(enchantment, level, target)).floatValue();
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code calcModifierLiving(level, target)} as a mod for 1.5.2 or older calls it: an enchantment's own answer, else {@link #ownDamageBefore16}. */
    public static int damageBefore16(Enchantment enchantment, int level, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase target) {
        if (target == null) return 0;
        return BY_TARGET.computeIfAbsent(enchantment.getClass(), Enchantments1710::byTarget).isPresent() ? (int) damage(enchantment, level, target)
                : ownDamageBefore16(enchantment, level, target);
    }

    /** The game's {@code calcModifierLiving} up to 1.5.2: sharpness 2.75 a level, smite and bane of arthropods 4.5, rounded down (1.6 made it 1.25 and 2.5). */
    public static int ownDamageBefore16(Enchantment enchantment, int level, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase target) {
        if (target == null) return 0;
        var kind = target.getCreatureAttribute();
        if (!(enchantment instanceof legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentDamage d)) return net.minecraft.util.Mth.floor(enchantment.func_152376_a(level, kind));
        if (d.damageType == 0) return net.minecraft.util.Mth.floor(level * 2.75F);
        boolean meant = d.damageType == 1 && kind == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute.UNDEAD
                || d.damageType == 2 && kind == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute.ARTHROPOD;
        return meant ? net.minecraft.util.Mth.floor(level * 4.5F) : 0;
    }

    /** A 1.6.4 or older mod's own {@code calcModifierLiving(int, target)}, which the 1.7.10 shim class has no method for; an int up to 1.5.2. */
    private static java.util.Optional<java.lang.reflect.Method> byTarget(Class<?> c) {
        for (; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            for (var m : Declared.methods(c)) {
                if (!m.getName().equals("calcModifierLiving") && !m.getName().equals("func_77323_a")) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 2 || p[0] != int.class || !legacyconnector.v1_7_10.net.minecraft.entity.Entity.class.isAssignableFrom(p[1])
                        || m.getReturnType() != float.class && m.getReturnType() != int.class) continue;
                m.setAccessible(true);
                return java.util.Optional.of(m);
            }
        }
        return java.util.Optional.empty();
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }
}
