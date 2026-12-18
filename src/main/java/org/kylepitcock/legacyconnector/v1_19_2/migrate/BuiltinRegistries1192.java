package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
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
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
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
            if (!field.equals("REGISTRY")) LOG.warn("1.19.2 BuiltinRegistries.{} has no 1.21.1 counterpart; the registry of registries stands in for it", field);
            return BuiltInRegistries.REGISTRY;
        }
        return standIn(key);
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
        org.kylepitcock.legacyconnector.v1_16_5.world.BiomeTerrain1165.named(key.location(), value);
        if (registry instanceof WritableRegistry<T> writable) {
            try {
                return writable.register(key, value, RegistrationInfo.BUILT_IN);
            } catch (IllegalStateException e) {
                if (!String.valueOf(e.getMessage()).contains("frozen")) throw e;
                // Forge's registries were open while mods constructed; NeoForge's are frozen until their RegisterEvent: the entry goes in there, and the
                // holder binds when it does. After that event (EvilCraft registers its structure piece type once its structure type is registered,
                // after the piece registry's event) waiting would leave the entry unbound for good, so the registry takes it now
                if (!legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper.deferIfPending(registry.key(), key.location(), value)) {
                    org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(registry, key.location(), value);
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

    /** The id of a mod entry registered in code before any world (null for any other value). */
    @SuppressWarnings("unchecked")
    public static ResourceLocation keyBeforeWorld(ResourceKey<? extends Registry<?>> key, Object value) {
        if (value == null || !KEYS.containsValue(key)) return null;
        return ((MappedRegistry<Object>) (MappedRegistry<?>) local(key)).getKey(value);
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
    static boolean isStandInKey(ResourceKey<?> key) {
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
                return Optional.of(Holder.Reference.createStandAlone(local.holderOwner(), id));
            }

            @Override
            public Optional<HolderSet.Named<T>> get(TagKey<T> tag) {
                return Optional.of(HolderSet.emptyNamed(local.holderOwner(), tag));
            }
        };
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
            }
            return call(method, target, args);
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
                // the same object under a second id (MappedRegistry refuses duplicate values): the data file is written all the same, and the
                // holder comes from a registry of its own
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
                    instance = minecraft.getMethod("getInstance");
                    connection = minecraft.getMethod("getConnection");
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
