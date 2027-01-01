package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;

/**
 * Forward stage C (1.19.2 -> 1.20.1): {@code RegistryOps.retrieveRegistry(ResourceKey)}, the codec field 1.18.2 and 1.19.2 biome sources, chunk
 * generators and features put in their codecs to get the registry the data is read against ({@code retrieveRegistry(BIOME_REGISTRY).forGetter(...)}).
 * 1.19.3 replaced it with {@code retrieveGetter}, which hands out a lookup instead of the registry. Here the field gives:
 * <ul>
 *   <li>a static registry (blocks, items, feature types...) as itself;</li>
 *   <li>a registry the data is read against (the world's biomes, features...): a {@link Registry} answering keys, values and tags from the lookup the
 *       {@link RegistryOps} reading the data holds, the same objects 1.19.2 gave; its other methods go to the world generation stand-in
 *       ({@link BuiltinRegistries1192}) or the world's registry.</li>
 * </ul>
 * Writing the data writes nothing for the field, as before. Row: forward/1.19.2/mc-calls.tsv.
 */
public final class RegistryOps1192 {
    /**
     * 1.19.2 {@code RegistryOps.create(ops, registryAccess)}: 1.19.3 takes a {@code HolderLookup.Provider}, which a registry access is. 1.19.2's
     * holder set codec read a {@code #tag} through {@code registry.getOrCreateTag}, so any tag name decoded (a tag no pack fills, or whose only
     * entries are optional and absent, is an empty tag that binds when tags load); 1.19.3's codec asks the lookup's {@code get(TagKey)}, which
     * answers only tags the registry already holds and fails the whole file with "Missing tag". The lookups here answer a tag the registry does
     * not hold yet with its {@code getOrCreateTag}, as 1.19.2 did. They are asked anew on each read (not cached), so ops a mod keeps in a static
     * field follow the access (the built-in registry access stand-in follows the running world).
     */
    public static <T> net.minecraft.resources.RegistryOps<T> create(com.mojang.serialization.DynamicOps<T> ops, net.minecraft.core.RegistryAccess access) {
        net.minecraft.resources.RegistryOps<T> created = net.minecraft.resources.RegistryOps.create(ops, new TagCreatingLookup(access));
        CREATED_WITH.put(created, access);
        return created;
    }

    /** The access each ops of {@link #create} was made over (1.21.1's ops keep only their lookup). */
    private static final java.util.Map<net.minecraft.resources.RegistryOps<?>, net.minecraft.core.RegistryAccess> CREATED_WITH =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * 1.19.2's field {@code RegistryOps.registryAccess} (read through a mod's access transformer): the access the ops were created over, else (ops the
     * game made) the running world's, else the built-in access stand-in.
     */
    public static net.minecraft.core.RegistryAccess registryAccess(net.minecraft.resources.RegistryOps<?> ops) {
        net.minecraft.core.RegistryAccess a = CREATED_WITH.get(ops);
        if (a == null) a = BuiltinRegistries1192.worldAccess();
        return a != null ? a : BuiltinRegistries1192.access();
    }

    /** 1.19.2's {@code RegistryOps.registry(key)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <E> Optional<Registry<E>> registry(net.minecraft.resources.RegistryOps<?> ops, ResourceKey<? extends Registry<? extends E>> key) {
        return (Optional) registryAccess(ops).registry((ResourceKey) key);
    }

    /** Registry infos of a registry access whose tag lookups create a tag the registry does not hold yet (1.19.2's {@code getOrCreateTag}). */
    static final class TagCreatingLookup implements net.minecraft.resources.RegistryOps.RegistryInfoLookup {
        private final net.minecraft.core.RegistryAccess access;

        TagCreatingLookup(net.minecraft.core.RegistryAccess access) {
            this.access = access;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <E> Optional<net.minecraft.resources.RegistryOps.RegistryInfo<E>> lookup(ResourceKey<? extends Registry<? extends E>> key) {
            Optional<? extends Registry<?>> registry = access.registry((ResourceKey) key);
            if (registry.isEmpty()) {
                return access.lookup((ResourceKey) key).map(l -> net.minecraft.resources.RegistryOps.RegistryInfo.fromRegistryLookup(
                        (net.minecraft.core.HolderLookup.RegistryLookup) l));
            }
            Registry<E> r = (Registry<E>) registry.get();
            return Optional.of(new net.minecraft.resources.RegistryOps.RegistryInfo<>(r.holderOwner(), tagCreating(r), r.registryLifecycle()));
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof TagCreatingLookup o && o.access == access;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(access);
        }
    }

    /** The registry's lookup, except that a tag it does not hold yet is created ({@code getOrCreateTag}) instead of missing. */
    static <E> net.minecraft.core.HolderLookup.RegistryLookup<E> tagCreating(Registry<E> registry) {
        net.minecraft.core.HolderLookup.RegistryLookup<E> parent = registry.asLookup();
        return new net.minecraft.core.HolderLookup.RegistryLookup.Delegate<E>() {
            @Override
            public net.minecraft.core.HolderLookup.RegistryLookup<E> parent() {
                return parent;
            }

            @Override
            public Optional<net.minecraft.core.HolderSet.Named<E>> get(TagKey<E> tag) {
                Optional<net.minecraft.core.HolderSet.Named<E>> held = parent.get(tag);
                return held.isPresent() ? held : Optional.of(registry.getOrCreateTag(tag));
            }

            @Override
            public boolean canSerializeIn(net.minecraft.core.HolderOwner<E> owner) {
                return parent.canSerializeIn(owner);
            }
        };
    }

    /** 1.19.2 {@code WorldStem.registryAccess()} (a record component then): 1.19.3 keeps layered registries; their composite is the same access. */
    public static net.minecraft.core.RegistryAccess.Frozen worldStemRegistryAccess(net.minecraft.server.WorldStem stem) {
        lastStem = stem;
        return stem.registries().compositeAccess();
    }

    /** The server a mod's mixin last read the registries of (a server-constructor mixin, before the server is published). */
    private static volatile java.lang.ref.WeakReference<net.minecraft.server.MinecraftServer> lastServer = new java.lang.ref.WeakReference<>(null);

    /** Notes a server a legacy mod read the registries of, so its world data's settings find their dimension registry. */
    public static void noteServer(net.minecraft.server.MinecraftServer server) {
        if (server != null && lastServer.get() != server) lastServer = new java.lang.ref.WeakReference<>(server);
    }

    /** The world stem a mod last asked for its registries (a server-constructor mixin reads the stem's registries, then its world data). */
    private static volatile net.minecraft.server.WorldStem lastStem;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> lastStem = null); // its registries, recipes and tags
    }

    /** World data of the layer that holds its settings whole, as 1.19.2's did. */
    public interface OwnSettings {
        net.minecraft.world.level.levelgen.WorldGenSettings legacyconnector$worldGenSettings();
    }

    /** World generation settings handed out by {@link #worldGenSettings}, with the live dimension registry they stand for. */
    private static final java.util.Map<net.minecraft.world.level.levelgen.WorldGenSettings, Registry<net.minecraft.world.level.dimension.LevelStem>> LIVE_DIMENSIONS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * 1.19.2 {@code WorldData.worldGenSettings()}: 1.19.3 split it into the world options (kept by the world data) and the dimensions (the
     * {@code LEVEL_STEM} registry of the world's layered registries). The settings are rebuilt from both; the dimension registry is the live one of
     * the world stem the data belongs to (else of the running server), so a mod adding a level stem to {@link #dimensions} adds a dimension.
     */
    public static net.minecraft.world.level.levelgen.WorldGenSettings worldGenSettings(net.minecraft.world.level.storage.WorldData data) {
        if (data instanceof OwnSettings own) return own.legacyconnector$worldGenSettings();
        Registry<net.minecraft.world.level.dimension.LevelStem> live = null;
        net.minecraft.server.WorldStem stem = lastStem;
        if (stem != null && stem.worldData() == data) {
            live = stem.registries().compositeAccess().registry(net.minecraft.core.registries.Registries.LEVEL_STEM).orElse(null);
        }
        if (live == null) {
            // a server still in its constructor (not published yet) whose registries a mod's mixin read first
            net.minecraft.server.MinecraftServer seen = lastServer.get();
            if (seen != null && seen.getWorldData() == data) live = seen.registryAccess().registry(net.minecraft.core.registries.Registries.LEVEL_STEM).orElse(null);
        }
        if (live == null) {
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null && server.getWorldData() == data) {
                live = server.registryAccess().registry(net.minecraft.core.registries.Registries.LEVEL_STEM).orElse(null);
            }
        }
        net.minecraft.world.level.levelgen.WorldDimensions dims = live != null
                ? new net.minecraft.world.level.levelgen.WorldDimensions(live)
                : new net.minecraft.world.level.levelgen.WorldDimensions(java.util.Map.of());
        net.minecraft.world.level.levelgen.WorldGenSettings settings = new net.minecraft.world.level.levelgen.WorldGenSettings(data.worldGenOptions(), dims);
        if (live != null) LIVE_DIMENSIONS.put(settings, live);
        return settings;
    }

    /** 1.19.2 {@code WorldGenSettings.seed()}: the world options' seed (1.19.3 moved the options into {@code WorldOptions}). */
    public static long seed(net.minecraft.world.level.levelgen.WorldGenSettings settings) {
        return settings.options().seed();
    }

    /** 1.19.2 {@code WorldGenSettings.generateStructures()}: the world options'. */
    public static boolean generateStructures(net.minecraft.world.level.levelgen.WorldGenSettings settings) {
        return settings.options().generateStructures();
    }

    /** 1.19.2 {@code WorldGenSettings.generateBonusChest()}: the world options'. */
    public static boolean generateBonusChest(net.minecraft.world.level.levelgen.WorldGenSettings settings) {
        return settings.options().generateBonusChest();
    }

    /**
     * 1.19.2 {@code WorldGenSettings.dimensions()} (a {@code Registry<LevelStem>}; 1.19.3 holds a map): the live registry for settings from
     * {@link #worldGenSettings}, else a frozen registry holding the settings' dimensions.
     */
    public static Registry<net.minecraft.world.level.dimension.LevelStem> dimensions(net.minecraft.world.level.levelgen.WorldGenSettings settings) {
        Registry<net.minecraft.world.level.dimension.LevelStem> live = LIVE_DIMENSIONS.get(settings);
        if (live != null) return live;
        net.minecraft.core.MappedRegistry<net.minecraft.world.level.dimension.LevelStem> view = new net.minecraft.core.MappedRegistry<>(
                net.minecraft.core.registries.Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.stable());
        settings.dimensions().dimensions().forEach((k, v) -> view.register(k, v, net.minecraft.core.RegistrationInfo.BUILT_IN));
        view.freeze();
        return view;
    }

    private RegistryOps1192() {}

    public static <E> MapCodec<Registry<E>> retrieveRegistry(ResourceKey<? extends Registry<? extends E>> key) {
        return ExtraCodecs.retrieveContext(ops -> registry(ops, key));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <E> DataResult<Registry<E>> registry(com.mojang.serialization.DynamicOps<?> ops, ResourceKey<? extends Registry<? extends E>> key) {
        Registry<?> builtIn = BuiltInRegistries.REGISTRY.get(key.location());
        if (builtIn != null) return DataResult.success((Registry<E>) builtIn);
        if (ops instanceof RegistryOps<?> registryOps) {
            Optional<HolderGetter<E>> getter = registryOps.getter(key);
            if (getter.isPresent()) return DataResult.success(view((ResourceKey) key, getter.get()));
        }
        Registry<E> fallback = fallback((ResourceKey) key);
        if (fallback != null) return DataResult.success(fallback);
        return DataResult.error(() -> "Not a registry ops, and no registry " + key.location() + " to read against");
    }

    /** The world's registry of {@code key}, else the world generation stand-in for a 1.19.2 built-in key, else null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <E> Registry<E> fallback(ResourceKey<? extends Registry<E>> key) {
        var world = BuiltinRegistries1192.worldAccess();
        if (world != null) {
            Optional<? extends Registry<E>> found = world.registry((ResourceKey) key);
            if (found.isPresent()) return found.get();
        }
        return BuiltinRegistries1192.isStandInKey(key) ? BuiltinRegistries1192.standIn(key) : null;
    }

    /** A registry over a lookup: keys, values and tags from the lookup, the rest from {@link #fallback}. */
    @SuppressWarnings("unchecked")
    static <E> Registry<E> view(ResourceKey<? extends Registry<E>> key, HolderGetter<E> getter) {
        return (Registry<E>) Proxy.newProxyInstance(Registry.class.getClassLoader(), new Class<?>[] {Registry.class},
                (proxy, method, args) -> invoke(proxy, key, getter, method, args));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <E> Object invoke(Object proxy, ResourceKey<? extends Registry<E>> key, HolderGetter<E> getter, Method method, Object[] args)
            throws Throwable {
        String name = method.getName();
        int n = args == null ? 0 : args.length;
        switch (name) {
            case "equals":
                if (n == 1) return proxy == args[0];
                break;
            case "hashCode":
                if (n == 0) return System.identityHashCode(proxy);
                break;
            case "toString":
                if (n == 0) return "Registry[" + key.location() + " (data being read)]";
                break;
            case "key":
                if (n == 0) return key;
                break;
            case "getHolder":
                if (n == 1 && args[0] instanceof ResourceKey<?> k) return getter.get((ResourceKey<E>) k);
                if (n == 1 && args[0] instanceof ResourceLocation id) return getter.get(ResourceKey.create(key, id));
                break;
            case "getHolderOrThrow":
                if (n == 1 && args[0] instanceof ResourceKey<?> k) return getter.getOrThrow((ResourceKey<E>) k);
                break;
            case "get":
                if (n == 1 && args[0] instanceof ResourceKey<?> k) return getter.get((ResourceKey<E>) k).map(Holder::value).orElse(null);
                if (n == 1 && args[0] instanceof ResourceLocation id) return getter.get(ResourceKey.create(key, id)).map(Holder::value).orElse(null);
                break;
            case "getOrThrow":
                if (n == 1 && args[0] instanceof ResourceKey<?> k) return getter.getOrThrow((ResourceKey<E>) k).value();
                break;
            case "getOptional":
                if (n == 1 && args[0] instanceof ResourceKey<?> k) return getter.get((ResourceKey<E>) k).map(Holder::value);
                if (n == 1 && args[0] instanceof ResourceLocation id) return getter.get(ResourceKey.create(key, id)).map(Holder::value);
                break;
            case "containsKey":
                if (n == 1 && args[0] instanceof ResourceKey<?> k) return getter.get((ResourceKey<E>) k).isPresent();
                if (n == 1 && args[0] instanceof ResourceLocation id) return getter.get(ResourceKey.create(key, id)).isPresent();
                break;
            case "getTag":
                if (n == 1 && args[0] instanceof TagKey<?> t) return getter.get((TagKey<E>) t);
                break;
            case "getOrCreateTag":
                if (n == 1 && args[0] instanceof TagKey<?> t) return getter.getOrThrow((TagKey<E>) t);
                break;
            default:
                break;
        }
        Registry<E> fallback = fallback(key);
        if (fallback == null) {
            throw new UnsupportedOperationException("Registry " + key.location() + " is being read from data; " + name + " is not available yet");
        }
        try {
            return method.invoke(fallback, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
