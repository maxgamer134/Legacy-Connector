package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * 1.17.1's {@code StructureFeature.StructureStartFactory}: makes the start of a structure in a chunk. A 1.16.5 factory (forward stage A1; usually a
 * constructor reference {@code Start::new}) implements the 1.16 form with the chunk as two coordinates and a first bounding box; each form calls the
 * other, so a factory implements one of them.
 */
public interface StructureStartFactory1171<C extends FeatureConfiguration> {
    /** 1.14's form, with the biome: the one the layer calls; a factory of a later version answers it through its own. */
    default StructureStart1171<C> create(StructureFeature1171<C> feature, int chunkX, int chunkZ, net.minecraft.world.level.biome.Biome biome, BoundingBox box,
            int references, long seed) {
        return create(feature, new ChunkPos(chunkX, chunkZ), references, seed);
    }

    /** 1.17's form. */
    default StructureStart1171<C> create(StructureFeature1171<C> feature, ChunkPos chunk, int references, long seed) {
        return create(feature, chunk.x, chunk.z, org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.unknownBox(), references, seed);
    }

    /** 1.16's form. */
    default StructureStart1171<C> create(StructureFeature1171<C> feature, int chunkX, int chunkZ, BoundingBox box, int references, long seed) {
        return create(feature, new ChunkPos(chunkX, chunkZ), references, seed);
    }
}
