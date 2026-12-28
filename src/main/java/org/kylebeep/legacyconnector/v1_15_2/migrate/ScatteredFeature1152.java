package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.Codec;
import java.util.Random;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;

/**
 * Minecraft 1.14 and 1.15's {@code RandomScatteredFeature} (MCP {@code ScatteredStructure}): one structure per cell of a grid, at a random place in it.
 * 1.16 made the grid data ({@code StructureFeatureConfiguration}); here the structure's own methods give it, as mods override them.
 */
public abstract class ScatteredFeature1152<C extends FeatureConfiguration> extends StructureFeature1171<C> {
    public ScatteredFeature1152(Codec<C> configCodec) {
        super(configCodec);
    }

    /** The cell's size in chunks (vanilla read its temples' distance from the generator settings: 32). */
    protected int getSpacing(ChunkGenerator generator) {
        return 32;
    }

    /** The chunks kept free at a cell's far edge. */
    protected int getSeparation(ChunkGenerator generator) {
        return 8;
    }

    protected abstract int getRandomSalt();

    @Override
    protected ChunkPos getPotentialFeatureChunkFromLocationWithOffset(ChunkGenerator generator, Random random, int chunkX, int chunkZ, int offsetX, int offsetZ) {
        int spacing = Math.max(1, getSpacing(generator));
        int room = Math.max(1, spacing - getSeparation(generator));
        int cellX = Math.floorDiv(chunkX + spacing * offsetX, spacing);
        int cellZ = Math.floorDiv(chunkZ + spacing * offsetZ, spacing);
        WorldgenRandom own = org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.worldgen(random);
        own.setLargeFeatureWithSalt(Misc1152.worldSeed(generator), cellX, cellZ, getRandomSalt());
        return new ChunkPos(cellX * spacing + own.nextInt(room), cellZ * spacing + own.nextInt(room));
    }

    @Override
    public boolean isFeatureChunk(ChunkGenerator generator, Random random, int chunkX, int chunkZ) {
        ChunkPos chosen = getPotentialFeatureChunkFromLocationWithOffset(generator, random, chunkX, chunkZ, 0, 0);
        return chosen.x() == chunkX && chosen.z() == chunkZ
                && Structures1152.isValidStart(generator, Biomes1165.getNoiseBiome(generator.getBiomeSource(), (chunkX << 2) + 2, 16, (chunkZ << 2) + 2), this);
    }
}
