package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.List;
import java.util.stream.Stream;

/**
 * Runtime side of the loader's {@code BiomeSourceSuper1192Pass}: the biomes a 1.18.2 / 1.19.2 biome source handed to {@code BiomeSource}'s old
 * constructor (a stream or a list), kept by the source and answered from its {@code collectPossibleBiomes()}.
 */
public final class BiomeSources1192 {
    private BiomeSources1192() {}

    /** The old constructor's argument as a list (a stream is read once, as the old constructor did). */
    public static List<?> biomes(Object streamOrList) {
        if (streamOrList instanceof java.util.function.Supplier<?> lazy) return new LazyBiomes(lazy);
        // a null is a biome the world registries left out (one that could not be written as data): the source cannot make it
        List<?> raw;
        if (streamOrList instanceof Stream<?> s) raw = s.filter(java.util.Objects::nonNull).distinct().toList();
        else if (streamOrList instanceof List<?> l) raw = l.stream().filter(java.util.Objects::nonNull).toList();
        else return List.of();
        // (an empty one may be 1.16's, filled by the source's own constructor afterwards)
        if (!raw.isEmpty() && raw.stream().allMatch(e -> e instanceof net.minecraft.core.Holder<?>)) return raw;
        // 1.16's sources handed biomes or Supplier<Biome>s: holders of the world's registry, made on first use (the source may be decoded before
        // the server has its registries)
        return new OwnBiomes(raw);
    }

    /** The lists of the sources made with 1.16's biomes, by source (the sources live as long as their generators). */
    private static final java.util.Map<Object, OwnBiomes> OWN = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Called by a source's constructor once its superclass is made: {@code biomes} is what {@link #biomes} answered for it. */
    public static void made(Object source, List<?> biomes) {
        if (biomes instanceof OwnBiomes own) OWN.put(source, own);
    }

    /**
     * 1.16's {@code possibleBiomes} field of {@code source}: the list itself, so a constructor that fills it (BYG's nether and end sources hand an empty list
     * up and add the biomes of their config) fills the source's. Null for a source of another kind. The source's {@code possibleBiomes()} is not asked: 1.21.1 keeps its first
     * answer.
     */
    public static List<net.minecraft.world.level.biome.Biome> ownList(Object source) {
        OwnBiomes own = OWN.get(source);
        return own == null ? null : own.biomes();
    }

    /** What a 1.16 source holds (biomes, suppliers of one, or holders), growing as the mod adds to it; read as holders of the world's registry. */
    private static final class OwnBiomes extends java.util.AbstractList<Object> {
        private final List<Object> raw;
        private List<Object> holders;

        OwnBiomes(List<?> raw) {
            this.raw = new java.util.ArrayList<>(raw);
        }

        private synchronized List<Object> holders() {
            if (holders == null) holders = raw.stream().<Object>map(BiomeSources1192::holder).filter(java.util.Objects::nonNull).distinct().toList();
            return holders;
        }

        @Override
        public Object get(int index) {
            return holders().get(index);
        }

        @Override
        public int size() {
            return holders().size();
        }

        List<net.minecraft.world.level.biome.Biome> biomes() {
            return new java.util.AbstractList<>() {
                @Override
                public net.minecraft.world.level.biome.Biome get(int index) {
                    Object e = raw.get(index);
                    if (!(e instanceof net.minecraft.core.Holder<?>) && e instanceof java.util.function.Supplier<?> s) e = s.get();
                    return (net.minecraft.world.level.biome.Biome) (e instanceof net.minecraft.core.Holder<?> h ? h.value() : e);
                }

                @Override
                public int size() {
                    return raw.size();
                }

                @Override
                public void add(int index, net.minecraft.world.level.biome.Biome biome) {
                    synchronized (OwnBiomes.this) {
                        raw.add(index, biome);
                        holders = null;
                    }
                }

                @Override
                public net.minecraft.world.level.biome.Biome set(int index, net.minecraft.world.level.biome.Biome biome) {
                    synchronized (OwnBiomes.this) {
                        var before = get(index);
                        raw.set(index, biome);
                        holders = null;
                        return before;
                    }
                }

                @Override
                public net.minecraft.world.level.biome.Biome remove(int index) {
                    synchronized (OwnBiomes.this) {
                        var before = get(index);
                        raw.remove(index);
                        holders = null;
                        return before;
                    }
                }
            };
        }
    }

    /** A 1.16 biome entry (a biome, a supplier of one, or a holder) as a holder of the server's biome registry when it has the biome. */
    @SuppressWarnings("unchecked")
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> holder(Object entry) {
        Object e = entry;
        if (!(e instanceof net.minecraft.core.Holder<?>) && e instanceof java.util.function.Supplier<?> s) e = s.get();
        if (e instanceof net.minecraft.core.Holder<?> h) return (net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>) h;
        if (!(e instanceof net.minecraft.world.level.biome.Biome biome)) return null;
        return serverHolder(biome);
    }

    private static volatile net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> cachedFor;
    private static final java.util.Map<net.minecraft.world.level.biome.Biome, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> HOLDERS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A biome object a legacy mod hands back (a biome source's answer, its possible biomes) as the holder of the server's biome registry with its id.
     * A biome a mod built in code is not the registry's object (the registry holds the copy read from the data the layer wrote), so it is found by
     * the id the mod registered it under; vanilla's per-step feature list and feature placement read the registry's biome, and a nameless direct
     * biome's features are not in that list. Direct only for a biome no registration names. Cached per registry (sources answer it per column).
     */
    public static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> serverHolder(net.minecraft.world.level.biome.Biome biome) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (biome == null) return net.minecraft.core.Holder.direct(biome);
        if (server == null) {
            // asked while the world's data loads (vanilla reads a generator's possible biomes then, and keeps the answer): the registry being loaded
            // holds the same holders the server will have; only a biome object of that registry is looked up there (never one of an earlier world)
            // (a biome a mod built in code by the id it registered it under, as below)
            var loading = org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165.loadingRegistry();
            return loading == null ? unnamed(biome) : resolve(loading, biome);
        }
        var registry = server.registryAccess().registry(net.minecraft.core.registries.Registries.BIOME).orElse(null);
        if (registry == null) return net.minecraft.core.Holder.direct(biome);
        if (cachedFor != registry) {
            HOLDERS.clear();
            cachedFor = registry;
        }
        var cached = HOLDERS.get(biome);
        if (cached != null) return cached;
        var holder = resolve(registry, biome);
        if (HOLDERS.size() < 4096) HOLDERS.put(biome, holder);
        return holder;
    }

    /**
     * {@code biome} as a holder of {@code registry}: its own entry, else the entry under the id a mod registered the object under in code (the registry
     * holds the copy read from the data the layer wrote), else direct (which a chunk cannot save: "Unregistered holder").
     */
    public static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> resolve(net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> registry,
            net.minecraft.world.level.biome.Biome biome) {
        var key = registry.getResourceKey(biome);
        if (key.isPresent()) return registry.getHolderOrThrow(key.get());
        net.minecraft.resources.Identifier id = BuiltinRegistries1192.registeredHolder(net.minecraft.core.registries.Registries.BIOME, biome)
                .flatMap(net.minecraft.core.Holder::unwrapKey).map(net.minecraft.resources.ResourceKey::location)
                .orElseGet(() -> WorldgenData1192.idOf(net.minecraft.core.registries.Registries.BIOME, biome));
        // one of the game's own biomes read before a world (ForgeRegistries.BIOMES.getValue in a mod's class initializer): the world's copy has another object
        if (id == null) id = BuiltinRegistries1192.bootstrapName(net.minecraft.core.registries.Registries.BIOME, biome);
        if (id != null) {
            var found = registry.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id));
            if (found.isPresent()) return found.get();
        }
        return unnamed(biome);
    }

    /**
     * Whether the world's biome {@code holder} is the biome object a legacy mod holds: the registry's object, or the one the mod built in code and
     * registered under the holder's id (the registry holds the copy read from the data the layer wrote, so a mod's {@code b == myBiome} never
     * matches it; a biome search with such a test scanned its whole radius every time).
     */
    public static boolean is(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> holder, Object biome) {
        if (holder == null || biome == null) return false;
        if (holder.value() == biome) return true;
        var key = holder.unwrapKey();
        return key.isPresent() && WorldgenData1192.recordedValue(net.minecraft.core.registries.Registries.BIOME, key.get().location()) == biome;
    }

    /** The biome object a legacy mod knows for the world's {@code holder}: the one it built in code under the holder's id, else the registry's. */
    public static net.minecraft.world.level.biome.Biome legacyValue(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> holder) {
        var key = holder.unwrapKey();
        Object own = key.isPresent() ? WorldgenData1192.recordedValue(net.minecraft.core.registries.Registries.BIOME, key.get().location()) : null;
        return own instanceof net.minecraft.world.level.biome.Biome b ? b : holder.value();
    }

    private static final java.util.concurrent.atomic.AtomicInteger UNNAMED = new java.util.concurrent.atomic.AtomicInteger();

    /** A direct holder for a biome no registration names (a chunk holding it cannot be saved); the first few are reported with where they came from. */
    static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> unnamed(net.minecraft.world.level.biome.Biome biome) {
        int n = UNNAMED.getAndIncrement();
        if (n < 3) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").warn("A legacy mod handed back a biome no registration names ({}); chunks holding it "
                    + "cannot be saved", biome, n == 0 ? new Throwable("where the biome came from") : null);
        }
        return net.minecraft.core.Holder.direct(biome);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Stream stream(List biomes) {
        return biomes == null ? Stream.empty() : biomes.stream();
    }

    /** Forge 1.19.2's {@code BiomeSource(Supplier)}: the list is asked for on first use and kept, as Forge's memoized supplier did. */
    private static final class LazyBiomes extends java.util.AbstractList<Object> {
        private final java.util.function.Supplier<?> supplier;
        private volatile List<?> list;

        LazyBiomes(java.util.function.Supplier<?> supplier) {
            this.supplier = supplier;
        }

        private List<?> list() {
            List<?> l = list;
            if (l == null) list = l = biomes(supplier.get());
            return l;
        }

        @Override
        public Object get(int index) {
            return list().get(index);
        }

        @Override
        public int size() {
            return list().size();
        }
    }

    static {
        // the closed world's biome registry and holders
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            HOLDERS.clear();
            cachedFor = null;
        });
    }
}
