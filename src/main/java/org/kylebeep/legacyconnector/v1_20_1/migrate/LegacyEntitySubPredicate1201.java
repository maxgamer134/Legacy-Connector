package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.BiMap;
import com.google.common.collect.ImmutableBiMap;
import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.advancements.criterion.EntitySubPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * 1.20.1's {@code EntitySubPredicate.Type} (reads a sub-predicate from the JSON object of "type_specific") and {@code EntitySubPredicate.Types.TYPES}
 * (the type names). 1.21.1 keeps map codecs in a registry instead. These stand in for the two, so a mod that reads the type map, makes a type of its
 * own or returns one from its sub-predicate's {@code type()} links; each listed type reads through the 1.21.1 type's codec, as the layer reads every
 * 1.20.1 predicate ({@link CritCompat#decode}: a field whose JSON format changed since, such as a player's single game mode, does not read).
 */
public final class LegacyEntitySubPredicate1201 {
    private LegacyEntitySubPredicate1201() {}

    /** 1.20.1's {@code EntitySubPredicate.Type}. */
    @FunctionalInterface
    public interface Type {
        EntitySubPredicate deserialize(JsonObject json);
    }

    /** 1.20.1's {@code EntitySubPredicate.Types}. */
    public static final class Types {
        private Types() {}

        /**
         * The types the game reads, by 1.20.1's names (a vanilla type by its plain path, as "player"; others by full id). Read once, when a mod first
         * uses the class, from the 1.21.1 registry (filled at bootstrap, before any mod code runs).
         */
        public static final BiMap<String, Type> TYPES = build();

        private static BiMap<String, Type> build() {
            ImmutableBiMap.Builder<String, Type> out = ImmutableBiMap.builder();
            for (Map.Entry<net.minecraft.resources.ResourceKey<MapCodec<? extends EntitySubPredicate>>, MapCodec<? extends EntitySubPredicate>> e
                    : BuiltInRegistries.ENTITY_SUB_PREDICATE_TYPE.entrySet()) {
                Identifier id = e.getKey().identifier();
                MapCodec<? extends EntitySubPredicate> codec = e.getValue();
                out.put(id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) ? id.getPath() : id.toString(),
                        json -> CritCompat.decode(codec.codec(), json));
            }
            return out.buildOrThrow();
        }
    }
}
