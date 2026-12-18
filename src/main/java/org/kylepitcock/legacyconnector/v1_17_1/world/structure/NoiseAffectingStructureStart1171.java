package org.kylepitcock.legacyconnector.v1_17_1.world.structure;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * 1.17.1's {@code NoiseAffectingStructureStart}: a start whose structure adapts the terrain around it. 1.21.1 adapts the terrain per structure: a feature
 * with such a start gets it (ConfiguredStructureFeature1171#terrainAdaptation), as do the features in {@code NOISE_AFFECTING_FEATURES}.
 */
public abstract class NoiseAffectingStructureStart1171<C extends FeatureConfiguration> extends StructureStart1171<C> {
    public NoiseAffectingStructureStart1171(StructureFeature1171<C> feature, ChunkPos chunkPos, int references, long seed) {
        super(feature, chunkPos, references, seed);
        Structures1171.adaptsTerrain(feature);
    }

    /** 1.16's {@code BeardedStructureStart(feature, chunkX, chunkZ, box, references, seed)}. */
    public NoiseAffectingStructureStart1171(StructureFeature1171<C> feature, int chunkX, int chunkZ,
            net.minecraft.world.level.levelgen.structure.BoundingBox box, int references, long seed) {
        super(feature, chunkX, chunkZ, box, references, seed);
        Structures1171.adaptsTerrain(feature);
    }
}
