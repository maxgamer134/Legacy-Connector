package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.kylebeep.legacyconnector.v1_16_5.world.Structures1165;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;

import java.util.Optional;
import java.util.Set;

/**
 * The biome and the structure of a 1.13.2 to 1.18.2 {@code LocationPredicate}, tested where the entity stands as {@code LocationPredicate.matches} did (the
 * loader writes it into the advancements of the old location triggers). A biome or a 1.18.2 structure is a key: one nothing registered matches nowhere.
 *
 * @param structure 1.18.2's configured structure feature, a structure of the world since 1.19
 * @param feature   a name in the map of structure features (1.13.2 to 1.17.1): inside a piece of any structure of that feature. A name the map does not
 *                  have was read as no structure at all, so the test passed anywhere
 */
public record OldPlace1182(Optional<ResourceKey<Biome>> biome, Optional<ResourceKey<Structure>> structure, Optional<String> feature) implements LootItemCondition {
    public static final MapCodec<OldPlace1182> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceKey.codec(Registries.BIOME).optionalFieldOf("biome").forGetter(OldPlace1182::biome),
            ResourceKey.codec(Registries.STRUCTURE).optionalFieldOf("structure").forGetter(OldPlace1182::structure),
            com.mojang.serialization.Codec.STRING.optionalFieldOf("feature").forGetter(OldPlace1182::feature)).apply(i, OldPlace1182::new));
    public static final LootItemConditionType TYPE = new LootItemConditionType(CODEC);

    @Override
    public LootItemConditionType getType() {
        return TYPE;
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.THIS_ENTITY);
    }

    @Override
    public boolean test(LootContext context) {
        Entity entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        return entity != null && matches(context.getLevel(), BlockPos.containing(entity.getX(), entity.getY(), entity.getZ()));
    }

    boolean matches(ServerLevel level, BlockPos pos) {
        StructureFeature1171<?> named = feature.map(OldPlace1182::named).orElse(null);
        if (biome.isEmpty() && structure.isEmpty() && named == null) return true;
        if (!level.isLoaded(pos)) return false;
        if (biome.isPresent() && !level.getBiome(pos).is(biome.get())) return false;
        if (structure.isPresent() && !level.structureManager().getStructureWithPieceAt(pos, h -> h.is(structure.get())).isValid()) return false;
        return named == null || level.structureManager().getStructureWithPieceAt(pos, h -> Structures1165.matches(h, named)).isValid();
    }

    static StructureFeature1171<?> named(String name) {
        return StructureFeature1171.STRUCTURES_REGISTRY.get(name);
    }
}
