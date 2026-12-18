package org.kylepitcock.legacyconnector.v1_16_5.world;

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

    public static Codec<Supplier<Biome>> biomeCodec() {
        Codec<Supplier<Biome>> c = biome;
        if (c == null) biome = c = suppliers(Biome.CODEC);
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
        return v == null ? null : Holder.direct((T) v);
    }
}
