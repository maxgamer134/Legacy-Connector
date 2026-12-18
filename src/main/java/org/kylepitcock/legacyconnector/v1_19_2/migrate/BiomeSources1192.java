package org.kylepitcock.legacyconnector.v1_19_2.migrate;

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
        if (raw.stream().allMatch(e -> e instanceof net.minecraft.core.Holder<?>)) return raw;
        // 1.16's sources handed biomes or Supplier<Biome>s: holders of the world's registry, made on first use (the source may be decoded before
        // the server has its registries)
        return new LazyBiomes(() -> raw.stream().map(BiomeSources1192::holder).filter(java.util.Objects::nonNull).distinct().toList());
    }

    /** A 1.16 biome entry (a biome, a supplier of one, or a holder) as a holder of the server's biome registry when it has the biome. */
    @SuppressWarnings("unchecked")
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> holder(Object entry) {
        Object e = entry;
        if (!(e instanceof net.minecraft.core.Holder<?>) && e instanceof java.util.function.Supplier<?> s) e = s.get();
        if (e instanceof net.minecraft.core.Holder<?> h) return (net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>) h;
        if (!(e instanceof net.minecraft.world.level.biome.Biome biome)) return null;
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            var registry = server.registryAccess().registry(net.minecraft.core.registries.Registries.BIOME);
            if (registry.isPresent()) return registry.get().wrapAsHolder(biome);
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
}
