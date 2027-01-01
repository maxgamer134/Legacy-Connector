package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/**
 * 1.16/1.17's {@code RegistryLookupCodec} (1.18 replaced it with {@code RegistryOps.retrieveRegistry}, 1.19.3 with holder getters): a map codec that
 * writes nothing and reads the registry of the running game (chunk generators kept their biome registry this way). The registry comes from the
 * world (on a server's player what the server sent), else from the static registries, else (while the data pack loads, before the server has registries) from the decoding ops' registry.
 */
public final class RegistryLookupCodec1171<E> extends MapCodec<Registry<E>> {
    private final ResourceKey<? extends Registry<E>> key;

    private RegistryLookupCodec1171(ResourceKey<? extends Registry<E>> key) {
        this.key = key;
    }

    public static <E> RegistryLookupCodec1171<E> create(ResourceKey<? extends Registry<E>> key) {
        return new RegistryLookupCodec1171<>(key);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> DataResult<Registry<E>> decode(DynamicOps<T> ops, MapLike<T> input) {
        var world = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.worldAccess();
        Registry<E> r = world != null ? world.registry(key).orElse(null) : null;
        if (r == null) r = (Registry<E>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(((ResourceKey) key).location());
        if (r == null && ops instanceof net.minecraft.resources.RegistryOps<?> registryOps) r = fromOwner(registryOps.owner((ResourceKey) key).orElse(null));
        if (r != null && net.minecraft.core.registries.Registries.BIOME.equals(key)) {
            org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165.loading((Registry<net.minecraft.world.level.biome.Biome>) (Registry<?>) r);
        }
        return r != null ? DataResult.success(r) : DataResult.error(() -> "Legacy Connector: no registry " + key.location() + " to read yet");
    }

    private static final java.util.Map<Class<?>, java.util.Optional<java.lang.reflect.Field>> OUTER = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The registry behind a holder owner while the data pack loads (no server yet: a dimension's generator codec reads the biome registry then). The
     * loading ops' owner is the registry's own lookup, an inner object of the registry; its enclosing registry is read from its one field of a registry
     * type. Null when the owner is not such an object.
     */
    @SuppressWarnings("unchecked")
    static <E> Registry<E> fromOwner(Object owner) {
        if (owner == null) return null;
        if (owner instanceof Registry<?> reg) return (Registry<E>) reg;
        java.lang.reflect.Field f = OUTER.computeIfAbsent(owner.getClass(), c -> {
            for (java.lang.reflect.Field field : c.getDeclaredFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers()) && Registry.class.isAssignableFrom(field.getType())) {
                    try {
                        field.setAccessible(true);
                        return java.util.Optional.of(field);
                    } catch (RuntimeException e) {
                        return java.util.Optional.empty();
                    }
                }
            }
            return java.util.Optional.empty();
        }).orElse(null);
        if (f == null) return null;
        try {
            return (Registry<E>) f.get(owner);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    @Override
    public <T> RecordBuilder<T> encode(Registry<E> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
        return prefix;
    }

    @Override
    public <T> Stream<T> keys(DynamicOps<T> ops) {
        return Stream.empty();
    }

    @Override
    public String toString() {
        return "RegistryLookupCodec[" + key + "]";
    }
}
