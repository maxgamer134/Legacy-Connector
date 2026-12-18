package org.kylepitcock.legacyconnector.v1_17_1.world.structure;

import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * A vanilla structure feature of 1.16 and 1.17 ({@code StructureFeature.VILLAGE}, {@code MINESHAFT}, ...), seen by its 1.21.1 structures: 1.18 split
 * several features into one structure per variant (five villages, seven ruined portals), so the view lists their ids. Mods name these constants to
 * ask the world about vanilla structures ({@code getStructureAt(pos, true, StructureFeature.VILLAGE)}), to list them as terrain adapting, or to keep
 * them off their own placement grid; the view answers the questions and places nothing of its own.
 */
public final class VanillaStructureFeature1171 extends StructureFeature1171<FeatureConfiguration> {
    private final String name;
    private final Set<ResourceLocation> structures;

    @SuppressWarnings({"unchecked", "rawtypes"})
    VanillaStructureFeature1171(String name, String... structures) {
        super((com.mojang.serialization.Codec) NoneFeatureConfiguration.CODEC);
        this.name = name;
        this.structures = java.util.Arrays.stream(structures).map(ResourceLocation::withDefaultNamespace).collect(Collectors.toUnmodifiableSet());
    }

    /** The ids of the 1.21.1 structures this feature became. */
    public Set<ResourceLocation> structures() {
        return structures;
    }

    /** Whether a structure of the world is one of this feature's. */
    public boolean matches(Holder<Structure> structure) {
        return structure.unwrapKey().map(k -> structures.contains(k.location())).orElse(false);
    }

    @Override
    public StructureStartFactory1171<FeatureConfiguration> getStartFactory() {
        return new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<FeatureConfiguration> create(StructureFeature1171<FeatureConfiguration> feature, net.minecraft.world.level.ChunkPos chunk,
                    int references, long seed) {
                return new StructureStart1171<>(feature, chunk, references, seed) {};
            }
        };
    }

    @Override
    public String getFeatureName() {
        return name;
    }

    @Override
    public String toString() {
        return "StructureFeature[" + name + "]";
    }
}
