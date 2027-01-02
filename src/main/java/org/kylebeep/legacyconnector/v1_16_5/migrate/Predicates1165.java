package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.advancements.critereon.EntityEquipmentPredicate;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CritCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LiveKeyHolderSet;

/**
 * 1.16's advancement predicate API where 1.17-1.20.5 changed it:
 * <ul>
 * <li>{@code MinMaxBounds.Floats} (float bounds) is {@code MinMaxBounds.Doubles}: see {@link Bounds1165};</li>
 * <li>{@code LocationPredicate.Builder.setBiome(key)}: the biome set of one key, matched by key whatever the world's biome registry holds (1.16
 * compared keys too);</li>
 * <li>{@code EntityEquipmentPredicate.Builder.head/chest/legs/feet(ItemPredicate)}: 1.20.5 takes item predicate builders; the built predicate is
 * set as is;</li>
 * <li>{@code BlockPredicate.fromJson(json)} / {@code serializeToJson()}: through the codec; 1.16's "any block" (JSON null) is the predicate without
 * conditions.</li>
 * </ul>
 */
public final class Predicates1165 {
    private Predicates1165() {}

    // ---- builders ----------------------------------------------------------------------------------------------------------------------------

    public static LocationPredicate.Builder setBiome(LocationPredicate.Builder builder, ResourceKey<Biome> biome) {
        return builder.setBiomes(new LiveKeyHolderSet<>(Registries.BIOME, List.of(biome)));
    }

    /** 1.17/1.18's {@code setStructure(key)} (1.16's {@code setFeature}): the structure of that key, whatever the world's registry holds. */
    public static LocationPredicate.Builder setStructure(LocationPredicate.Builder builder,
            ResourceKey<net.minecraft.world.level.levelgen.structure.Structure> structure) {
        return builder.setStructures(new LiveKeyHolderSet<>(Registries.STRUCTURE, List.of(structure)));
    }

    public static EntityEquipmentPredicate.Builder head(EntityEquipmentPredicate.Builder builder, ItemPredicate item) {
        return slot(builder, "head", item);
    }

    public static EntityEquipmentPredicate.Builder chest(EntityEquipmentPredicate.Builder builder, ItemPredicate item) {
        return slot(builder, "chest", item);
    }

    public static EntityEquipmentPredicate.Builder legs(EntityEquipmentPredicate.Builder builder, ItemPredicate item) {
        return slot(builder, "legs", item);
    }

    public static EntityEquipmentPredicate.Builder feet(EntityEquipmentPredicate.Builder builder, ItemPredicate item) {
        return slot(builder, "feet", item);
    }

    private static EntityEquipmentPredicate.Builder slot(EntityEquipmentPredicate.Builder builder, String slot, ItemPredicate item) {
        try {
            Field f = EntityEquipmentPredicate.Builder.class.getDeclaredField(slot);
            f.setAccessible(true);
            f.set(builder, Optional.ofNullable(item));
            return builder;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("EntityEquipmentPredicate.Builder has no field " + slot, e);
        }
    }

    // ---- block predicate JSON ----------------------------------------------------------------------------------------------------------------

    public static BlockPredicate blockFromJson(JsonElement json) {
        if (json == null || json.isJsonNull()) return BlockPredicate.Builder.block().build();
        BlockPredicate predicate = CritCompat.decode(BlockPredicate.CODEC, json);
        if (predicate == null) throw new com.google.gson.JsonSyntaxException("Invalid block predicate " + json);
        return predicate;
    }

    public static JsonElement blockToJson(BlockPredicate predicate) {
        JsonElement json = CritCompat.encode(BlockPredicate.CODEC, predicate);
        return json == null ? JsonNull.INSTANCE : json;
    }
}
