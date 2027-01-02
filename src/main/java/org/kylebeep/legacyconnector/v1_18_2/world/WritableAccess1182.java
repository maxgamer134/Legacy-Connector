package org.kylebeep.legacyconnector.v1_18_2.world;

import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * 1.18.2's {@code RegistryAccess.Writable} (forward stage B class row): a registry access whose registries can still be written. 1.19.3 removed it (the
 * registries a world uses are built from data and frozen). A mod reaches it through {@code DimensionType.registerBuiltin} (its mixin registers its own
 * dimension types there: {@link DimensionTypes1182}) and {@code RegistryAccess.builtinCopy()} ({@link View#builtinCopy}); its two own methods ask the
 * registry and cast it, as 1.18.2's owned registries were writable.
 */
public interface WritableAccess1182 extends RegistryAccess {
    /** 1.18.2's {@code ownedWritableRegistry(key)}: the registry, when it can be written. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    default <E> Optional<WritableRegistry<E>> ownedWritableRegistry(ResourceKey<? extends Registry<? extends E>> key) {
        return this.registry(key).filter(r -> r instanceof WritableRegistry).map(r -> (WritableRegistry<E>) (WritableRegistry) r);
    }

    /** 1.18.2's {@code ownedWritableRegistryOrThrow(key)}. */
    default <E> WritableRegistry<E> ownedWritableRegistryOrThrow(ResourceKey<? extends Registry<? extends E>> key) {
        return this.<E>ownedWritableRegistry(key).orElseThrow(() -> new IllegalStateException("Missing writable registry: " + key));
    }

    /** {@code access} as a writable access (itself when it is one). */
    static WritableAccess1182 of(RegistryAccess access) {
        return access instanceof WritableAccess1182 w ? w : new View(null, access);
    }

    /** {@code rest} with {@code types} (when not null) as its dimension type registry. */
    static WritableAccess1182 withTypes(MappedRegistry<DimensionType> types, RegistryAccess rest) {
        return new View(types, rest);
    }

    /** {@link #of} and {@link #withTypes}: answers from {@code rest}, the dimension types from {@code types} when given. */
    record View(MappedRegistry<DimensionType> types, RegistryAccess rest) implements WritableAccess1182 {
        /** 1.18.2's {@code RegistryAccess.builtinCopy()} (call table; a class, not the interface, holds it): the built-in registries, writable where they are. */
        public static WritableAccess1182 builtinCopy() {
            return WritableAccess1182.of(org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.access());
        }

        /**
         * 1.18.2's {@code RegistryOps.createAndLoad(ops, access, files)} (call table): loaded every data entry into the access; 1.21.1's access
         * already holds them.
         */
        public static <E> net.minecraft.resources.RegistryOps<E> createAndLoad(com.mojang.serialization.DynamicOps<E> ops, WritableAccess1182 access,
                RegistryResourceAccess1182 files) {
            return net.minecraft.resources.RegistryOps.create(ops, access);
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <E> Optional<Registry<E>> registry(ResourceKey<? extends Registry<? extends E>> key) {
            if (types != null && key.equals(Registries.DIMENSION_TYPE)) return Optional.of((Registry<E>) (Registry) types);
            return rest.registry(key);
        }

        @Override
        public Stream<RegistryEntry<?>> registries() {
            if (types == null) return rest.registries();
            return Stream.concat(rest.registries().filter(e -> !e.key().equals(Registries.DIMENSION_TYPE)),
                    Stream.of(new RegistryEntry<>(Registries.DIMENSION_TYPE, types)));
        }
    }
}
