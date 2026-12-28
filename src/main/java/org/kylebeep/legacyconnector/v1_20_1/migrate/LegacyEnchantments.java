package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Enchantments of translated 1.20.1 mods. They are objects registered in a registry of their own ({@code legacyconnector:legacy_enchantment}); a generated data
 * pack contributor writes the 1.21.1 data-driven entry for each (description, costs, supported items, exclusive set, weight) and puts it in the vanilla
 * enchanting table tag, so the game knows the enchantment under the mod's id. See {@link LegacyEnchantment}.
 */
public final class LegacyEnchantments {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Enchantments1201");
    public static final ResourceKey<Registry<LegacyEnchantment>> KEY = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("legacyconnector", "legacy_enchantment"));
    /**
     * Registered by the runtime's own NewRegistryEvent listener ({@link #onNewRegistry}). NeoForge's registration check is off: with it, making the
     * registry records the key in RegistryManager's global list of pending registries, which throws when this class is first loaded after that event
     * has fired (a world-less tool or a test JVM whose earlier test fired it), and every class that touches the registry then fails to load.
     */
    public static final Registry<LegacyEnchantment> REGISTRY = new RegistryBuilder<>(KEY).sync(false).disableRegistrationCheck().create();

    private static boolean traced;

    private LegacyEnchantments() {}

    /** Mod bus listener of the runtime. */
    public static void onNewRegistry(NewRegistryEvent event) {
        event.register(REGISTRY);
    }

    private static volatile java.lang.reflect.Constructor<net.neoforged.neoforge.registries.RegisterEvent> registerEventConstructor;

    /** Legacy listeners that added enchantments in the registration under the layer's key: the repeat under the vanilla key passes them by. */
    private static final java.util.Set<Object> REGISTERED_FIRST = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /** The registry's size before a legacy listener has the registration under the layer's key, else -1. */
    public static int sizeIfFirst(net.neoforged.neoforge.registries.RegisterEvent event) {
        // either key: the two posts of this registry reach a listener in priority phases, so the vanilla-key one can come first (a NORMAL listener gets it
        // before the layer-key event's NORMAL phase); whichever a listener registers in first is its registration, the other its repeat
        return event.getRegistry() == REGISTRY ? REGISTRY.size() : -1;
    }

    /** After a legacy listener had the registration under the layer's key: one that added entries does not get the repeat. */
    public static void afterFirst(Object listener, net.neoforged.neoforge.registries.RegisterEvent event, int sizeBefore) {
        if (sizeBefore >= 0 && event.getRegistry() == REGISTRY && REGISTRY.size() > sizeBefore) REGISTERED_FIRST.add(listener);
    }

    /**
     * Whether a legacy listener sits out the repeated registration: it registered in the first one (a listener that resolves either key to the same Forge
     * registry, such as a library re-posting Forge's registry event, would register every entry twice: "Adding duplicate key").
     */
    public static boolean skipRepeat(Object listener, net.neoforged.neoforge.registries.RegisterEvent event) {
        return event.getRegistry() == REGISTRY && REGISTERED_FIRST.contains(listener);
    }

    /**
     * Mod bus listener of the runtime, for the registration of this registry: Forge 1.20.1 fired it under {@code Registries.ENCHANTMENT}, so a mod (or a
     * library such as a registration helper) that compares the event's key with that one registers nothing in the event NeoForge fires under the layer's
     * key. The legacy mods' buses get the same registration once more under the vanilla key; what they register lands in this registry
     * ({@code RegisterEvent.register} writes into the event's registry). A listener that compared with the layer's key registered in the first event.
     */
    public static void onRegister(net.neoforged.neoforge.registries.RegisterEvent event, java.util.Collection<String> legacyModIds) {
        if (!KEY.equals(event.getRegistryKey())) return;
        net.neoforged.neoforge.registries.RegisterEvent underVanillaKey = vanillaKeyEvent();
        if (underVanillaKey == null) return;
        for (String id : legacyModIds) {
            net.neoforged.fml.ModList.get().getModContainerById(id).ifPresent(c -> {
                if (c.getEventBus() == null) return;
                try {
                    c.getEventBus().post(underVanillaKey);
                } catch (RuntimeException ex) {
                    LOG.warn("{} failed while registering enchantments: {}", id, ex.toString());
                }
            });
        }
    }

    static net.neoforged.neoforge.registries.RegisterEvent vanillaKeyEvent() {
        try {
            java.lang.reflect.Constructor<net.neoforged.neoforge.registries.RegisterEvent> c = registerEventConstructor;
            if (c == null) {
                c = net.neoforged.neoforge.registries.RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
                c.setAccessible(true);
                registerEventConstructor = c;
            }
            return c.newInstance(net.minecraft.core.registries.Registries.ENCHANTMENT, REGISTRY);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Could not repeat the enchantment registration under the vanilla key; enchantments registered under it are missing", e);
            return null;
        }
    }

    public static Identifier idOf(LegacyEnchantment e) {
        return REGISTRY.getKey(e);
    }

    // ------------------------------------------------------------------ the generated data pack entries

    /** {@code GeneratedPack.Contributor}: one enchantment file per registered legacy enchantment, plus the enchanting table tags. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Map<String, List<String>> viewAdds = new java.util.HashMap<>();
        Map<String, List<String>> viewRemoves = new java.util.HashMap<>();
        try {
            LegacyEnchantmentViews.tagChanges(viewAdds, viewRemoves);
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("legacy changes to vanilla enchantment tags could not be read: {}", ex.toString());
        }
        try {
            VanillaEnchantmentSetup.contribute(out, LegacyEnchantment.standIns());
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("rarity and slots written to vanilla enchantments could not be carried: {}", ex.toString());
        }
        if (REGISTRY.size() == 0) {
            for (String name : List.of("in_enchanting_table", "tradeable", "treasure", "non_treasure", "curse", "on_random_loot")) tag(out, name, new JsonArray(), viewAdds, viewRemoves);
            return;
        }
        List<LegacyEnchantment> all = new ArrayList<>();
        for (LegacyEnchantment e : REGISTRY) all.add(e);
        JsonArray inTable = new JsonArray();
        JsonArray tradeable = new JsonArray();
        JsonArray treasure = new JsonArray();
        JsonArray curse = new JsonArray();
        JsonArray nonTreasure = new JsonArray();
        JsonArray discoverable = new JsonArray();
        for (LegacyEnchantment e : all) {
            Identifier id = REGISTRY.getKey(e);
            try {
                JsonObject json = definition(e, id, all, out);
                byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
                out.put("data/" + id.getNamespace() + "/enchantment/" + id.getPath() + ".json", () -> bytes);
                String s = id.toString();
                if (e.isDiscoverable() && !e.isTreasureOnly()) inTable.add(s);
                if (e.isTradeable()) tradeable.add(s);
                if (e.isTreasureOnly()) treasure.add(s);
                else nonTreasure.add(s);
                if (e.isCurse()) curse.add(s);
                if (e.isDiscoverable()) discoverable.add(s);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("enchantment {} could not be converted to a data pack entry: {}", id, ex.toString());
                if (!traced) { traced = true; LOG.warn("first failure", ex); }
            }
        }
        tag(out, "in_enchanting_table", inTable, viewAdds, viewRemoves);
        tag(out, "tradeable", tradeable, viewAdds, viewRemoves);
        tag(out, "treasure", treasure, viewAdds, viewRemoves);
        tag(out, "non_treasure", nonTreasure, viewAdds, viewRemoves);
        tag(out, "curse", curse, viewAdds, viewRemoves);
        tag(out, "on_random_loot", discoverable, viewAdds, viewRemoves);
    }

    /** A vanilla enchantment tag of the generated pack: mod enchantments, plus what legacy mixins changed for vanilla ones (NeoForge's {@code remove}). */
    private static void tag(Map<String, Supplier<byte[]>> out, String name, JsonArray values, Map<String, List<String>> viewAdds, Map<String, List<String>> viewRemoves) {
        for (String id : viewAdds.getOrDefault(name, List.of())) values.add(id);
        List<String> removed = viewRemoves.getOrDefault(name, List.of());
        if (values.isEmpty() && removed.isEmpty()) return;
        JsonObject tag = new JsonObject();
        tag.addProperty("replace", false);
        tag.add("values", values);
        if (!removed.isEmpty()) {
            JsonArray remove = new JsonArray();
            for (String id : removed) remove.add(id);
            tag.add("remove", remove);
        }
        byte[] bytes = tag.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/minecraft/tags/enchantment/" + name + ".json", () -> bytes);
    }

    /**
     * The item tag holding an enchantment's supported items. The enchantment names the tag instead of listing the items: an enchantment that takes any
     * item listed every item of the pack inline (5.5 MB of NBT in a large pack), and the client refuses a synced registry entry over 2 MiB, so joining
     * failed. Tags are synced as numeric ids in their own packet, as vanilla's enchantments use theirs ({@code #minecraft:enchantable/...}).
     */
    static Identifier supportedItemsTag(Identifier id) {
        return Identifier.fromNamespaceAndPath("legacyconnector", "enchantable/" + id.getNamespace() + "/" + id.getPath());
    }

    private static void itemTag(Identifier tag, java.util.Set<String> items, Map<String, Supplier<byte[]>> out) {
        JsonObject tagFile = new JsonObject();
        tagFile.addProperty("replace", false);
        JsonArray values = new JsonArray();
        for (String item : items) values.add(item);
        tagFile.add("values", values);
        byte[] tagBytes = tagFile.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/" + tag.getNamespace() + "/tags/item/" + tag.getPath() + ".json", () -> tagBytes);
    }

    /** The items whose stack passes one of the enchantment's rules, asked as before a world ({@link LegacyEnchantment#PACK_BUILD}). */
    private static java.util.Set<String> items(java.util.function.Predicate<ItemStack> rule) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        LegacyEnchantment.PACK_BUILD.set(Boolean.TRUE);
        try {
            for (Item item : BuiltInRegistries.ITEM) {
                boolean ok;
                try {
                    ok = rule.test(new ItemStack(item));
                } catch (RuntimeException | LinkageError ex) {
                    ok = false;
                }
                if (ok) out.add(BuiltInRegistries.ITEM.getKey(item).toString());
            }
        } finally {
            LegacyEnchantment.PACK_BUILD.set(Boolean.FALSE);
        }
        return out;
    }

    private static JsonObject definition(LegacyEnchantment e, Identifier id, List<LegacyEnchantment> all, Map<String, Supplier<byte[]>> out) {
        JsonObject json = new JsonObject();
        JsonObject description = new JsonObject();
        description.addProperty("translate", "enchantment." + id.getNamespace() + "." + id.getPath().replace('/', '.'));
        json.add("description", description);
        java.util.Set<String> table = items(e::canApplyAtEnchantingTable);
        java.util.Set<String> items = items(e::canEnchant);
        items.addAll(table); // 1.21.1 enchants no item outside supported_items, Forge asked the table's rule alone
        Identifier tag = supportedItemsTag(id);
        itemTag(tag, items, out);
        json.addProperty("supported_items", "#" + tag);
        if (!table.equals(items)) {
            Identifier tableTag = tag.withPath(p -> p.replaceFirst("^enchantable/", "enchantable_at_table/"));
            itemTag(tableTag, table, out);
            json.addProperty("primary_items", "#" + tableTag);
        }
        LegacyEnchantment.Rarity rarity = e.getRarity();
        json.addProperty("weight", rarity.getWeight());
        int max = maxLevel(e.getMaxLevel());
        json.addProperty("max_level", max);
        json.add("min_cost", cost(e.getMinCost(1), max > 1 ? e.getMinCost(2) - e.getMinCost(1) : 0));
        json.add("max_cost", cost(e.getMaxCost(1), max > 1 ? e.getMaxCost(2) - e.getMaxCost(1) : 0));
        json.addProperty("anvil_cost", switch (rarity) {
            case COMMON -> 1;
            case UNCOMMON -> 2;
            case RARE -> 4;
            case VERY_RARE -> 8;
        });
        json.add("slots", slots(e.mcc$slots()));
        JsonArray exclusive = new JsonArray();
        for (LegacyEnchantment other : all) {
            if (other != e && !(e.mcc$checkCompatibility(other) && other.mcc$checkCompatibility(e))) exclusive.add(REGISTRY.getKey(other).toString());
        }
        if (!exclusive.isEmpty()) json.add("exclusive_set", exclusive);
        json.add("effects", new JsonObject());
        org.kylebeep.legacyconnector.core.data.CompatEnchantments.writeMinLevel(json, e.getMinLevel(), max);
        if (!e.isAllowedOnBooks()) org.kylebeep.legacyconnector.core.data.CompatEnchantments.writeNotOnBooks(json);
        return json;
    }

    /**
     * The data file's {@code max_level}: 1.21.1 refuses a value outside 1 to 255 and drops the whole registry load with it (1.20.1 took any int; some mods
     * answer {@code Short.MAX_VALUE} for "no limit"). Item enchantment levels are capped at 255 in 1.21.1 anyway.
     */
    static int maxLevel(int legacy) {
        return Math.min(255, Math.max(1, legacy));
    }

    private static JsonObject cost(int base, int perLevel) {
        JsonObject c = new JsonObject();
        c.addProperty("base", Math.max(1, base));
        c.addProperty("per_level_above_first", Math.max(0, perLevel));
        return c;
    }

    private static JsonArray slots(EquipmentSlot[] slots) {
        JsonArray out = new JsonArray();
        List<EquipmentSlot> list = List.of(slots);
        if (list.containsAll(List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))) {
            out.add("any");
            return out;
        }
        for (EquipmentSlot s : slots) {
            out.add(switch (s) {
                case MAINHAND -> "mainhand";
                case OFFHAND -> "offhand";
                case HEAD -> "head";
                case CHEST -> "chest";
                case LEGS -> "legs";
                case FEET -> "feet";
                default -> "any";
            });
        }
        if (out.isEmpty()) out.add("mainhand");
        return out;
    }

    // ------------------------------------------------------------------ conversions used by the migrated code

    // ------------------------------------------------------------------ lookups before any world

    /** One stand-in per id named while no world existed (a mod's list keeps it and compares it later). */
    private static final Map<Identifier, LegacyEnchantment> DEFERRED = new java.util.concurrent.ConcurrentHashMap<>();
    /** The mod that first named each deferred id (the owner of a loss when the id never resolves). */
    private static final Map<Identifier, String> DEFERRED_OWNER = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicLong DEFERRED_LOOKUPS = new java.util.concurrent.atomic.AtomicLong();
    private static volatile java.util.Set<Identifier> vanillaIds;

    /** Whether the running game has a data-driven enchantment registry (a world on this side); none while mods load. */
    public static boolean liveRegistry() {
        try {
            return MigrateContext.registries().lookup(Registries.ENCHANTMENT).isPresent();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * {@code ForgeRegistries.ENCHANTMENTS.getValue(id)} of an id the legacy registry does not hold, while no world exists: a stand-in bound to the world's
     * entry once there is one ({@link LegacyEnchantment.ById}). On 1.20.1 the lookup found the enchantment at once; 1.21.1 loads enchantments with a
     * world. Null with a world (the id simply does not exist) and for an id that cannot name one: not vanilla's, and no loaded mod has its namespace.
     */
    public static LegacyEnchantment deferred(Identifier id) {
        if (id == null || liveRegistry() || !plausible(id)) return null;
        DEFERRED_LOOKUPS.incrementAndGet();
        DEFERRED_OWNER.computeIfAbsent(id, k -> caller());
        return DEFERRED.computeIfAbsent(id, LegacyEnchantment::ofId);
    }

    static boolean plausible(Identifier id) {
        if (id.getNamespace().equals("minecraft")) return vanillaIds().contains(id);
        try {
            return net.neoforged.fml.ModList.get() != null && net.neoforged.fml.ModList.get().isLoaded(id.getNamespace());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Vanilla's enchantment ids, from the keys of {@code Enchantments} (no registry is built for them). */
    static java.util.Set<Identifier> vanillaIds() {
        java.util.Set<Identifier> ids = vanillaIds;
        if (ids != null) return ids;
        java.util.Set<Identifier> found = new java.util.LinkedHashSet<>() /* field order, which listings follow */;
        for (java.lang.reflect.Field f : net.minecraft.world.item.enchantment.Enchantments.class.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != ResourceKey.class) continue;
            try {
                if (f.get(null) instanceof ResourceKey<?> k) found.add(k.identifier());
            } catch (IllegalAccessException e) {
                // a public field: not reached
            }
        }
        return vanillaIds = java.util.Collections.unmodifiableSet(found);
    }

    /**
     * Every enchantment as the legacy type, the way 1.20.1's {@code ForgeRegistries.ENCHANTMENTS} listed them: vanilla's and native mods' as well as the
     * legacy mods' own. The legacy registry holds only the latter (1.21.1 enchantments are data of a world), so a mod that walks the registry (an
     * enchanting table choosing from it, a config written per enchantment) saw no vanilla enchantment. With the registries of a running reload or world:
     * each of its entries (a legacy mod's own object for its id, else the entry's view), then any legacy entry it does not hold yet. With none: vanilla's
     * ids (a legacy mod's own object for the id, as with a world, else a stand-in bound to the world's entry once one exists), then the legacy mods'
     * own. A mod that keys a map by this listing before a world exists then finds the same objects a lookup by name answers.
     */
    public static java.util.List<LegacyEnchantment> all() {
        java.util.LinkedHashMap<Identifier, LegacyEnchantment> out = new java.util.LinkedHashMap<>();
        try {
            MigrateContext.provider().lookup(Registries.ENCHANTMENT).ifPresent(l -> l.listElements()
                    .forEach(h -> out.putIfAbsent(h.key().identifier(), legacy(h))));
        } catch (RuntimeException e) {
            // no registries at all: the stand-ins below
        }
        if (out.isEmpty()) for (Identifier id : vanillaIds()) {
            LegacyEnchantment mine = REGISTRY.getValue(id);
            out.put(id, mine != null ? mine : LegacyEnchantment.ofId(id));
        }
        for (var e : REGISTRY.entrySet()) out.putIfAbsent(e.getKey().identifier(), e.getValue());
        return java.util.List.copyOf(out.values());
    }

    /** The ids of {@link #all()}, in the same order. */
    public static java.util.Set<Identifier> allIds() {
        java.util.Set<Identifier> ids = new java.util.LinkedHashSet<>();
        for (LegacyEnchantment e : all()) {
            Identifier id = REGISTRY.getKey(e);
            if (id == null) id = e.wrappedId();
            if (id != null) ids.add(id);
        }
        return java.util.Collections.unmodifiableSet(ids);
    }

    private static String caller() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> s
                .map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> !c.getName().startsWith("org.kylebeep.legacyconnector.") && !c.getName().startsWith("legacyconnector."))
                .findFirst().map(org.kylebeep.legacyconnector.core.degraded.DegradedOwners::of).orElse("(unknown)"));
    }

    /** Lookups answered by a stand-in so far, and the ids named. */
    public static long deferredLookups() {
        return DEFERRED_LOOKUPS.get();
    }

    /**
     * When a world's registries exist (server started): the deferred ids that world has no enchantment for are losses, reported once per id and owner.
     * Returns them.
     */
    public static List<Identifier> reportUnresolved() {
        List<Identifier> missing = new ArrayList<>();
        for (var e : DEFERRED.entrySet()) {
            if (e.getValue() instanceof LegacyEnchantment.ById b && b.bound() == null) missing.add(e.getKey());
        }
        if (!DEFERRED.isEmpty()) {
            LOG.info("{} enchantment lookup(s) while mods loaded answered by a stand-in for {} id(s), bound to this world's entries; {} not in this world",
                    DEFERRED_LOOKUPS.get(), DEFERRED.size(), missing.size());
        }
        for (Identifier id : missing) {
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.MISS_NAME,
                    DEFERRED_OWNER.getOrDefault(id, "(unknown)"), "enchantment " + id,
                    "enchantment " + id + " was looked up while mods loaded and this world has no such enchantment: the mod's reference to it does nothing");
        }
        return missing;
    }

    /** Tests: forget the stand-ins. */
    static void resetDeferred() {
        DEFERRED.clear();
        DEFERRED_OWNER.clear();
        DEFERRED_LOOKUPS.set(0);
    }

    /** The entry of the enchantment registry (vanilla or another mod's) with that id as the legacy type, or null; reads the registries of the running reload or server. */
    public static LegacyEnchantment lookupLegacy(Identifier id) {
        try {
            net.minecraft.core.HolderLookup.Provider p = MigrateContext.provider();
            return p.lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .flatMap(l -> l.get(ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id)))
                    .map(LegacyEnchantments::legacy).orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * A vanilla enchantment value as the legacy type (a legacy coremod hook called from vanilla code: the loader's vanilla-typed overload of the hook
     * converts with this). The registry of the running reload or server gives its holder; before one exists the value stands alone.
     */
    public static LegacyEnchantment legacyOf(net.minecraft.world.item.enchantment.Enchantment enchantment) {
        if (enchantment == null) return null;
        net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder = MigrateContext.registries()
                .lookup(net.minecraft.core.registries.Registries.ENCHANTMENT).map(r -> r.wrapAsHolder(enchantment))
                .orElseGet(() -> net.minecraft.core.Holder.direct(enchantment));
        return legacy(holder);
    }

    /** The vanilla value of a legacy enchantment (the way back for a hook's result), or null when it has none. */
    public static net.minecraft.world.item.enchantment.Enchantment vanillaOf(LegacyEnchantment enchantment) {
        if (enchantment == null) return null;
        net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder = HolderCompat.holder(enchantment);
        return holder == null ? null : holder.value();
    }

    /** A vanilla entry as the legacy type. */
    public static LegacyEnchantment legacy(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder) {
        return holder.unwrapKey().map(k -> {
            LegacyEnchantment mine = REGISTRY.getValue(k.identifier());
            return mine != null ? mine : LegacyEnchantment.of(holder);
        }).orElseGet(() -> LegacyEnchantment.of(holder));
    }
}
