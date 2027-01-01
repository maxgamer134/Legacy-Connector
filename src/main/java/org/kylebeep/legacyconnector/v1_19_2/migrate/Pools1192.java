package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.datafixers.util.Pair;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * Template pools of 1.18.2 / 1.19.2 jars (forward stage C): a pool carried its own name and its fallback's name, and {@code Pools.register(pool)}
 * registered it under that name. 1.19.3 gave the pool a fallback holder and no name (the registry key is the name). The layer keeps the name of each
 * pool it makes for the register call.
 */
public final class Pools1192 {
    private Pools1192() {}

    private static final Map<StructureTemplatePool, ResourceLocation> NAMES = Collections.synchronizedMap(new WeakHashMap<>());

    /** Empty stand-ins of the game's own pools, by id ({@link #placeholder}). */
    private static final Map<ResourceLocation, StructureTemplatePool> PLACEHOLDERS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * An empty pool named {@code id}, standing for one of the game's own pools that a 1.19.2 mod reads from the built-in registry before a world exists
     * (the pool is the world's data in 1.21.1). One per id; it falls back to the empty pool.
     */
    static StructureTemplatePool placeholder(ResourceLocation id) {
        return PLACEHOLDERS.computeIfAbsent(id, k -> {
            StructureTemplatePool pool = new StructureTemplatePool(fallback(net.minecraft.data.worldgen.Pools.EMPTY.location()), List.<Pair<StructurePoolElement, Integer>>of());
            NAMES.put(pool, k);
            handedOut(pool, k);
            return pool;
        });
    }

    static boolean isPlaceholder(Object pool) {
        return pool instanceof StructureTemplatePool && PLACEHOLDERS.containsValue(pool);
    }

    private static Holder<StructureTemplatePool> fallback(ResourceLocation id) {
        // no fallback name (a copy of a pool whose fallback the mod read as null): the empty pool, 1.18.2's own default for village pools
        if (id == null) id = net.minecraft.data.worldgen.Pools.EMPTY.location();
        return BuiltinRegistries1192.reference(ResourceKey.create(Registries.TEMPLATE_POOL, id));
    }

    /** A mod pool subclass's {@code super(name, fallback, ...)}: the fallback as 1.21.1's holder (the name has no place in 1.21.1's pool). */
    public static Holder<StructureTemplatePool> fallbackHolder(ResourceLocation id) {
        return fallback(id);
    }

    /** {@code new StructureTemplatePool(name, fallback, elements, projection)}. */
    public static StructureTemplatePool newPool(ResourceLocation name, ResourceLocation fallback,
            List<Pair<Function<StructureTemplatePool.Projection, ? extends StructurePoolElement>, Integer>> elements, StructureTemplatePool.Projection projection) {
        StructureTemplatePool pool = new StructureTemplatePool(fallback(fallback), elements, projection);
        NAMES.put(pool, name);
        return pool;
    }

    /** {@code new StructureTemplatePool(name, fallback, elements)}. */
    public static StructureTemplatePool newPool(ResourceLocation name, ResourceLocation fallback, List<Pair<StructurePoolElement, Integer>> elements) {
        StructureTemplatePool pool = new StructureTemplatePool(fallback(fallback), elements);
        NAMES.put(pool, name);
        return pool;
    }

    /**
     * After a mod's pool subclass called {@code super(name, fallback, elements[, projection])}: keeps the name it gave (1.21.1's pool has no place for
     * it), so {@code getName()} and {@code Pools.register(pool)} work for subclasses as for pools the layer made.
     */
    public static void named(Object pool, Object name) {
        if (pool instanceof StructureTemplatePool p && name instanceof ResourceLocation id) NAMES.put(p, id);
    }

    /**
     * {@code StructureTemplatePool.getName()}: the name the pool was made with (by the layer or a subclass's super call); for a pool of the world's
     * data, its key in the template pool registry; the empty pool's name as the last answer (1.19.2 never answered null).
     */
    public static ResourceLocation getName(StructureTemplatePool pool) {
        ResourceLocation name = NAMES.get(pool);
        if (name != null || pool == null) return name;
        try {
            var registry = BuiltinRegistries1192.registry("TEMPLATE_POOL");
            @SuppressWarnings({"unchecked", "rawtypes"})
            ResourceLocation key = registry == null ? null : ((net.minecraft.core.Registry) registry).getKey(pool);
            if (key != null) return key;
        } catch (RuntimeException e) {
            // no registry reachable yet: the fallback below
        }
        ResourceLocation vanilla = BuiltinRegistries1192.vanillaName(pool); // one of the game's pools read before a world
        if (vanilla != null) return vanilla;
        return net.minecraft.data.worldgen.Pools.EMPTY.location();
    }

    /**
     * 1.19.2 {@code Pools.bootstrap(registry)}: registered vanilla's pools into the built-in registry and answered the empty pool. Jigsaw code copied from
     * vanilla (Structure Gel's jigsaw structures) called it at each structure start only so the pools were there; in 1.21.1 they are the world's data,
     * already loaded. Answers the registry's empty pool, or null when it has none.
     */
    public static Holder<StructureTemplatePool> bootstrap(Registry<StructureTemplatePool> registry) {
        return registry == null ? null : registry.getHolder(net.minecraft.data.worldgen.Pools.EMPTY).orElse(null);
    }

    /**
     * 1.18.2's {@code Pools.bootstrap()}: it registered the vanilla template pools and answered the empty pool (structure_gel calls it to make sure they
     * exist before it places a jigsaw). 1.21.1's pools are data, loaded with the world: the empty pool's holder of the running server, else null.
     */
    public static Holder<StructureTemplatePool> bootstrap() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        return bootstrap(server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.TEMPLATE_POOL));
    }

    /** The holder of {@code key} when the registry already holds it, else null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Holder<?> existingHolder(net.minecraft.core.Registry registry, ResourceKey key) {
        if (!registry.containsKey(key)) return null;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").debug("registerOrOverride of {} in {}: the registry's entry stays", key.location(), registry.key().location());
        return (Holder<?>) registry.getHolder(key).orElse(null);
    }

    /** {@code Pools.register(pool)}: registers the pool under its own name. */
    @SuppressWarnings("unchecked")
    public static Holder<StructureTemplatePool> register(StructureTemplatePool pool) {
        ResourceLocation name = NAMES.get(pool);
        if (name == null) throw new IllegalStateException("Legacy Connector: a template pool without a 1.19.2 name cannot be registered by name");
        return BuiltinRegistries1192.register((Registry<StructureTemplatePool>) BuiltinRegistries1192.registry("TEMPLATE_POOL"), name, pool);
    }

    // ---- registerOrOverride: a mod's elements added to a pool of the world ------------------------------------------------------------------------

    /** Elements mods added to pools that are not their own, by pool: each element as data (its references by id) and its weight. */
    private static final Map<ResourceKey<StructureTemplatePool>, List<Pair<com.google.gson.JsonElement, Integer>>> ADDITIONS = new java.util.LinkedHashMap<>();
    /**
     * The game's own elements mods left out of a pool or gave another weight, by pool: the element as data, its weight before and after. 1.14 to 1.19.2
     * mods share the weight of one of the game's houses with their own in its place (Vampirism's temples), or drop it.
     */
    private static final Map<ResourceKey<StructureTemplatePool>, List<Reweighted>> REWEIGHTED = new java.util.LinkedHashMap<>();

    record Reweighted(com.google.gson.JsonElement element, int before, int after) {}

    private static final Map<StructureTemplatePool, Boolean> APPLIED = Collections.synchronizedMap(new WeakHashMap<>());
    private static boolean listening;

    /**
     * {@code WritableRegistry.registerOrOverride(id, key, value, lifecycle)} (gone in 1.19.3). Into the built-in template pool registry, 1.19.2 mods used
     * it to put a copy of a pool with their own elements added in place of the original (Immersive Engineering's village houses: read the pool, copy
     * its elements, add the house, override). 1.21.1 pools are the world's data: the elements the copy has beyond what the registry held are added to
     * the world's pool of that key when the server starts, beside the pool's own (the way 1.21.1 mods extend village pools); a pool of the mod's own
     * (one it registered) is written again as data. Any other registry registers the value.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Holder<?> registerOrOverride(net.minecraft.core.WritableRegistry registry, java.util.OptionalInt id, ResourceKey key, Object value,
            com.mojang.serialization.Lifecycle lifecycle) {
        if (!(value instanceof StructureTemplatePool pool) || !registry.key().equals(Registries.TEMPLATE_POOL) || !BuiltinRegistries1192.isStandInKey(registry.key())) {
            // --- ATM8 client gaps: an entry the registry already holds (a dimension the mod's data pack defines, registered again in code at server
            // start) cannot be replaced in a 1.21.1 registry; the registry's entry stays, as the data's. Registering it failed the world start (pack
            // client run 27)
            Holder<?> held = existingHolder(registry, key);
            if (held != null) return held;
            // --- END ATM8 client gaps
            return BuiltinRegistries1192.register((Registry) registry, key, value);
        }
        Object existing = registry.get(key);
        // a pool a mod registered in code is overridden; a placeholder, or one of the game's pools read before a world (vanillaValue), is the world's
        // data and is extended below
        if (existing != null && !isPlaceholder(existing) && BuiltinRegistries1192.vanillaName(existing) == null)
            return BuiltinRegistries1192.register((Registry) registry, key, value);
        var ops = BuiltinRegistries1192.dataOps(com.mojang.serialization.JsonOps.INSTANCE);
        int added = 0;
        // a copy of one of the game's pools (read before a world, BuiltinRegistries1192.vanillaValue): its own elements are the world's pool's already
        Map<StructurePoolElement, Integer> own = Map.of();
        if (BuiltinRegistries1192.vanillaValue(Registries.TEMPLATE_POOL, key.location()) instanceof StructureTemplatePool vanilla) {
            own = HANDED_OUT.getOrDefault(vanilla, own);
            for (Pair<StructurePoolElement, Integer> e : rawTemplates(vanilla)) {
                if (own.containsKey(e.getFirst())) continue;
                // added in place to the pool itself: collectInPlace carries it
                own = new java.util.IdentityHashMap<>(own);
                own.put(e.getFirst(), 0);
            }
        }
        reweigh((ResourceKey<StructureTemplatePool>) key, own, pool, true);
        synchronized (ADDITIONS) {
            List<Pair<com.google.gson.JsonElement, Integer>> list = ADDITIONS.computeIfAbsent((ResourceKey<StructureTemplatePool>) key, k -> new java.util.ArrayList<>());
            for (Pair<StructurePoolElement, Integer> e : rawTemplates(pool)) {
                if (own.containsKey(e.getFirst())) continue;
                var json = StructurePoolElement.CODEC.encodeStart(ops, e.getFirst()).result();
                if (json.isEmpty()) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").warn("1.19.2 template pool element {} of {} cannot be written as data; left out", e.getFirst(), key.location());
                    continue;
                }
                list.add(Pair.of(json.get(), e.getSecond()));
                added++;
            }
            if (!listening) {
                listening = true;
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Pools1192::apply);
            }
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").debug("{} elements for template pool {} added at server start", added, key.location());
        return Holder.direct(pool);
    }

    /** The largest weight 1.21.1 reads in a pool's file (since 1.17; the smallest is 1). */
    private static final int MAX_WEIGHT = 150;

    /**
     * The pool as its file can hold it. A pool made in code could give an element any weight: it stands in the pool's list as often as that. One of more than
     * 150 is written as several entries of the same element, which make the same list; one of less than 1 was never in it.
     */
    static StructureTemplatePool writable(StructureTemplatePool pool) {
        List<Pair<StructurePoolElement, Integer>> raw = rawTemplates(pool);
        boolean fits = true;
        for (Pair<StructurePoolElement, Integer> e : raw) fits &= e.getSecond() >= 1 && e.getSecond() <= MAX_WEIGHT;
        if (fits) return pool;
        List<Pair<StructurePoolElement, Integer>> out = new java.util.ArrayList<>();
        for (Pair<StructurePoolElement, Integer> e : raw) {
            for (int left = e.getSecond(); left > 0; left -= MAX_WEIGHT) out.add(Pair.of(e.getFirst(), Math.min(left, MAX_WEIGHT)));
        }
        return new StructureTemplatePool(pool.getFallback(), out);
    }

    @SuppressWarnings("unchecked")
    static List<Pair<StructurePoolElement, Integer>> rawTemplates(StructureTemplatePool pool) {
        try {
            java.lang.reflect.Field f = StructureTemplatePool.class.getDeclaredField("rawTemplates");
            f.setAccessible(true);
            return (List<Pair<StructurePoolElement, Integer>>) f.get(pool);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("StructureTemplatePool.rawTemplates", e);
        }
    }

    // ---- elements added in place: a mod's add to the element list of one of the game's pools it read before a world ----------------------------------

    /** The game's pools handed out before a world (copies, or placeholders), with the elements each had then and their weights, by identity. */
    private static final Map<StructureTemplatePool, Map<StructurePoolElement, Integer>> HANDED_OUT = Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static final Map<StructureTemplatePool, ResourceLocation> HANDED_OUT_IDS = Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static boolean collected;

    /**
     * One of the game's pools read by id before a world exists ({@code BuiltinRegistries1192.vanillaValue}, or a {@link #placeholder}): 1.16 to 1.19.2
     * mods added their elements to it in place (its weighted list and its flat list, as 1.16's jigsaw pool was built in code and kept), where 1.21.1's
     * pool of the world is data loaded later. What the pool holds beyond its elements now is added to the world's pool of that id at server start,
     * as {@link #registerOrOverride} does for a copy put back; an element of its own left out or given another weight changes there too.
     */
    static void handedOut(StructureTemplatePool pool, ResourceLocation id) {
        HANDED_OUT.putIfAbsent(pool, weights(pool));
        HANDED_OUT_IDS.putIfAbsent(pool, id);
        synchronized (ADDITIONS) {
            if (!listening) {
                listening = true;
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Pools1192::apply);
            }
        }
    }

    /** The elements of a pool, by identity, and the weight each has in it (an element listed twice has the sum). */
    private static Map<StructurePoolElement, Integer> weights(StructureTemplatePool pool) {
        Map<StructurePoolElement, Integer> out = new java.util.IdentityHashMap<>();
        for (Pair<StructurePoolElement, Integer> e : rawTemplates(pool)) out.merge(e.getFirst(), e.getSecond(), Integer::sum);
        return out;
    }

    /**
     * The elements of {@code before} that {@code pool} no longer has, or has with another weight, into {@link #REWEIGHTED}. {@code copy}: a mod's copy of
     * the pool; one that holds none of the pool's own elements is a pool of its own making, and the game's elements stay beside it.
     */
    private static void reweigh(ResourceKey<StructureTemplatePool> key, Map<StructurePoolElement, Integer> before, StructureTemplatePool pool, boolean copy) {
        Map<StructurePoolElement, Integer> now = weights(pool);
        if (before.isEmpty() || copy && before.keySet().stream().noneMatch(now::containsKey)) return;
        int changed = 0;
        for (var e : before.entrySet()) {
            int after = now.getOrDefault(e.getKey(), 0);
            if (after == e.getValue() || e.getValue() == 0) continue;
            var json = StructurePoolElement.CODEC.encodeStart(BuiltinRegistries1192.vanillaOps(com.mojang.serialization.JsonOps.INSTANCE), e.getKey()).result();
            if (json.isEmpty()) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").warn("The game's template pool element {} of {} cannot be written as data; its weight stays",
                        e.getKey(), key.location());
                continue;
            }
            synchronized (ADDITIONS) {
                REWEIGHTED.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(new Reweighted(json.get(), e.getValue(), after));
            }
            changed++;
        }
        if (changed > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192")
                .info("{} element(s) of the game in template pool {} left out or given another weight by legacy mods", changed, key.location());
    }

    /** The elements mods added in place to the pools {@link #handedOut} gave, into {@link #ADDITIONS} (once). */
    @SuppressWarnings("unchecked")
    static void collectInPlace() {
        if (collected) return;
        collected = true;
        var ops = BuiltinRegistries1192.dataOps(com.mojang.serialization.JsonOps.INSTANCE);
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192");
        List<StructureTemplatePool> pools;
        synchronized (HANDED_OUT) {
            pools = new java.util.ArrayList<>(HANDED_OUT.keySet());
        }
        for (StructureTemplatePool pool : pools) {
            Map<StructurePoolElement, Integer> before = HANDED_OUT.get(pool);
            ResourceLocation id = HANDED_OUT_IDS.get(pool);
            int added = 0;
            reweigh(ResourceKey.create(Registries.TEMPLATE_POOL, id), before, pool, false);
            for (Pair<StructurePoolElement, Integer> e : rawTemplates(pool)) {
                if (before.containsKey(e.getFirst())) continue;
                var json = StructurePoolElement.CODEC.encodeStart(ops, e.getFirst()).result();
                if (json.isEmpty()) {
                    log.warn("Template pool element {} added to {} cannot be written as data; left out", e.getFirst(), id);
                    continue;
                }
                synchronized (ADDITIONS) {
                    ADDITIONS.computeIfAbsent(ResourceKey.create(Registries.TEMPLATE_POOL, id), k -> new java.util.ArrayList<>()).add(Pair.of(json.get(), e.getSecond()));
                }
                added++;
            }
            if (added > 0) log.info("{} element(s) legacy mods added to template pool {} before the world go into the world's pool", added, id);
        }
    }

    private static void apply(net.neoforged.neoforge.event.server.ServerAboutToStartEvent event) {
        collectInPlace();
        var access = event.getServer().registryAccess();
        Registry<StructureTemplatePool> pools = access.registryOrThrow(Registries.TEMPLATE_POOL);
        applyTo(pools::get, net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access));
    }

    /** What mods changed in the game's pools, into the pools of a world. */
    static void applyTo(Function<ResourceKey<StructureTemplatePool>, StructureTemplatePool> pools, com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops) {
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192");
        synchronized (ADDITIONS) {
            java.util.Set<ResourceKey<StructureTemplatePool>> keys = new java.util.LinkedHashSet<>(REWEIGHTED.keySet());
            keys.addAll(ADDITIONS.keySet());
            for (var key : keys) {
                List<Pair<com.google.gson.JsonElement, Integer>> additions = ADDITIONS.getOrDefault(key, List.of());
                List<Reweighted> reweighted = REWEIGHTED.getOrDefault(key, List.of());
                StructureTemplatePool pool = pools.apply(key);
                if (pool == null) {
                    log.warn("1.19.2 mods added {} elements to template pool {}, which this world does not have", additions.size(), key.location());
                    continue;
                }
                if (APPLIED.put(pool, Boolean.TRUE) != null) continue;
                try {
                    java.lang.reflect.Field raw = StructureTemplatePool.class.getDeclaredField("rawTemplates");
                    java.lang.reflect.Field flat = StructureTemplatePool.class.getDeclaredField("templates");
                    raw.setAccessible(true);
                    flat.setAccessible(true);
                    List<Pair<StructurePoolElement, Integer>> rawList = new java.util.ArrayList<>(rawTemplates(pool));
                    @SuppressWarnings("unchecked")
                    it.unimi.dsi.fastutil.objects.ObjectArrayList<StructurePoolElement> templates = (it.unimi.dsi.fastutil.objects.ObjectArrayList<StructurePoolElement>) flat.get(pool);
                    for (Reweighted change : reweighted) reweigh(key.location(), change, rawList, ops);
                    for (Pair<com.google.gson.JsonElement, Integer> add : additions) {
                        var element = StructurePoolElement.CODEC.parse(ops, add.getFirst());
                        if (element.result().isEmpty()) {
                            log.warn("A 1.19.2 element for template pool {} does not read back: {}", key.location(), element.error().map(Object::toString).orElse("?"));
                            continue;
                        }
                        rawList.add(Pair.of(element.result().get(), add.getSecond()));
                    }
                    Map<StructurePoolElement, Integer> before = weights(pool);
                    raw.set(pool, List.copyOf(rawList));
                    carryOver(before, rawList, templates);
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    log.warn("Elements of 1.19.2 mods could not be added to template pool {}: {}", key.location(), ex.toString());
                }
            }
        }
    }

    /**
     * Brings the list the game chooses from ({@code templates}, an element once per weight) to the new weights. Only elements whose weight changed are
     * touched: other mods add to or take from this list alone, which the weighted list does not show.
     */
    private static void carryOver(Map<StructurePoolElement, Integer> before, List<Pair<StructurePoolElement, Integer>> now, List<StructurePoolElement> templates) {
        Map<StructurePoolElement, Integer> change = new java.util.IdentityHashMap<>();
        List<StructurePoolElement> order = new java.util.ArrayList<>(); // elements that are new or weigh more, as they stand in the pool
        for (var entry : now) {
            if (change.merge(entry.getFirst(), entry.getSecond(), Integer::sum) == (int) entry.getSecond()) order.add(entry.getFirst());
        }
        before.forEach((element, weight) -> change.merge(element, -weight, Integer::sum));
        for (int k = templates.size() - 1; k >= 0; k--) {
            Integer left = change.get(templates.get(k));
            if (left == null || left >= 0) continue;
            change.put(templates.remove(k), left + 1);
        }
        for (StructurePoolElement element : order) {
            int more = change.getOrDefault(element, 0);
            if (more <= 0) continue;
            change.put(element, 0);
            int last = templates.size() - 1;
            while (last >= 0 && templates.get(last) != element) last--;
            templates.addAll(last < 0 ? templates.size() : last + 1, Collections.nCopies(more, element));
        }
    }

    /**
     * One of the game's elements in a world's pool: left out when the mod left it out, else its weight changed by as much as the mod changed it (never
     * below 1), so what a data pack or another mod did to it stays. An element the world's pool does not have is left alone.
     */
    private static void reweigh(ResourceLocation id, Reweighted change, List<Pair<StructurePoolElement, Integer>> rawList,
            com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops) {
        List<Integer> matches = new java.util.ArrayList<>();
        int total = 0;
        for (int i = 0; i < rawList.size(); i++) {
            var entry = rawList.get(i);
            if (StructurePoolElement.CODEC.encodeStart(ops, entry.getFirst()).result().map(change.element()::equals).orElse(false)) {
                matches.add(i);
                total += entry.getSecond();
            }
        }
        if (matches.isEmpty()) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").info("Template pool {} of this world has no {}: nothing to change", id, change.element());
            return;
        }
        int delta = change.after() == 0 ? -total : Math.max(1 - total, change.after() - change.before());
        // Apply the delta once to the total; a data pack can list the same element on several rows.
        for (int j = matches.size() - 1; j >= 0 && delta != 0; j--) {
            int i = matches.get(j);
            var entry = rawList.get(i);
            int adjustment = Math.max(-entry.getSecond(), delta);
            int weight = entry.getSecond() + adjustment;
            if (weight == 0) rawList.remove(i);
            else rawList.set(i, Pair.of(entry.getFirst(), weight));
            delta -= adjustment;
        }
    }
}
