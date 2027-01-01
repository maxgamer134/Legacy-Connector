package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.19.2's {@code net.minecraft.data.BuiltinRegistries}: the registries of world generation objects built in code (biomes, features, structures,
 * template pools, noise settings...). 1.19.3 made world generation data only: the registries are built from data packs for each world and there is
 * no static one to read. A mod's read of {@code BuiltinRegistries.BIOME} and the like gets a stand-in registry under the same registry key:
 * <ul>
 *   <li>its {@code key()} is the registry key (most reads only build a {@code ResourceKey} with it);</li>
 *   <li>lookups, tags and iteration answer from the world's registry of that key while a world is loaded (the server's, or on a client the
 *       connection's), else from what mods registered into it so far;</li>
 *   <li>an object registered into it ({@code BuiltinRegistries.register}, {@code Registry.register}) becomes a file of the layer's data pack under
 *       its id ({@link WorldgenData1192}), the way a 1.21.1 mod ships it, so the world's registry gets it and data (biome modifiers, other
 *       features, structure sets) finds it by id; the code keeps a holder of the same object.</li>
 * </ul>
 * {@code BuiltinRegistries.ACCESS} is likewise the loaded world's registry access, answering these stand-ins for the world generation keys
 * before a world exists.
 */
public final class BuiltinRegistries1192 {
    private BuiltinRegistries1192() {
    }

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.19.2");

    /**
     * The 1.19.2 field names and the registry keys of 1.21.1, in the order the world generation register events go out
     * ({@code RegisterOrder1201}): every registry after the ones its objects refer to (features before the biomes that carry them, biomes and
     * template pools before the structures that name them, structures before their sets, noises and density functions before the noise settings),
     * so an object registered at its event finds what it reads by key, as on Forge 1.19.2, where vanilla's bootstrap had filled the registries in
     * that order. A fixed order: {@code Map.of} iterates in a different order on each start.
     */
    private static final Map<String, ResourceKey<? extends Registry<?>>> KEYS = ordered(
            "DIMENSION_TYPE", Registries.DIMENSION_TYPE,
            "CONFIGURED_CARVER", Registries.CONFIGURED_CARVER,
            "CONFIGURED_FEATURE", Registries.CONFIGURED_FEATURE,
            "PLACED_FEATURE", Registries.PLACED_FEATURE,
            "BIOME", Registries.BIOME,
            "PROCESSOR_LIST", Registries.PROCESSOR_LIST,
            "TEMPLATE_POOL", Registries.TEMPLATE_POOL,
            "STRUCTURES", Registries.STRUCTURE,
            "STRUCTURE_SETS", Registries.STRUCTURE_SET,
            "NOISE", Registries.NOISE,
            "DENSITY_FUNCTION", Registries.DENSITY_FUNCTION,
            "NOISE_GENERATOR_SETTINGS", Registries.NOISE_SETTINGS,
            "WORLD_PRESET", Registries.WORLD_PRESET,
            "FLAT_LEVEL_GENERATOR_PRESET", Registries.FLAT_LEVEL_GENERATOR_PRESET,
            "CHAT_TYPE", Registries.CHAT_TYPE);

    @SuppressWarnings("unchecked")
    private static Map<String, ResourceKey<? extends Registry<?>>> ordered(Object... pairs) {
        Map<String, ResourceKey<? extends Registry<?>>> out = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], (ResourceKey<? extends Registry<?>>) pairs[i + 1]);
        return java.util.Collections.unmodifiableMap(out);
    }

    private static final Map<ResourceKey<?>, Registry<?>> STAND_INS = new ConcurrentHashMap<>();
    private static volatile RegistryAccess access;

    /** A static field of 1.19.2's {@code BuiltinRegistries} by name: the stand-in registry, or the registry of registries for {@code REGISTRY}. */
    public static Registry<?> registry(String field) {
        ResourceKey<? extends Registry<?>> key = KEYS.get(field);
        if (key == null) {
            if (field.equals("REGISTRY")) return root();
            LOG.warn("1.19.2 BuiltinRegistries.{} has no 1.21.1 counterpart; the registry of registries stands in for it", field);
            return BuiltInRegistries.REGISTRY;
        }
        return standIn(key);
    }

    private static volatile Registry<?> root;

    /**
     * {@code BuiltinRegistries.REGISTRY}: the registry of the registries above. Libraries look a registry up by id in {@code Registry.REGISTRY}
     * first and fall back to this one, so a lookup here also finds every registry that is data driven in 1.21.1 and missing from the static
     * registry of registries ({@link #rootExtra}); everything else is {@code BuiltInRegistries.REGISTRY}'s.
     */
    static Registry<?> root() {
        Registry<?> r = root;
        if (r == null) {
            synchronized (BuiltinRegistries1192.class) {
                if (root == null) root = (Registry<?>) Proxy.newProxyInstance(Registry.class.getClassLoader(), new Class<?>[] {Registry.class}, new RootHandler());
                r = root;
            }
        }
        return r;
    }

    /**
     * The registries a root lookup answers beyond the static registry of registries: those whose static field the layer already answers with a
     * view of its own (enchantments, painting variants, banner patterns: a lookup by id gets the same object as the field read), then every data
     * driven registry of 1.21.1 (world generation, dimension types, damage types, trims, jukebox songs, wolf variants, chat types...) as a
     * stand-in that answers from the loaded world's registry.
     */
    static Registry<?> rootExtra(ResourceLocation id) {
        if (id == null || BuiltInRegistries.REGISTRY.containsKey(id)) return null;
        if (id.equals(Registries.ENCHANTMENT.location())) return org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.enchantmentRegistry();
        if (id.equals(Registries.PAINTING_VARIANT.location())) return org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.paintingVariants();
        if (id.equals(Registries.BANNER_PATTERN.location())) return org.kylebeep.legacyconnector.v1_20_1.migrate.Round4Compat.bannerPatternRegistry();
        ResourceKey<? extends Registry<?>> key = dataDriven().get(id);
        if (key != null) return standIn(key);
        RegistryAccess world = worldAccess();
        if (world != null) {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Optional<? extends Registry<?>> found = world.registry((ResourceKey) ResourceKey.createRegistryKey(id));
            if (found.isPresent()) return found.get();
        }
        return null;
    }

    private static volatile Map<ResourceLocation, ResourceKey<? extends Registry<?>>> dataDriven;

    /** The registry keys of 1.21.1's data driven registries (loaded per world from data packs), by id. */
    static Map<ResourceLocation, ResourceKey<? extends Registry<?>>> dataDriven() {
        Map<ResourceLocation, ResourceKey<? extends Registry<?>>> m = dataDriven;
        if (m == null) {
            Map<ResourceLocation, ResourceKey<? extends Registry<?>>> out = new java.util.LinkedHashMap<>();
            for (var list : List.of(net.minecraft.resources.RegistryDataLoader.WORLDGEN_REGISTRIES, net.minecraft.resources.RegistryDataLoader.DIMENSION_REGISTRIES)) {
                for (var data : list) out.put(data.key().location(), data.key());
            }
            for (ResourceKey<? extends Registry<?>> key : KEYS.values()) out.putIfAbsent(key.location(), key);
            dataDriven = m = java.util.Collections.unmodifiableMap(out);
        }
        return m;
    }

    private static final class RootHandler implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if (name.equals("equals") && method.getParameterCount() == 1) return proxy == args[0];
            if (name.equals("hashCode") && method.getParameterCount() == 0) return System.identityHashCode(proxy);
            if (name.equals("toString") && method.getParameterCount() == 0) return "LegacyBuiltinRegistries[root]";
            if (args != null && args.length == 1 && (name.equals("get") || name.equals("getOptional") || name.equals("containsKey"))) {
                ResourceLocation id = args[0] instanceof ResourceLocation rl ? rl
                        : args[0] instanceof ResourceKey<?> k && k.registry().equals(Registries.ROOT_REGISTRY_NAME) ? k.location() : null;
                Registry<?> extra = rootExtra(id);
                if (extra != null) {
                    if (name.equals("containsKey")) return Boolean.TRUE;
                    return name.equals("getOptional") ? Optional.of(extra) : extra;
                }
            }
            return call(method, BuiltInRegistries.REGISTRY, args);
        }
    }

    /** {@code BuiltinRegistries.ACCESS} (and {@code RegistryAccess.BUILTIN}'s value): a {@link RegistryAccess.Frozen}, as 1.19.2's was. */
    public static RegistryAccess access() {
        RegistryAccess a = access;
        if (a == null) {
            synchronized (BuiltinRegistries1192.class) {
                if (access == null) {
                    access = (RegistryAccess) Proxy.newProxyInstance(RegistryAccess.class.getClassLoader(), new Class<?>[] {RegistryAccess.Frozen.class}, new AccessHandler());
                }
                a = access;
            }
        }
        return a;
    }

    /** {@code BuiltinRegistries.register(registry, name, value)} (and {@code registerExact}): {@code name} is a resource location string. */
    public static <T> Holder<T> register(Registry<T> registry, String name, T value) {
        return register(registry, ResourceLocation.parse(name), value);
    }

    /** {@code BuiltinRegistries.register(registry, id, value)}. */
    public static <T> Holder<T> register(Registry<T> registry, ResourceLocation id, T value) {
        return register(registry, ResourceKey.create(registry.key(), id), value);
    }

    /** {@code BuiltinRegistries.register(registry, key, value)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> Holder<T> register(Registry<T> registry, ResourceKey<T> key, T value) {
        // a 1.16 biome built in code: its depth and scale (recorded by its builder) now have an id, for the approximated 1.16 terrain
        org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.named(key.location(), value);
        if (registry instanceof WritableRegistry<T> writable) {
            try {
                return writable.register(key, legacyconnector.v1_20_1.ForgeApi1201.registryEntry(registry, value), RegistrationInfo.BUILT_IN);
            } catch (IllegalStateException e) {
                if (!String.valueOf(e.getMessage()).contains("frozen")) throw e;
                // Forge's registries were open while mods constructed; NeoForge's are frozen until their RegisterEvent: the entry goes in there, and the
                // holder binds when it does. After that event (EvilCraft registers its structure piece type once its structure type is registered,
                // after the piece registry's event) waiting would leave the entry unbound for good, so the registry takes it now
                if (!legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper.deferIfPending(registry.key(), key.location(), value)) {
                    org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(registry, key.location(), value);
                    return registry.getHolderOrThrow(key);
                }
                return net.neoforged.neoforge.registries.DeferredHolder.create((ResourceKey) registry.key(), key.location());
            }
        }
        if (KEYS.containsValue(registry.key())) return register((Registry<T>) standIn(registry.key()), key, value);
        // a registry of the world (data driven in 1.21.1, read only once loaded): the object becomes a file of the layer's data pack, which the
        // world's registry reads on the next reload, as a 1.21.1 mod ships it
        WorldgenData1192.other(registry.key(), key.location(), value);
        return Holder.direct(value);
    }

    /** The holder a mod's code registration gave {@code value} in the stand-in of {@code key} before a world (by its id), if it has one. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> Optional<Holder<T>> registeredHolder(ResourceKey<? extends Registry<T>> key, T value) {
        if (!KEYS.containsValue(key) || value == null) return Optional.empty();
        MappedRegistry<T> local = local((ResourceKey) key);
        synchronized (local) {
            return local.getResourceKey(value).flatMap(local::getHolder).map(h -> (Holder<T>) h);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static <T> Registry<T> standIn(ResourceKey<? extends Registry<?>> key) {
        return (Registry<T>) STAND_INS.computeIfAbsent(key, k -> (Registry) Proxy.newProxyInstance(Registry.class.getClassLoader(),
                new Class<?>[] {WritableRegistry.class}, new StandInHandler((ResourceKey) k)));
    }

    /** The registry stand-in's own registry of what mods registered into it (the stand-in proxies it). */
    @SuppressWarnings("unchecked")
    private static <T> MappedRegistry<T> local(ResourceKey<? extends Registry<?>> key) {
        return (MappedRegistry<T>) ((StandInHandler) Proxy.getInvocationHandler(standIn(key))).local;
    }

    /** The registry of what mods registered in code whose holders {@code owner} owns, or null. A stand-in itself answers with the world's owner in a world. */
    static Registry<?> registeredWith(HolderOwner<?> owner) {
        for (Registry<?> r : standIns().values()) {
            MappedRegistry<Object> local = local(r.key());
            if (local.holderOwner() == owner) return local;
        }
        return null;
    }

    /**
     * 1.19.2's built-in world generation registries, each with its stand-in. Forge 1.19.2 posted a {@code RegisterEvent} for each of them
     * ({@code ForgeRegistries.BIOMES} among them); NeoForge 1.21.1 posts none, since they are data now.
     */
    /** The ids mods registered in code into the stand-in of {@code key} so far (diagnostics). */
    public static java.util.Set<ResourceLocation> registeredIds(ResourceKey<? extends Registry<?>> key) {
        return new java.util.TreeSet<>(local(key).keySet());
    }

    private static volatile net.minecraft.core.HolderLookup.Provider vanilla;
    private static volatile boolean vanillaFailed;

    /**
     * Whether a world generation id exists while no world is loaded (Forge's {@code ForgeRegistries.BIOMES.containsKey} at registration time, where
     * 1.16-1.19 mods check a biome before naming it): an entry a mod registered in code so far, or one of the game's own (its worldgen bootstrap).
     * Null for a registry that is not one of 1.19.2's built-in world generation registries.
     */
    public static Boolean containsBeforeWorld(ResourceKey<? extends Registry<?>> key, ResourceLocation id) {
        if (id == null || !KEYS.containsValue(key)) return null;
        if (local(key).containsKey(id)) return true;
        net.minecraft.core.HolderLookup.Provider v = vanilla;
        if (v == null && !vanillaFailed) {
            synchronized (BuiltinRegistries1192.class) {
                if (vanilla == null && !vanillaFailed) {
                    try {
                        vanilla = net.minecraft.data.registries.VanillaRegistries.createLookup();
                    } catch (RuntimeException | LinkageError e) {
                        vanillaFailed = true;
                        LOG.warn("The game's own world generation entries could not be built; a registry query before the world answers only mods' entries", e);
                    }
                }
                v = vanilla;
            }
        }
        if (v == null) return false;
        @SuppressWarnings({"unchecked", "rawtypes"})
        var lookup = v.lookup((ResourceKey) key);
        return lookup.isPresent() && ((net.minecraft.core.HolderLookup.RegistryLookup<?>) lookup.get()).get(ResourceKey.create((ResourceKey) key, id)).isPresent();
    }

    /**
     * A world generation entry by id while no world is loaded (Forge's {@code ForgeRegistries.BIOMES.getValue} at registration time): one a mod registered
     * in code so far, else the game's own. Null when there is none, or for a registry that is not one of 1.19.2's built-in world generation registries.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object getBeforeWorld(ResourceKey<? extends Registry<?>> key, ResourceLocation id) {
        if (id == null || !KEYS.containsValue(key)) return null;
        Object own = local(key).get(id);
        if (own != null) return own;
        if (!Boolean.TRUE.equals(containsBeforeWorld(key, id))) return null;
        var lookup = vanilla.lookup((ResourceKey) key);
        return lookup.isPresent() ? ((net.minecraft.core.HolderLookup.RegistryLookup<?>) lookup.get()).get(ResourceKey.create((ResourceKey) key, id))
                .map(h -> ((Holder<?>) h).value()).orElse(null) : null;
    }

    /**
     * A world generation entry's number while no world is loaded (Forge's {@code getID} at registration time; 1.16 layers keyed biomes by it): its
     * place in the mod entries registered so far, -1 for any other (the game's numbers come with the world).
     */
    @SuppressWarnings("unchecked")
    public static int idBeforeWorld(ResourceKey<? extends Registry<?>> key, Object value) {
        if (value == null || !KEYS.containsValue(key)) return -1;
        return ((MappedRegistry<Object>) (MappedRegistry<?>) local(key)).getId(value);
    }

    /** The id of the mod entry with a number of {@link #idBeforeWorld} (null for any other number). */
    public static ResourceLocation keyBeforeWorld(ResourceKey<? extends Registry<?>> key, int number) {
        Object value = KEYS.containsValue(key) ? local(key).byId(number) : null;
        return value == null ? null : keyBeforeWorld(key, value);
    }

    /** The id of a mod entry registered in code before any world, or of one of the game's own handed out by then (null for any other value). */
    @SuppressWarnings("unchecked")
    public static ResourceLocation keyBeforeWorld(ResourceKey<? extends Registry<?>> key, Object value) {
        if (value == null || !KEYS.containsValue(key)) return null;
        ResourceLocation own = ((MappedRegistry<Object>) (MappedRegistry<?>) local(key)).getKey(value);
        return own != null ? own : bootstrapName(key, value);
    }

    public static Map<ResourceKey<? extends Registry<?>>, Registry<?>> standIns() {
        Map<ResourceKey<? extends Registry<?>>, Registry<?>> all = new java.util.LinkedHashMap<>();
        for (ResourceKey<? extends Registry<?>> key : KEYS.values()) all.put(key, standIn(key));
        return all;
    }

    /** Whether {@code registry} is the stand-in of one of 1.19.2's built-in world generation registries. */
    public static boolean isStandIn(Registry<?> registry) {
        return registry != null && STAND_INS.get(registry.key()) == registry;
    }

    /** The place of {@code key} in the dependency order of the world generation registries ({@link #KEYS}); other registries come after them all. */
    static int order(ResourceKey<?> key) {
        int i = 0;
        for (ResourceKey<? extends Registry<?>> k : KEYS.values()) {
            if (k.equals(key)) return i;
            i++;
        }
        return i;
    }

    /** Whether {@code key} is one of 1.19.2's built-in world generation registries (a stand-in exists for it). */
    public static boolean isStandInKey(ResourceKey<?> key) {
        return KEYS.containsValue(key);
    }

    /**
     * References by key into a stand-in registry before a world exists (1.19.2's vanilla builders read the built-in registries that way): the
     * holder a mod registered under that key, else a reference of the stand-in's owner that is written by id when the object becomes data, the
     * way 1.19.2 named it in a data file. Its value stays unknown to code (it is the world's object, not loaded yet).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static <T> HolderGetter<T> referenceLookup(ResourceKey<? extends Registry<? extends T>> key) {
        MappedRegistry<T> local = local((ResourceKey) key);
        return new HolderGetter<>() {
            @Override
            public Optional<Holder.Reference<T>> get(ResourceKey<T> id) {
                synchronized (local) {
                    Optional<Holder.Reference<T>> registered = local.getHolder(id);
                    if (registered.isPresent() && registered.get().isBound()) return registered;
                }
                Holder.Reference<T> reference = Holder.Reference.createStandAlone(local.holderOwner(), id);
                bindVanilla(reference, key, id);
                return Optional.of(reference);
            }

            @Override
            public Optional<HolderSet.Named<T>> get(TagKey<T> tag) {
                return Optional.of(HolderSet.emptyNamed(local.holderOwner(), tag));
            }
        };
    }

    private static volatile net.minecraft.core.HolderLookup.Provider vanillaData;
    private static volatile boolean vanillaDataFailed;
    private static volatile java.lang.reflect.Method bindValue;

    /**
     * A reference to one of the game's own entries ({@code minecraft:patch_grass_jungle} through 1.19.2's {@code VegetationFeatures} holder) gets the
     * game's own value: 1.18.2/1.19.2 built these in code, so a mod could read {@code .value()} while it loaded (a mod's placed feature made from a vanilla
     * configured feature in a static initializer); here they are data, and an unbound reference threw "Trying to access unbound value". The value comes
     * from the game's worldgen bootstrap ({@link net.minecraft.data.registries.VanillaRegistries}, the objects 1.21.1 ships); the reference is still
     * written by id, so a world reads its own entry.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> void bindVanilla(Holder.Reference<T> reference, ResourceKey<? extends Registry<? extends T>> registry, ResourceKey<T> id) {
        if (id.location() == null || !id.location().getNamespace().equals("minecraft") || vanillaDataFailed) return;
        try {
            net.minecraft.core.HolderLookup.Provider data = vanillaLookup();
            Optional<? extends net.minecraft.core.HolderLookup.RegistryLookup<T>> lookup = data.lookup((ResourceKey) registry);
            if (lookup.isEmpty()) return;
            Optional<Holder.Reference<T>> vanilla = lookup.get().get(id);
            if (vanilla.isEmpty() || !vanilla.get().isBound()) return;
            java.lang.reflect.Method bind = bindValue;
            if (bind == null) {
                bind = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
                bind.setAccessible(true);
                bindValue = bind;
            }
            bind.invoke(reference, vanilla.get().value());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            vanillaDataFailed = true;
            LOG.warn("The game's own world generation entries could not be bound for 1.18.2/1.19.2 holder reads; they stay unbound", e);
        }
    }

    /** Ops that write the game's own objects {@link #vanillaValue} handed out: their holders belong to that lookup, not to the stand-in registries. */
    static <J> com.mojang.serialization.DynamicOps<J> vanillaOps(com.mojang.serialization.DynamicOps<J> ops) {
        return vanillaLookup().createSerializationContext(ops);
    }

    private static net.minecraft.core.HolderLookup.Provider vanillaLookup() {
        net.minecraft.core.HolderLookup.Provider data = vanillaData;
        if (data == null) {
            synchronized (BuiltinRegistries1192.class) {
                data = vanillaData;
                if (data == null) vanillaData = data = net.minecraft.data.registries.VanillaRegistries.createLookup();
            }
        }
        return data;
    }

    /** The game's own objects {@link #vanillaValue} handed out, by identity: their ids. */
    private static final Map<Object, ResourceLocation> VANILLA_NAMES = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * One of the game's own world generation entries ({@code minecraft:village/plains/houses}) read by id before a world exists: 1.18.2/1.19.2 built
     * them in code, so the built-in registry had them while mods loaded (Immersive Engineering copies vanilla's village pools to add its houses); here
     * they are data. The value from the game's worldgen bootstrap (what 1.21.1 ships), or null.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object vanillaValue(ResourceKey<? extends Registry<?>> registry, ResourceLocation id) {
        if (id == null || !id.getNamespace().equals("minecraft") || vanillaDataFailed) return null;
        try {
            Optional<? extends net.minecraft.core.HolderLookup.RegistryLookup<?>> lookup = vanillaLookup().lookup((ResourceKey) registry);
            if (lookup.isEmpty()) return null;
            Optional<? extends Holder.Reference<?>> entry = ((net.minecraft.core.HolderLookup.RegistryLookup) lookup.get()).get(ResourceKey.create((ResourceKey) registry, id));
            if (entry.isEmpty() || !entry.get().isBound()) return null;
            Object value = entry.get().value();
            if (VANILLA_NAMES.put(value, id) == null && value instanceof net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool pool)
                Pools1192.handedOut(pool, id);
            return value;
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("1.19.2 {} {}: the game's own entry could not be read before a world", registry.location(), id, e);
            return null;
        }
    }

    /** The ids of the game's own entries of a world generation registry, in the order of their names; none when its bootstrap cannot be built. */
    private static List<ResourceKey<?>> vanillaIds(ResourceKey<? extends Registry<?>> registry) {
        if (vanillaDataFailed) return List.of();
        try {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Optional<net.minecraft.core.HolderLookup.RegistryLookup<Object>> lookup = (Optional) vanillaLookup().lookup((ResourceKey) registry);
            List<ResourceKey<?>> ids = new java.util.ArrayList<>();
            lookup.ifPresent(l -> l.listElementIds().forEach(ids::add));
            ids.sort(java.util.Comparator.comparing(ResourceKey::location));
            return ids;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The game's own {} could not be listed before a world", registry.location(), e);
            return List.of();
        }
    }

    /** The id of an object {@link #vanillaValue} handed out, or null. */
    public static ResourceLocation vanillaName(Object value) {
        return value == null ? null : VANILLA_NAMES.get(value);
    }

    /** Per bootstrap lookup and registry: its objects, by identity, and their ids. */
    private static final Map<Object, Map<ResourceKey<?>, Map<Object, ResourceLocation>>> BOOTSTRAP_NAMES = new ConcurrentHashMap<>();

    /**
     * The id of one of the game's own objects as a holder read before a world ({@link #reference}, bound by {@link #bindVanilla}) or a lookup by id
     * handed it out, or null. The bootstrap is not built for the question: before it was, nobody can hold an object of it.
     */
    public static ResourceLocation bootstrapName(ResourceKey<? extends Registry<?>> registry, Object value) {
        ResourceLocation id = vanillaName(value);
        if (id == null) id = nameIn(vanillaData, registry, value);
        return id != null ? id : nameIn(vanilla, registry, value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static ResourceLocation nameIn(net.minecraft.core.HolderLookup.Provider data, ResourceKey<? extends Registry<?>> registry, Object value) {
        if (data == null || value == null) return null;
        return BOOTSTRAP_NAMES.computeIfAbsent(data, d -> new ConcurrentHashMap<>()).computeIfAbsent(registry, r -> {
            Map<Object, ResourceLocation> names = new java.util.IdentityHashMap<>();
            Optional<net.minecraft.core.HolderLookup.RegistryLookup<Object>> lookup = data.lookup((ResourceKey) registry);
            lookup.ifPresent(l -> l.listElements().filter(Holder.Reference::isBound).forEach(h -> names.put(h.value(), h.key().location())));
            return names;
        }).get(value);
    }

    /**
     * The id of a world generation object however a 1.18.2/1.19.2 mod came by it: registered in code, one of the game's own read before a world, or the
     * running world's (a holder constant read while a world runs is the world's holder, {@link #reference}). Null for an object of no registry.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ResourceLocation nameOf(ResourceKey<? extends Registry<?>> registry, Object value) {
        if (value == null) return null;
        ResourceLocation id = keyBeforeWorld(registry, value);
        if (id == null) id = bootstrapName(registry, value);
        if (id != null) return id;
        RegistryAccess world = worldAccess();
        if (world == null) return null;
        Optional<Registry<Object>> entries = world.registry((ResourceKey) registry);
        return entries.map(r -> r.getKey(value)).orElse(null);
    }

    /**
     * Ops to write what mods registered in code as data: references into the stand-in registries (and the built-in registries) are written by id,
     * as in 1.19.2's data; direct holders are written whole.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static <J> RegistryOps<J> dataOps(com.mojang.serialization.DynamicOps<J> ops) {
        return RegistryOps.create(ops, new RegistryOps.RegistryInfoLookup() {
            @Override
            public <T> Optional<RegistryOps.RegistryInfo<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                if (KEYS.containsValue(key)) {
                    MappedRegistry<T> local = local((ResourceKey) key);
                    return Optional.of(new RegistryOps.RegistryInfo<>(local.holderOwner(), referenceLookup(key), Lifecycle.stable()));
                }
                Registry<T> builtIn = (Registry<T>) BuiltInRegistries.REGISTRY.get((ResourceKey) key);
                return builtIn == null ? Optional.empty() : Optional.of(RegistryOps.RegistryInfo.fromRegistryLookup(builtIn.asLookup()));
            }
        });
    }

    /**
     * What a 1.19.2 caller passed as a registry, as the lookup 1.19.3 code takes instead: a built-in registry stand-in gives references written by id (as
     * {@link #referenceLookup}); any other registry (the world's) is its own lookup.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> HolderGetter<T> lookupOf(Registry<T> registry) {
        if (KEYS.containsValue(registry.key())) return referenceLookup((ResourceKey) registry.key());
        return registry.asLookup();
    }

    /** The lookup of another registry next to {@code beside}: from the same world when {@code beside} is a world registry, else the stand-in's references. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> HolderGetter<T> lookupBeside(Registry<?> beside, ResourceKey<? extends Registry<? extends T>> key) {
        RegistryAccess world = KEYS.containsValue(beside.key()) ? null : worldAccess();
        if (world != null) {
            var found = world.lookup((ResourceKey) key);
            if (found.isPresent()) return (HolderGetter<T>) found.get();
        }
        return referenceLookup(key);
    }

    /** The registry access of the world being played (the server's; on a client without a server, the connection's), or null. */
    public static RegistryAccess worldAccess() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess();
        if (net.neoforged.fml.loading.FMLEnvironment.dist == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return null;
        return ClientAccess.get();
    }

    private static Object call(Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static final class StandInHandler implements InvocationHandler {
        private final ResourceKey<? extends Registry<Object>> key;
        /** What mods registered before a world existed: answers lookups until one does. */
        private final MappedRegistry<Object> local;
        /** The last {@link #withVanilla}, and how many entries of mods it holds (entries are only ever added). */
        private Registry<Object> walked;
        private int walkedOwn;

        StandInHandler(ResourceKey<? extends Registry<Object>> key) {
            this.key = key;
            this.local = new MappedRegistry<>(key, Lifecycle.stable());
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "key":
                    if (method.getParameterCount() == 0) return key;
                    break;
                case "equals":
                    if (method.getParameterCount() == 1) return proxy == args[0];
                    break;
                case "hashCode":
                    if (method.getParameterCount() == 0) return System.identityHashCode(proxy);
                    break;
                case "toString":
                    if (method.getParameterCount() == 0) return "LegacyBuiltinRegistry[" + key.location() + "]";
                    break;
                case "register":
                    if (method.getParameterCount() == 3 && args[0] instanceof ResourceKey<?> id) return register((ResourceKey<Object>) id, args[1]);
                    break;
                default:
                    break;
            }
            Object target = local;
            RegistryAccess world = worldAccess();
            if (world != null) {
                Optional<? extends Registry<?>> registry = world.registry(key);
                if (registry.isPresent()) target = registry.get();
            }
            if (target == local && args != null) {
                makePending(args);
                Object reference = referenceBeforeWorld(method, args);
                if (reference != null) return reference;
                Object pool = vanillaPoolBeforeWorld(method, args);
                if (pool != null) return pool;
            }
            Object named = vanillaKeyOf(method, args);
            if (named != null) return named;
            if (target != local && key.equals(Registries.CONFIGURED_FEATURE) && args != null) {
                Object own = ownFeature(method, args, org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime::upTo1171);
                if (own != null) return own;
            }
            if (target == local && args != null) {
                Object entry = vanillaEntryBeforeWorld(method, args);
                if (entry != null) return entry;
            }
            if (target == local && (key.equals(Registries.NOISE_SETTINGS) || key.equals(Registries.BIOME)) && WALKS.contains(method.getName())) target = withVanilla();
            Object out = call(method, target, args);
            // template pools only: a mod copies one to extend it (Pools1192.registerOrOverride); other entries handed out would be written into mods'
            // data inline (whole vanilla objects) where 1.19.2 wrote a reference
            if (target == local && key.equals(Registries.TEMPLATE_POOL) && args != null && args.length == 1 && (method.getName().equals("get") && out == null
                    || method.getName().equals("getOptional") && out instanceof Optional<?> o && o.isEmpty())) {
                // one of the game's own entries read before a world exists (1.18.2/1.19.2 built them in code): the game's bootstrap value
                ResourceLocation id = args[0] instanceof ResourceKey<?> k && k.registry().equals(key.location()) ? k.location()
                        : args[0] instanceof ResourceLocation rl ? rl : null;
                Object vanilla = vanillaValue(key, id);
                if (vanilla != null) return method.getName().equals("get") ? vanilla : Optional.of(vanilla);
            }
            if (target != local && args != null && args.length == 1 && !(args[0] instanceof ResourceKey<?>) && !(args[0] instanceof ResourceLocation)
                    && (method.getName().equals("getResourceKey") && out instanceof Optional<?> o && o.isEmpty()
                        || method.getName().equals("getKey") && out == null)) {
                // the key of an object a mod registered in code, asked once a world exists: the world's registry holds the entry decoded from the data
                // file written for it (another object), so it does not know the mod's own object; the key it was registered under is the answer, as
                // 1.19.2's builtin registry gave it (Artifacts adds its campsite feature to biomes by the key of its own PlacedFeature)
                synchronized (local) {
                    return call(method, local, args);
                }
            }
            return out;
        }

        /**
         * {@code getHolderOrThrow(key)} before a world exists, of a key no mod registered in code (yet): a reference written by id, as
         * {@link #referenceLookup} gives. It is what 1.19.2's {@code getOrCreateHolderOrThrow} (rewritten to {@code getHolderOrThrow}) answered for a
         * key not registered yet, and the key may well be in the world's data (vanilla's {@code minecraft:overworld} noise settings, which the stand-in
         * does not hold, or a mod's entry whose supplier reads something registered later and is made at common setup). Null for anything else.
         */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private Object referenceBeforeWorld(Method method, Object[] args) {
            if (!method.getName().equals("getHolderOrThrow") || args.length != 1 || !(args[0] instanceof ResourceKey<?> id)
                    || !id.registry().equals(key.location())) return null;
            synchronized (local) {
                if (local.containsKey((ResourceKey) id)) return null;
            }
            LOG.debug("1.19.2 {} {} read by key before it is registered: a reference by id", key.location(), id.location());
            return Holder.Reference.createStandAlone(local.holderOwner(), (ResourceKey) id);
        }

        /**
         * {@code CONFIGURED_FEATURE.get(id)} (or {@code getOptional}, {@code getOrThrow}) of a feature a 1.13 to 1.17.1 mod registered in code, while a
         * world runs: that object. Those versions' built-in registry held it for good; a world's own registry was another one. Here the world's entry is
         * decoded from the data file written for the feature, so a mod that compared what it got with the feature it had made found a stranger. Not for
         * later mods: their features may hold references no world has filled. Null for anything else.
         */
        private Object ownFeature(Method method, Object[] args, java.util.function.Predicate<String> old) {
            String name = method.getName();
            if (args.length != 1 || !name.equals("get") && !name.equals("getOptional") && !name.equals("getOrThrow")) return null;
            ResourceLocation id = args[0] instanceof ResourceKey<?> k && k.registry().equals(key.location()) ? k.location()
                    : args[0] instanceof ResourceLocation rl ? rl : null;
            if (id == null || !old.test(id.getNamespace())) return null;
            Object own;
            synchronized (local) {
                own = local.get(id);
            }
            if (own == null) return null;
            return method.getReturnType() == Optional.class ? Optional.of(own) : own;
        }

        /** The {@link Registry} methods that go through all entries. */
        private static final java.util.Set<String> WALKS = java.util.Set.of("entrySet", "keySet", "registryKeySet", "iterator", "spliterator", "forEach", "stream",
                "holders", "size");

        /**
         * What mods registered so far and the game's own noise settings or biomes, for code that goes through the registry before a world exists: 1.16 to
         * 1.19.2 held vanilla's by then. 1.16/1.17 mods add their structures' spacing to {@code structureSettings()} of every entry at common setup, and
         * some nowhere else, so an empty registry left their structures without a grid. A mod with a biome source of its own lists the biomes it places from
         * all biomes of the Nether's or the End's category (BYG's default config): with the mods' alone, vanilla's never came up in either dimension.
         * These two registries only, the ones mods go through for that.
         */
        private Registry<Object> withVanilla() {
            synchronized (local) {
                Registry<Object> known = walked;
                if (known != null && walkedOwn == local.size()) return known;
            }
            MappedRegistry<Object> all = new MappedRegistry<>(key, Lifecycle.stable());
            for (ResourceKey<?> id : key.equals(Registries.BIOME) ? vanillaIds(Registries.BIOME)
                    : List.of(NoiseGeneratorSettings.OVERWORLD, NoiseGeneratorSettings.LARGE_BIOMES, NoiseGeneratorSettings.AMPLIFIED,
                    NoiseGeneratorSettings.NETHER, NoiseGeneratorSettings.END, NoiseGeneratorSettings.CAVES, NoiseGeneratorSettings.FLOATING_ISLANDS)) {
                @SuppressWarnings("unchecked")
                ResourceKey<Object> k = (ResourceKey<Object>) id;
                boolean replaced;
                synchronized (local) {
                    replaced = local.containsKey(k);
                }
                Object value = replaced ? null : vanillaValue(key, id.location());
                if (value != null) all.register(k, value, RegistrationInfo.BUILT_IN);
            }
            synchronized (local) {
                for (Map.Entry<ResourceKey<Object>, Object> e : local.entrySet()) all.register(e.getKey(), e.getValue(), RegistrationInfo.BUILT_IN);
                walked = all;
                walkedOwn = local.size();
            }
            return all;
        }

        /**
         * {@code BIOME.get(key)}, {@code getOrThrow(key)}, {@code getOptional(key)} or {@code containsKey(key)} of one of the game's own biomes before a world exists: 1.16.5's
         * {@code WorldGenRegistries.BIOME} (and 1.18.2's/1.19.2's built-in registry) held vanilla's biomes while mods loaded; 1.21.1's biomes are data.
         * The biome from the game's worldgen bootstrap ({@link #vanillaValue}), whose id {@link #vanillaKeyOf} answers. BYG 1.3.5 writes its biome
         * config from {@code BIOME.getKey(BIOME.getOrThrow(Biomes.BEACH))} at common setup, and the throw lost every one of its biomes' settings. A mod that
         * asks {@code containsKey} before it files a vanilla biome in its own climates filed none of them. Noise
         * settings too (1.16/1.17 mods add their structures' spacing to {@code get(OVERWORLD).structureSettings()}). No other registry: an object handed out
         * could be written into a mod's data whole where the old game wrote its id. Null for anything else.
         */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private Object vanillaEntryBeforeWorld(Method method, Object[] args) {
            if (!key.equals(Registries.BIOME) && !key.equals(Registries.NOISE_SETTINGS) || args.length != 1) return null;
            String name = method.getName();
            boolean asked = name.equals("containsKey");
            if (!asked && !name.equals("get") && !name.equals("getOrThrow") && !name.equals("getOptional") && !name.equals("getValue")) return null;
            ResourceLocation id = args[0] instanceof ResourceKey<?> k && k.registry().equals(key.location()) ? k.location()
                    : args[0] instanceof ResourceLocation rl ? rl : null;
            if (id == null || !id.getNamespace().equals("minecraft")) return null;
            synchronized (local) {
                if (local.containsKey(id)) return null;
            }
            Object vanilla = vanillaValue(key, id);
            if (vanilla == null) return null;
            if (asked) return Boolean.TRUE;
            if (method.getReturnType() == Optional.class) return Optional.of(vanilla);
            return method.getReturnType().isInstance(vanilla) ? vanilla : null;
        }

        /** {@code getKey(value)} or {@code getResourceKey(value)} of one of the game's own objects read before a world ({@link #bootstrapName}): its id. Null otherwise. */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private Object vanillaKeyOf(Method method, Object[] args) {
            if (args == null || args.length != 1 || args[0] instanceof ResourceKey<?> || args[0] instanceof ResourceLocation) return null;
            boolean getKey = method.getName().equals("getKey") && method.getReturnType() == ResourceLocation.class;
            boolean getResourceKey = method.getName().equals("getResourceKey") && method.getReturnType() == Optional.class;
            if (!getKey && !getResourceKey) return null;
            ResourceLocation id = bootstrapName(key, args[0]);
            if (id == null) return null;
            return getKey ? id : Optional.of(ResourceKey.create((ResourceKey) key, id));
        }

        /**
         * {@code BuiltinRegistries.TEMPLATE_POOL.get(id)} of one of the game's own pools before a world exists: 1.19.2 registered vanilla's pools in code,
         * so a mod read the pool to extend it (copy its elements, add its own, {@code registerOrOverride}) or to look for one of the game's houses in it and
         * share its weight; in 1.21.1 they are data. The answer is the pool of the game's bootstrap ({@link #vanillaValue}), and what the mod changes goes
         * into the world's pool at server start ({@link Pools1192}). A pool 1.21.1 does not have is an empty one named by the id
         * ({@link Pools1192#placeholder}). Null for anything else.
         */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private Object vanillaPoolBeforeWorld(Method method, Object[] args) {
            if (!key.equals(net.minecraft.core.registries.Registries.TEMPLATE_POOL) || !method.getName().equals("get") || args.length != 1) return null;
            ResourceLocation id = args[0] instanceof ResourceLocation rl ? rl : args[0] instanceof ResourceKey<?> k && k.registry().equals(key.location()) ? k.location() : null;
            if (id == null || !id.getNamespace().equals("minecraft") || !method.getReturnType().isAssignableFrom(net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.class)) return null;
            synchronized (local) {
                if (local.containsKey(id)) return null;
            }
            Object vanilla = vanillaValue(key, id);
            return vanilla != null ? vanilla : Pools1192.placeholder(id);
        }

        /**
         * A lookup by key or id of an entry a mod's deferred register holds but has not made yet ({@link DataRegisters1192}: made on first read):
         * the entry is made now. On Forge 1.19.2 the register was filled at its registry's event, so a mod that reads its own placed feature by key
         * while building a biome found it.
         */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private void makePending(Object[] args) {
            for (Object arg : args) {
                ResourceKey<?> id = null;
                if (arg instanceof ResourceKey<?> k && k.registry().equals(key.location())) id = k;
                else if (arg instanceof ResourceLocation rl) id = ResourceKey.create((ResourceKey) key, rl);
                if (id == null) continue;
                boolean present;
                synchronized (local) {
                    present = local.containsKey((ResourceKey) id);
                }
                if (!present) DataRegisters1192.makePending(id);
            }
        }

        private Holder.Reference<Object> register(ResourceKey<Object> id, Object value) {
            // whichever way a mod registers its biome (Forge 36 to 40's RegistryEvent.Register<Biome> writes into this registry directly), what 1.16
            // kept in it (surface builder, depth and scale, category, structures) is known by the biome's id from here on
            org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.named(id.location(), value);
            synchronized (local) {
                return registerLocked(id, value);
            }
        }

        private Holder.Reference<Object> registerLocked(ResourceKey<Object> id, Object value) {
            if (value instanceof ConfiguredFeature<?, ?> feature && key.equals(Registries.CONFIGURED_FEATURE)) {
                WorldgenData1192.configured(id.location().toString(), feature);
            } else if (value instanceof PlacedFeature feature && key.equals(Registries.PLACED_FEATURE)) {
                WorldgenData1192.placed(id.location().toString(), feature);
            } else {
                WorldgenData1192.other(key, id.location(), value);
            }
            var existing = local.getHolder(id);
            if (existing.isPresent() && existing.get().isBound()) {
                LOG.warn("1.19.2 {} {} was registered twice; the first registration is kept for the code, the last one for data", key.location(), id.location());
                return existing.get();
            }
            try {
                return local.register(id, value, RegistrationInfo.BUILT_IN);
            } catch (IllegalStateException e) {
                // the same object under a second id (MappedRegistry refuses duplicate values): the data file is written all the same, and the holder
                // is the object's first one. A holder of a registry of its own is "not valid in current registry set" where data names it (a biome
                // naming a 1.16 BOP carver lost the whole biome), so that is only the fallback
                var first = local.getResourceKey(value).flatMap(local::getHolder);
                if (first.isPresent()) return first.get();
                return new MappedRegistry<>(key, Lifecycle.stable()).register(id, value, RegistrationInfo.BUILT_IN);
            }
        }
    }

    private static final class AccessHandler implements InvocationHandler {
        private static final RegistryAccess BUILT_IN = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "equals":
                    if (method.getParameterCount() == 1) return proxy == args[0];
                    break;
                case "hashCode":
                    if (method.getParameterCount() == 0) return System.identityHashCode(proxy);
                    break;
                case "toString":
                    if (method.getParameterCount() == 0) return "LegacyBuiltinRegistryAccess";
                    break;
                case "freeze":
                    if (method.getParameterCount() == 0) return proxy;   // already frozen: stays the proxy, which follows the world
                    break;
                default:
                    break;
            }
            RegistryAccess world = worldAccess();
            // before a world exists, the access's own default methods ({@code registryOrThrow}, {@code lookup}, {@code lookupOrThrow}) go through this
            // proxy's registry(key), which answers the stand-ins: run on the built-in access they asked its registry(key), which has no world
            // generation registry ("Missing registry: worldgen/configured_feature" for BuiltinRegistries.ACCESS.registryOrThrow(...))
            if (world == null && method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
            Object result = call(method, world != null ? world : BUILT_IN, args);
            // before a world exists, the world generation registries are the stand-ins
            if (world == null && method.getName().equals("registry") && args != null && args.length == 1 && args[0] instanceof ResourceKey<?> key
                    && result instanceof Optional<?> found && found.isEmpty() && KEYS.containsValue(key)) {
                return Optional.of(standIn((ResourceKey) key));
            }
            return result;
        }
    }

    /** The client connection's registry access, read reflectively (the class is client only); null on a server or without a connection. */
    private static final class ClientAccess {
        private static final Method INSTANCE;
        private static final Method CONNECTION;
        private static final Method REGISTRY_ACCESS;

        static {
            Method instance = null;
            Method connection = null;
            Method registryAccess = null;
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                try {
                    Class<?> minecraft = Class.forName("net.minecraft.client.Minecraft");
                    instance = Declared.publicMethod(minecraft, "getInstance");
                    connection = Declared.publicMethod(minecraft, "getConnection");
                    registryAccess = Class.forName("net.minecraft.client.multiplayer.ClientPacketListener").getMethod("registryAccess");
                } catch (ReflectiveOperationException | LinkageError e) {
                    LOG.debug("No client registry access for 1.19.2 built-in registries: {}", e.toString());
                    instance = null;
                }
            }
            INSTANCE = instance;
            CONNECTION = connection;
            REGISTRY_ACCESS = registryAccess;
        }

        static RegistryAccess get() {
            if (INSTANCE == null) return null;
            try {
                Object mc = INSTANCE.invoke(null);
                Object conn = mc == null ? null : CONNECTION.invoke(mc);
                return conn == null ? null : (RegistryAccess) REGISTRY_ACCESS.invoke(conn);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    /**
     * An object a 1.18.2/1.19.2 mod registers through a Forge registry handle of a registry that is data driven on 1.21.1 ({@code ForgeRegistries.BIOMES}
     * at its RegisterEvent, before any world exists): it becomes a file of the layer's data pack, the way {@link #register} handles the built-in
     * registries, so the world's registry has it under its id. False when {@code registry} is not data driven.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean registerData(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Object value) {
        if (!dataRegistries().containsKey(registry)) return false;
        if (KEYS.containsValue(registry)) register((Registry) standIn(registry), ResourceKey.create((ResourceKey) registry, id), value);
        else WorldgenData1192.other(registry, id, value);
        return true;
    }

    /**
     * {@code RegistryAccess.REGISTRIES} (1.19.2): the data pack registries by key. 1.19.3 dropped the field; the host's list (vanilla worldgen and dimensions,
     * and the ones NeoForge mods add) answers. Read at each access, so registries declared later count.
     */
    public static java.util.Map<ResourceKey<? extends Registry<?>>, net.minecraft.resources.RegistryDataLoader.RegistryData<?>> dataRegistries() {
        java.util.Map<ResourceKey<? extends Registry<?>>, net.minecraft.resources.RegistryDataLoader.RegistryData<?>> out = new java.util.LinkedHashMap<>();
        net.neoforged.neoforge.registries.DataPackRegistriesHooks.getDataPackRegistriesWithDimensions().forEach(d -> out.put(d.key(), d));
        return java.util.Collections.unmodifiableMap(out);
    }

    /**
     * {@code Registry.registerDefaulted(key, defaultId, bootstrap)} (1.19.2, private, reached through an invoker mixin): a registry made in code with a
     * default entry. NeoForge adds such a registry through {@code NewRegistryEvent} on the mod's bus; the bootstrap is not run, as on 1.19.2, where it only
     * ran in the game's own bootstrap and a mod fills its registry by registering into it.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> net.minecraft.core.DefaultedRegistry<T> registerDefaulted(ResourceKey<? extends Registry<T>> key, String defaultId,
            RegistryBootstrap1192<T> bootstrap) {
        Registry<?> had = LATE.get(key);
        if (had != null) return (net.minecraft.core.DefaultedRegistry<T>) had;
        Registry<T> registry;
        try {
            registry = new net.neoforged.neoforge.registries.RegistryBuilder<T>((ResourceKey) key).defaultKey(net.minecraft.resources.ResourceLocation.parse(defaultId)).create();
        } catch (IllegalStateException afterNewRegistryEvent) {
            return (net.minecraft.core.DefaultedRegistry<T>) late(key,
                    new net.minecraft.core.DefaultedMappedRegistry<>(defaultId, (ResourceKey) key, com.mojang.serialization.Lifecycle.stable(), false));
        }
        net.neoforged.fml.ModContainer container = net.neoforged.fml.ModLoadingContext.get().getActiveContainer();
        net.neoforged.bus.api.IEventBus bus = container == null ? null : container.getEventBus();
        if (bus == null) {
            LOG.warn("Legacy Connector: registry {} made outside a mod's construction is not added to the game", key.location());
        } else {
            bus.addListener(net.neoforged.neoforge.registries.NewRegistryEvent.class,
                    (java.util.function.Consumer<net.neoforged.neoforge.registries.NewRegistryEvent>) event -> event.register(registry));
        }
        return (net.minecraft.core.DefaultedRegistry<T>) registry;
    }

    /**
     * {@code Registry.registerSimple(key, lifecycle, bootstrap)} (1.19.2, private): the same registry; the lifecycle (stable or experimental) only marked
     * 1.19.2's world-generation settings, and a registry made in code here is a NeoForge registry of its own.
     */
    public static <T> Registry<T> registerSimple(ResourceKey<? extends Registry<T>> key, com.mojang.serialization.Lifecycle lifecycle, RegistryBootstrap1192<T> bootstrap) {
        return registerSimple(key, bootstrap);
    }

    /** {@code Registry.registerDefaulted(key, defaultId, lifecycle, bootstrap)} (1.19.2, private): as {@link #registerSimple(ResourceKey, com.mojang.serialization.Lifecycle, RegistryBootstrap1192)}. */
    public static <T> net.minecraft.core.DefaultedRegistry<T> registerDefaulted(ResourceKey<? extends Registry<T>> key, String defaultId,
            com.mojang.serialization.Lifecycle lifecycle, RegistryBootstrap1192<T> bootstrap) {
        return registerDefaulted(key, defaultId, bootstrap);
    }

    /** {@code Registry.registerSimple(key, bootstrap)} (1.19.2, private): as {@link #registerDefaulted}, without a default entry. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> Registry<T> registerSimple(ResourceKey<? extends Registry<T>> key, RegistryBootstrap1192<T> bootstrap) {
        Registry<?> had = LATE.get(key);
        if (had != null) return (Registry<T>) had;
        Registry<T> registry;
        try {
            registry = new net.neoforged.neoforge.registries.RegistryBuilder<T>((ResourceKey) key).create();
        } catch (IllegalStateException afterNewRegistryEvent) {
            return late(key, new net.minecraft.core.MappedRegistry<>((ResourceKey) key, com.mojang.serialization.Lifecycle.stable(), false));
        }
        net.neoforged.fml.ModContainer container = net.neoforged.fml.ModLoadingContext.get().getActiveContainer();
        net.neoforged.bus.api.IEventBus bus = container == null ? null : container.getEventBus();
        if (bus == null) LOG.warn("Legacy Connector: registry {} made outside a mod's construction is not added to the game", key.location());
        else bus.addListener(net.neoforged.neoforge.registries.NewRegistryEvent.class,
                (java.util.function.Consumer<net.neoforged.neoforge.registries.NewRegistryEvent>) event -> event.register(registry));
        return registry;
    }

    private static final java.util.Map<ResourceKey<?>, Registry<?>> LATE = new java.util.concurrent.ConcurrentHashMap<>();

    /** For a diagnostic: ", late copy with N entries" when a registry of this name was made late, else "". */
    static String lateSize(net.minecraft.resources.ResourceLocation name) {
        Registry<?> late = LATE.get(ResourceKey.createRegistryKey(name));
        return late == null ? "" : ", late copy with " + late.size() + " entries";
    }

    /**
     * A registry a 1.19.2 mod makes in code after {@code NewRegistryEvent} (Botania's brews, made on first use inside its RegisterEvent handler; 1.19.2 let a
     * mod add a built-in registry until the game froze them): it stays the mod's own registry, which the mod fills and reads as on 1.19.2, but it is not in
     * the game's root registry and NeoForge does not sync it (both sides fill it the same way at startup). One registry per key.
     */
    @SuppressWarnings("unchecked")
    private static <T, R extends Registry<T>> R late(ResourceKey<?> key, R made) {
        Registry<?> had = LATE.putIfAbsent(key, made);
        if (had != null) return (R) had;
        LOG.info("Legacy Connector: registry {} was made after NeoForge's NewRegistryEvent: it is the mod's own registry, not synced to clients", key.location());
        return made;
    }

    /** 1.19.2 {@code Holder.hackyErase(holder)}: an unchecked widening of the holder's type, removed in 1.19.3. */
    @SuppressWarnings("unchecked")
    public static <T> net.minecraft.core.Holder<T> hackyErase(net.minecraft.core.Holder<? extends T> holder) {
        return (net.minecraft.core.Holder<T>) holder;
    }

    /**
     * The owner a 1.19.2 {@code Holder.Reference(Type, Registry, ResourceKey, T)} constructor gave its holder: from 1.19.3 on a reference names its
     * {@code HolderOwner}, the registry's (a mod's own Reference subclass, as Phosphophyllite's fluid stack holder, keeps its super call).
     */
    public static net.minecraft.core.HolderOwner<?> referenceOwner(net.minecraft.core.Registry<?> registry) {
        return registry == null ? null : registry.holderOwner();
    }

    /**
     * A vanilla worldgen constant that was a {@code Holder} until 1.19.3 ({@code Carvers.CAVE}, {@code CavePlacements.X}): the reference by key, the one a
     * code-built biome or feature then carries and that is written by id when it becomes data ({@link #referenceLookup}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> Holder<T> reference(ResourceKey<T> key) {
        if (key == null) return null;
        // read while a world runs (a feature placing, ProcessorLists.EMPTY.value()): the world's bound holder, not a stand-alone one that never gets a value
        RegistryAccess world = worldAccess();
        if (world != null) {
            Optional<? extends Holder<T>> bound = world.lookup((ResourceKey) ResourceKey.createRegistryKey(key.registry()))
                    .flatMap(lookup -> ((net.minecraft.core.HolderLookup.RegistryLookup<T>) lookup).get(key));
            if (bound.isPresent()) return bound.get();
        }
        return (Holder<T>) referenceLookup((ResourceKey) ResourceKey.createRegistryKey(key.registry())).getOrThrow((ResourceKey) key);
    }

    /**
     * A tag as a holder set made in code (biomes of a structure, a carver's replaceable blocks), written as {@code #tag} when it becomes data. Its owner
     * must be the one {@link #dataOps} writes that registry with: the stand-in's for 1.19.2's built-in world generation registries, the game registry's
     * own for any other (blocks): a set of another owner is "not valid in current registry set" and the object holding it is lost.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> HolderSet<T> tag(ResourceKey<? extends Registry<T>> registry, net.minecraft.tags.TagKey<T> tag) {
        if (!KEYS.containsValue(registry)) {
            Registry<T> builtIn = (Registry<T>) BuiltInRegistries.REGISTRY.get((ResourceKey) registry);
            if (builtIn != null) return builtIn.getOrCreateTag(tag);
        }
        return (HolderSet<T>) referenceLookup((ResourceKey) registry).getOrThrow(tag);
    }
}
