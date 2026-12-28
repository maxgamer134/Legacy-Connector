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
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * Template pools of 1.18.2 / 1.19.2 jars (forward stage C): a pool carried its own name and its fallback's name, and {@code Pools.register(pool)}
 * registered it under that name. 1.19.3 gave the pool a fallback holder and no name (the registry key is the name). The layer keeps the name of each
 * pool it makes for the register call.
 */
public final class Pools1192 {
    private Pools1192() {}

    private static final Map<StructureTemplatePool, Identifier> NAMES = Collections.synchronizedMap(new WeakHashMap<>());

    /** Empty stand-ins of the game's own pools, by id ({@link #placeholder}). */
    private static final Map<Identifier, StructureTemplatePool> PLACEHOLDERS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * An empty pool named {@code id}, standing for one of the game's own pools that a 1.19.2 mod reads from the built-in registry before a world exists
     * (the pool is the world's data in 1.21.1). One per id; it falls back to the empty pool.
     */
    static StructureTemplatePool placeholder(Identifier id) {
        return PLACEHOLDERS.computeIfAbsent(id, k -> {
            StructureTemplatePool pool = new StructureTemplatePool(fallback(net.minecraft.data.worldgen.Pools.EMPTY.identifier()), List.<Pair<StructurePoolElement, Integer>>of());
            NAMES.put(pool, k);
            handedOut(pool, k);
            return pool;
        });
    }

    static boolean isPlaceholder(Object pool) {
        return pool instanceof StructureTemplatePool && PLACEHOLDERS.containsValue(pool);
    }

    private static Holder<StructureTemplatePool> fallback(Identifier id) {
        // no fallback name (a copy of a pool whose fallback the mod read as null): the empty pool, 1.18.2's own default for village pools
        if (id == null) id = net.minecraft.data.worldgen.Pools.EMPTY.identifier();
        return BuiltinRegistries1192.reference(ResourceKey.create(Registries.TEMPLATE_POOL, id));
    }

    /** A mod pool subclass's {@code super(name, fallback, ...)}: the fallback as 1.21.1's holder (the name has no place in 1.21.1's pool). */
    public static Holder<StructureTemplatePool> fallbackHolder(Identifier id) {
        return fallback(id);
    }

    /** {@code new StructureTemplatePool(name, fallback, elements, projection)}. */
    public static StructureTemplatePool newPool(Identifier name, Identifier fallback,
            List<Pair<Function<StructureTemplatePool.Projection, ? extends StructurePoolElement>, Integer>> elements, StructureTemplatePool.Projection projection) {
        StructureTemplatePool pool = new StructureTemplatePool(fallback(fallback), elements, projection);
        NAMES.put(pool, name);
        return pool;
    }

    /** {@code new StructureTemplatePool(name, fallback, elements)}. */
    public static StructureTemplatePool newPool(Identifier name, Identifier fallback, List<Pair<StructurePoolElement, Integer>> elements) {
        StructureTemplatePool pool = new StructureTemplatePool(fallback(fallback), elements);
        NAMES.put(pool, name);
        return pool;
    }

    /**
     * After a mod's pool subclass called {@code super(name, fallback, elements[, projection])}: keeps the name it gave (1.21.1's pool has no place for
     * it), so {@code getName()} and {@code Pools.register(pool)} work for subclasses as for pools the layer made.
     */
    public static void named(Object pool, Object name) {
        if (pool instanceof StructureTemplatePool p && name instanceof Identifier id) NAMES.put(p, id);
    }

    /**
     * {@code StructureTemplatePool.getName()}: the name the pool was made with (by the layer or a subclass's super call); for a pool of the world's
     * data, its key in the template pool registry; the empty pool's name as the last answer (1.19.2 never answered null).
     */
    public static Identifier getName(StructureTemplatePool pool) {
        Identifier name = NAMES.get(pool);
        if (name != null || pool == null) return name;
        try {
            var registry = BuiltinRegistries1192.registry("TEMPLATE_POOL");
            @SuppressWarnings({"unchecked", "rawtypes"})
            Identifier key = registry == null ? null : ((net.minecraft.core.Registry) registry).getKey(pool);
            if (key != null) return key;
        } catch (RuntimeException e) {
            // no registry reachable yet: the fallback below
        }
        Identifier vanilla = BuiltinRegistries1192.vanillaName(pool); // one of the game's pools read before a world
        if (vanilla != null) return vanilla;
        return net.minecraft.data.worldgen.Pools.EMPTY.identifier();
    }

    /**
     * 1.19.2 {@code Pools.bootstrap(registry)}: registered vanilla's pools into the built-in registry and answered the empty pool. Jigsaw code copied from
     * vanilla (Structure Gel's jigsaw structures) called it at each structure start only so the pools were there; in 1.21.1 they are the world's data,
     * already loaded. Answers the registry's empty pool, or null when it has none.
     */
    public static Holder<StructureTemplatePool> bootstrap(Registry<StructureTemplatePool> registry) {
        return registry == null ? null : registry.get(net.minecraft.data.worldgen.Pools.EMPTY).orElse(null);
    }

    /**
     * 1.18.2's {@code Pools.bootstrap()}: it registered the vanilla template pools and answered the empty pool (structure_gel calls it to make sure they
     * exist before it places a jigsaw). 1.21.1's pools are data, loaded with the world: the empty pool's holder of the running server, else null.
     */
    public static Holder<StructureTemplatePool> bootstrap() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        return bootstrap(server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.TEMPLATE_POOL));
    }

    /** The holder of {@code key} when the registry already holds it, else null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Holder<?> existingHolder(net.minecraft.core.Registry registry, ResourceKey key) {
        if (!registry.containsKey(key)) return null;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").debug("registerOrOverride of {} in {}: the registry's entry stays", key.identifier(), registry.key().identifier());
        return (Holder<?>) registry.get(key).orElse(null);
    }

    /** {@code Pools.register(pool)}: registers the pool under its own name. */
    @SuppressWarnings("unchecked")
    public static Holder<StructureTemplatePool> register(StructureTemplatePool pool) {
        Identifier name = NAMES.get(pool);
        if (name == null) throw new IllegalStateException("Legacy Connector: a template pool without a 1.19.2 name cannot be registered by name");
        return BuiltinRegistries1192.register((Registry<StructureTemplatePool>) BuiltinRegistries1192.registry("TEMPLATE_POOL"), name, pool);
    }

    // ---- registerOrOverride: a mod's elements added to a pool of the world ------------------------------------------------------------------------

    /** Elements mods added to pools that are not their own, by pool: each element as data (its references by id) and its weight. */
    private static final Map<ResourceKey<StructureTemplatePool>, List<Pair<com.google.gson.JsonElement, Integer>>> ADDITIONS = new java.util.LinkedHashMap<>();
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
        Object existing = registry.getValue(key);
        // a pool a mod registered in code is overridden; a placeholder, or one of the game's pools read before a world (vanillaValue), is the world's
        // data and is extended below
        if (existing != null && !isPlaceholder(existing) && BuiltinRegistries1192.vanillaName(existing) == null)
            return BuiltinRegistries1192.register((Registry) registry, key, value);
        var ops = BuiltinRegistries1192.dataOps(com.mojang.serialization.JsonOps.INSTANCE);
        int added = 0;
        // a copy of one of the game's pools (read before a world, BuiltinRegistries1192.vanillaValue): its own elements are the world's pool's already
        java.util.Set<StructurePoolElement> own = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (BuiltinRegistries1192.vanillaValue(Registries.TEMPLATE_POOL, key.identifier()) instanceof StructureTemplatePool vanilla) {
            for (Pair<StructurePoolElement, Integer> e : rawTemplates(vanilla)) own.add(e.getFirst());
        }
        synchronized (ADDITIONS) {
            List<Pair<com.google.gson.JsonElement, Integer>> list = ADDITIONS.computeIfAbsent((ResourceKey<StructureTemplatePool>) key, k -> new java.util.ArrayList<>());
            for (Pair<StructurePoolElement, Integer> e : rawTemplates(pool)) {
                if (own.contains(e.getFirst())) continue;
                var json = StructurePoolElement.CODEC.encodeStart(ops, e.getFirst()).result();
                if (json.isEmpty()) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").warn("1.19.2 template pool element {} of {} cannot be written as data; left out", e.getFirst(), key.identifier());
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
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192").debug("{} elements for template pool {} added at server start", added, key.identifier());
        return Holder.direct(pool);
    }

    @SuppressWarnings("unchecked")
    private static List<Pair<StructurePoolElement, Integer>> rawTemplates(StructureTemplatePool pool) {
        try {
            java.lang.reflect.Field f = StructureTemplatePool.class.getDeclaredField("rawTemplates");
            f.setAccessible(true);
            return (List<Pair<StructurePoolElement, Integer>>) f.get(pool);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("StructureTemplatePool.rawTemplates", e);
        }
    }

    // ---- elements added in place: a mod's add to the element list of one of the game's pools it read before a world ----------------------------------

    /** The game's pools handed out before a world (copies, or placeholders), with the elements each had then, by identity. */
    private static final Map<StructureTemplatePool, java.util.Set<StructurePoolElement>> HANDED_OUT = Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static final Map<StructureTemplatePool, Identifier> HANDED_OUT_IDS = Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static boolean collected;

    /**
     * One of the game's pools read by id before a world exists ({@code BuiltinRegistries1192.vanillaValue}, or a {@link #placeholder}): 1.16 to 1.19.2
     * mods added their elements to it in place (its weighted list and its flat list, as 1.16's jigsaw pool was built in code and kept), where 1.21.1's
     * pool of the world is data loaded later. What the pool holds beyond its elements now is added to the world's pool of that id at server start,
     * as {@link #registerOrOverride} does for a copy put back.
     */
    static void handedOut(StructureTemplatePool pool, Identifier id) {
        java.util.Set<StructurePoolElement> now = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Pair<StructurePoolElement, Integer> e : rawTemplates(pool)) now.add(e.getFirst());
        HANDED_OUT.putIfAbsent(pool, now);
        HANDED_OUT_IDS.putIfAbsent(pool, id);
        synchronized (ADDITIONS) {
            if (!listening) {
                listening = true;
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Pools1192::apply);
            }
        }
    }

    /** The elements mods added in place to the pools {@link #handedOut} gave, into {@link #ADDITIONS} (once). */
    @SuppressWarnings("unchecked")
    private static void collectInPlace() {
        if (collected) return;
        collected = true;
        var ops = BuiltinRegistries1192.dataOps(com.mojang.serialization.JsonOps.INSTANCE);
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192");
        List<StructureTemplatePool> pools;
        synchronized (HANDED_OUT) {
            pools = new java.util.ArrayList<>(HANDED_OUT.keySet());
        }
        for (StructureTemplatePool pool : pools) {
            java.util.Set<StructurePoolElement> before = HANDED_OUT.get(pool);
            Identifier id = HANDED_OUT_IDS.get(pool);
            int added = 0;
            for (Pair<StructurePoolElement, Integer> e : rawTemplates(pool)) {
                if (before.contains(e.getFirst())) continue;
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
        Registry<StructureTemplatePool> pools = access.lookupOrThrow(Registries.TEMPLATE_POOL);
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pools1192");
        synchronized (ADDITIONS) {
            for (var e : ADDITIONS.entrySet()) {
                StructureTemplatePool pool = pools.getValue(e.getKey());
                if (pool == null) {
                    log.warn("1.19.2 mods added {} elements to template pool {}, which this world does not have", e.getValue().size(), e.getKey().identifier());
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
                    for (Pair<com.google.gson.JsonElement, Integer> add : e.getValue()) {
                        var element = StructurePoolElement.CODEC.parse(ops, add.getFirst());
                        if (element.result().isEmpty()) {
                            log.warn("A 1.19.2 element for template pool {} does not read back: {}", e.getKey().identifier(), element.error().map(Object::toString).orElse("?"));
                            continue;
                        }
                        rawList.add(Pair.of(element.result().get(), add.getSecond()));
                        for (int i = 0; i < add.getSecond(); i++) templates.add(element.result().get());
                    }
                    raw.set(pool, List.copyOf(rawList));
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    log.warn("Elements of 1.19.2 mods could not be added to template pool {}: {}", e.getKey().identifier(), ex.toString());
                }
            }
        }
    }
}
