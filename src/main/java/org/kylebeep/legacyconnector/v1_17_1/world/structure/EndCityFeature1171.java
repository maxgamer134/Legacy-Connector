package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * 1.16's and 1.17's {@code EndCityFeature} (forward stage A2). {@code StructureFeature.END_CITY} is the view of the game's end cities as this class; a
 * mod's own subclass is an end city structure of its own, placed as 1.16 placed one: the lowest surface under the city's four corners (turned by a
 * rotation drawn from the chunk) must be at least 60, and the start is the game's house tower there.
 */
public class EndCityFeature1171 extends VanillaStructureFeature1171 {
    public EndCityFeature1171(Codec<NoneFeatureConfiguration> codec) {
        super(codec, null);
    }

    EndCityFeature1171(String name, String... structures) {
        super(NoneFeatureConfiguration.CODEC, name, structures);
    }

    @Override
    protected boolean linearSeparation() {
        return false;
    }

    @Override
    protected boolean isFeatureChunk(ChunkGenerator generator, BiomeSource biomeSource, long seed, WorldgenRandom random, int chunkX, int chunkZ,
            Biome biome, ChunkPos potential, FeatureConfiguration config) {
        return getYPositionForFeature(chunkX, chunkZ, generator) >= 60;
    }

    /** 1.16's lowest surface under the four corners of a city at this chunk (the rotation from a random seeded by the chunk alone). */
    static int getYPositionForFeature(int chunkX, int chunkZ, ChunkGenerator generator) {
        Rotation rotation = Rotation.values()[new java.util.Random((long) (chunkX + chunkZ * 10387313)).nextInt(Rotation.values().length)];
        return lowestCorner(rotation, chunkX, chunkZ, generator);
    }

    /** The lowest surface under the corners of a 5 by 5 footprint at the chunk's middle, turned by {@code rotation} (1.16's end city and mansion). */
    static int lowestCorner(Rotation rotation, int chunkX, int chunkZ, ChunkGenerator generator) {
        int dx = 5;
        int dz = 5;
        if (rotation == Rotation.CLOCKWISE_90) {
            dx = -5;
        } else if (rotation == Rotation.CLOCKWISE_180) {
            dx = -5;
            dz = -5;
        } else if (rotation == Rotation.COUNTERCLOCKWISE_90) {
            dz = -5;
        }
        int x = (chunkX << 4) + 7;
        int z = (chunkZ << 4) + 7;
        int a = firstOccupiedHeight(generator, x, z);
        int b = firstOccupiedHeight(generator, x, z + dz);
        int c = firstOccupiedHeight(generator, x + dx, z);
        int d = firstOccupiedHeight(generator, x + dx, z + dz);
        return Math.min(Math.min(a, b), Math.min(c, d));
    }

    @Override
    public StructureStartFactory1171<FeatureConfiguration> getStartFactory() {
        return new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<FeatureConfiguration> create(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box,
                    int references, long seed) {
                return new EndCityStart(feature, chunkX, chunkZ, box, references, seed);
            }
        };
    }

    /** 1.16's and 1.17's {@code EndCityFeature.EndCityStart}. */
    public static class EndCityStart extends StructureStart1171<FeatureConfiguration> {
        public EndCityStart(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box, int references, long seed) {
            super(feature, chunkX, chunkZ, box, references, seed);
        }

        public EndCityStart(StructureFeature1171<FeatureConfiguration> feature, ChunkPos chunk, int references, long seed) {
            super(feature, chunk, references, seed);
        }

        /** 1.16 declared the form with {@code NoneFeatureConfiguration}: a mod calls or overrides that one, and the general form hands on to it. */
        @Override
        public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int chunkX, int chunkZ, Biome biome,
                FeatureConfiguration config) {
            generatePieces(registries, generator, templates, chunkX, chunkZ, biome,
                    config instanceof NoneFeatureConfiguration none ? none : NoneFeatureConfiguration.INSTANCE);
        }

        public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int chunkX, int chunkZ, Biome biome,
                NoneFeatureConfiguration config) {
            Rotation rotation = Rotation.getRandom(this.random);
            int y = getYPositionForFeature(chunkX, chunkZ, generator);
            if (y < 60) return;
            BlockPos pos = new BlockPos(chunkX * 16 + 8, y, chunkZ * 16 + 8);
            EndCityPieces.startHouseTower(templates, pos, rotation, this.pieces, this.random);
            this.calculateBoundingBox();
        }
    }
}
