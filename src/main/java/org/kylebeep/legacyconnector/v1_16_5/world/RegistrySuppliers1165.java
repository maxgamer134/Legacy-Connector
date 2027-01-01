package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/**
 * 1.16's registry file codecs ({@code NoiseGeneratorSettings.CODEC}, {@code DimensionType.CODEC}, {@code Biome.CODEC}; stage A1 field rows) decoded
 * {@code Supplier}s, which 1.16 code keeps in its fields and passes on; 1.21.1's decode holders. The same references and inline values, as suppliers
 * that keep their holder, so a supplier handed back to the game (a generator's settings, a dimension's type) is the registered entry again.
 */
public final class RegistrySuppliers1165 {
    private RegistrySuppliers1165() {
    }

    /** A 1.16 supplier made from a holder. */
    public record HolderSupplier<T>(Holder<T> holder) implements Supplier<T> {
        @Override
        public T get() {
            return holder.value();
        }
    }

    private static volatile Codec<Supplier<NoiseGeneratorSettings>> noise;
    private static volatile Codec<Supplier<DimensionType>> dimensionType;
    private static volatile Codec<Supplier<Biome>> biome;

    public static Codec<Supplier<NoiseGeneratorSettings>> noiseSettingsCodec() {
        Codec<Supplier<NoiseGeneratorSettings>> c = noise;
        if (c == null) noise = c = suppliers(NoiseGeneratorSettings.CODEC);
        return c;
    }

    public static Codec<Supplier<DimensionType>> dimensionTypeCodec() {
        Codec<Supplier<DimensionType>> c = dimensionType;
        if (c == null) dimensionType = c = suppliers(DimensionType.CODEC);
        return c;
    }

    private static final java.util.Map<String, DimensionType> DIMENSION_TYPES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 1.16's {@code DimensionType.DEFAULT_OVERWORLD}, {@code DEFAULT_NETHER}, {@code DEFAULT_END}, {@code DEFAULT_OVERWORLD_CAVES}: the game's own dimension
     * type of that kind (1.18 made them data; the values are the game's built-in ones).
     */
    public static DimensionType dimensionType(String field) {
        return DIMENSION_TYPES.computeIfAbsent(field, f -> net.minecraft.data.registries.VanillaRegistries.createLookup()
                .lookupOrThrow(net.minecraft.core.registries.Registries.DIMENSION_TYPE).getOrThrow(constantKey(f)).value());
    }

    private static net.minecraft.resources.ResourceKey<DimensionType> constantKey(String field) {
        return switch (field) {
            case "DEFAULT_NETHER" -> net.minecraft.world.level.dimension.BuiltinDimensionTypes.NETHER;
            case "DEFAULT_END" -> net.minecraft.world.level.dimension.BuiltinDimensionTypes.END;
            case "DEFAULT_OVERWORLD_CAVES" -> net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_CAVES;
            default -> net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD;
        };
    }

    /**
     * The name of the game's dimension type {@code type} stands for when it is one of the constants above ({@link #dimensionType}), else null. By
     * identity: a type read from a world's data never equals its built-in copy (the light level providers inside have no equality).
     */
    static net.minecraft.resources.ResourceKey<DimensionType> constantName(DimensionType type) {
        for (var e : DIMENSION_TYPES.entrySet()) if (e.getValue() == type) return constantKey(e.getKey());
        return null;
    }

    public static Codec<Supplier<Biome>> biomeCodec() {
        Codec<Supplier<Biome>> c = biome;
        if (c == null) biome = c = suppliers(Biome.CODEC);
        return c;
    }

    private static volatile Codec<Supplier<net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList>> processorList;

    /** 1.16's {@code StructureProcessorType.LIST_CODEC}: a processor list by id or inline, as a supplier (mods' feature configurations hold one). */
    public static Codec<Supplier<net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList>> processorListCodec() {
        var c = processorList;
        if (c == null) processorList = c = suppliers(net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType.LIST_CODEC);
        return c;
    }

    private static <T> Codec<Supplier<T>> suppliers(Codec<Holder<T>> codec) {
        return codec.xmap(HolderSupplier::new, RegistrySuppliers1165::holder);
    }

    /** A 1.16 supplier as a holder: its own holder when it came from a codec, else a direct holder of what it supplies (null for null). */
    @SuppressWarnings("unchecked")
    public static <T> Holder<T> holder(Supplier<T> supplier) {
        if (supplier == null) return null;
        if (supplier instanceof HolderSupplier<T> h) return h.holder();
        Object v = supplier.get();
        if (v instanceof Holder<?> h) return (Holder<T>) h;
        // a biome: the world registry's entry (a chunk holding a direct biome cannot be saved), found by the id a mod registered it under in code
        if (v instanceof net.minecraft.world.level.biome.Biome biome) return (Holder<T>) (Holder<?>) org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.serverHolder(biome);
        return v == null ? null : Holder.direct((T) v);
    }
}
