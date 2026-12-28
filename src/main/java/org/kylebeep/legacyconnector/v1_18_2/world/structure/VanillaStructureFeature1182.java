package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * A 1.21.1 structure type that is no 1.18.2 structure feature (vanilla's mineshaft, a native mod's type), seen as one: Forge 1.18.2's
 * {@code STRUCTURE_FEATURES} listed vanilla's features next to the mods' ones, and a mod listing it casts each entry ({@link Structures1182#feature}).
 * The view answers the type's registry name and codec; it has no 1.18.2 piece generator, so a structure a mod configures from it places nothing.
 */
public final class VanillaStructureFeature1182 extends StructureFeature1182<FeatureConfiguration> {
    private final StructureType<?> type;

    VanillaStructureFeature1182(StructureType<?> type) {
        this.type = type;
    }

    /** The 1.21.1 structure type this view stands for. */
    public StructureType<?> type() {
        return type;
    }

    /** Forge 1.18.2's {@code getRegistryName()}: the id of the structure type ({@code minecraft:mineshaft}). */
    public Identifier getRegistryName() {
        return BuiltInRegistries.STRUCTURE_TYPE.getKey(type);
    }

    /** The type's own codec (it reads 1.21.1 structures of that type, which are not 1.18.2 configured features). */
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public MapCodec<ConfiguredStructureFeature1182<FeatureConfiguration>> codec() {
        return (MapCodec) type.codec();
    }

    @Override
    public ConfiguredStructureFeature1182<FeatureConfiguration> configured(FeatureConfiguration config, TagKey<Biome> biomes, boolean adaptNoise,
            Map<MobCategory, StructureSpawnOverride> spawnOverrides) {
        org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.OTHER,
                "legacyconnector", "1.18.2 configured vanilla structure feature",
                () -> "A mod configured 1.18.2's " + getRegistryName() + " structure feature with its own configuration; 1.21.1's " + getRegistryName()
                        + " is no 1.18.2 feature with a piece generator, so that structure places nothing");
        return super.configured(config, biomes, adaptNoise, spawnOverrides);
    }

    @Override
    public String toString() {
        return "StructureFeature[" + getRegistryName() + "]";
    }
}
