package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a read of a codec constant 1.21.1 does not have gives (SoftLink1201): not null, which a mod's own record codec calls {@code fieldOf} on while its
 * class initializes, but a codec that fails, naming the constant, when something is read or written with it.
 */
public final class MissingCodecs1201 {
    private MissingCodecs1201() {}

    private static String why(String name) {
        return "the codec " + name.replace('/', '.') + " does not exist in 1.21.1";
    }

    public static Codec<Object> codec(String name) {
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<Object, T>> decode(DynamicOps<T> ops, T input) {
                return DataResult.error(() -> why(name));
            }

            @Override
            public <T> DataResult<T> encode(Object input, DynamicOps<T> ops, T prefix) {
                return DataResult.error(() -> why(name));
            }
        };
    }

    public static MapCodec<Object> mapCodec(String name) {
        return codec(name).fieldOf("missing");
    }

    public static StreamCodec<Object, Object> streamCodec(String name) {
        return StreamCodec.of((buffer, value) -> {
            throw new UnsupportedOperationException(why(name));
        }, buffer -> {
            throw new UnsupportedOperationException(why(name));
        });
    }
}
