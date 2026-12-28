package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

/**
 * Forward stage A1: 1.16's single pool elements took their processor list as a {@code Supplier} (1.18: a holder). A mod's own element class (a subclass
 * whose constructor still takes the supplier, read by its codec through {@code processorsCodec()}) gets the supplier form from
 * {@link #processorsCodec()}, and its super call hands the holder on ({@link #holder}); a supplier this class made gives back the holder it wraps, so data
 * that named a processor list by id is written back by id.
 */
public final class PoolElements1165 {
    private PoolElements1165() {}

    /** A 1.16 processor-list supplier over a 1.18+ holder. */
    public record ProcessorSupplier(Holder<StructureProcessorList> holder) implements Supplier<StructureProcessorList> {
        @Override
        public StructureProcessorList get() {
            return holder.value();
        }
    }

    /** 1.16's {@code StructurePoolElement.processorsCodec()}: the {@code processors} field as a supplier. */
    public static <E extends StructurePoolElement> RecordCodecBuilder<E, Supplier<StructureProcessorList>> processorsCodec() {
        return StructureProcessorType.LIST_CODEC.<Supplier<StructureProcessorList>>xmap(ProcessorSupplier::new, PoolElements1165::holder)
                .fieldOf("processors")
                .forGetter(e -> e instanceof SinglePoolElement single ? new ProcessorSupplier(single.processors) : new ProcessorSupplier(empty()));
    }

    /**
     * A read of 1.16's {@code SinglePoolElement.processors} (a supplier; 1.18 made it a holder), by a mod's own element or its accessor: a supplier over
     * the element's holder, which gives the same holder back when handed to a constructor ({@link #holder}).
     */
    public static Supplier<StructureProcessorList> processors(SinglePoolElement element) {
        return new ProcessorSupplier(element.processors);
    }

    /** The holder a 1.16 processor-list supplier stands for (one made here gives its own; any other is a direct holder of its value). */
    public static Holder<StructureProcessorList> holder(Supplier<?> supplier) {
        if (supplier instanceof ProcessorSupplier s) return s.holder();
        if (supplier != null && supplier.get() instanceof StructureProcessorList list) return Holder.direct(list);
        return empty();
    }

    /** 1.16-1.20's {@code StructurePoolElementType.register(id, Codec)}: the type of a mod's pool element (1.20.5 types hold a map codec). */
    @SuppressWarnings("unchecked")
    public static <P extends StructurePoolElement> StructurePoolElementType<P> registerType(String id, Codec<P> codec) {
        MapCodec<P> map = MapCodec.assumeMapUnsafe(codec);
        StructurePoolElementType<P> type = () -> map;
        return (StructurePoolElementType<P>) org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(
                (net.minecraft.core.Registry) BuiltInRegistries.STRUCTURE_POOL_ELEMENT, Identifier.parse(id), type);
    }

    private static Holder<StructureProcessorList> empty() {
        return Holder.direct(new StructureProcessorList(List.of()));
    }

    // ---- feature pool elements (1.16: a Supplier<ConfiguredFeature>; 1.18+: a placed feature) --------------------------------------------------

    /** A 1.16 configured feature supplier that keeps the holder it was decoded from (so it encodes back as the same reference). */
    public record ConfiguredSupplier(Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> holder)
            implements Supplier<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> {
        @Override
        public net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> get() {
            return holder.value();
        }
    }

    private static volatile Codec<Supplier<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>> configuredSupplierCodec;

    /**
     * 1.16's {@code ConfiguredFeature.CODEC} (stage A1 field row): it decoded {@code Supplier<ConfiguredFeature>}s, which 1.16 code casts to; 1.21.1's
     * decodes holders. The same references and inline features, as suppliers.
     */
    public static Codec<Supplier<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>> configuredSupplierCodec() {
        Codec<Supplier<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>> c = configuredSupplierCodec;
        if (c == null) {
            c = net.minecraft.world.level.levelgen.feature.ConfiguredFeature.CODEC.xmap(ConfiguredSupplier::new, PoolElements1165::configuredHolder);
            configuredSupplierCodec = c;
        }
        return c;
    }

    /** A 1.16 configured feature supplier as a holder: its own holder when it came from a codec, else a direct holder of what it supplies. */
    @SuppressWarnings("unchecked")
    public static Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> configuredHolder(Supplier<?> supplier) {
        if (supplier instanceof ConfiguredSupplier c) return c.holder();
        Object v = supplier.get();
        if (v instanceof Holder<?> h) return (Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>) h;
        return Holder.direct((net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>) v);
    }

    /** 1.16's {@code new FeaturePoolElement(supplier, projection)} (also a subclass's super call): the configured feature placed as it is, as 1.16 placed it. */
    public static Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature> featureHolder(Supplier<?> supplier) {
        Object v = supplier instanceof ConfiguredSupplier ? null : supplier.get();
        if (v instanceof net.minecraft.world.level.levelgen.placement.PlacedFeature placed) return Holder.direct(placed);
        return Holder.direct(new net.minecraft.world.level.levelgen.placement.PlacedFeature(configuredHolder(supplier), List.of()));
    }

    /** 1.16's {@code FeaturePoolElement.feature} read by a subclass (its codec's getter): the configured feature as a supplier. */
    public static Supplier<?> featureSupplier(net.minecraft.world.level.levelgen.structure.pools.FeaturePoolElement element) {
        return new ConfiguredSupplier(element.feature.value().feature());
    }
}
