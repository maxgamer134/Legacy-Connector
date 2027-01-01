package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.mojang.serialization.Codec;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.PostPlacementProcessor1182;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * 1.16's and 1.17's {@code WoodlandMansionFeature} (forward stage A2). {@code StructureFeature.WOODLAND_MANSION} is the view of the game's mansions as
 * this class (a mod's {@code instanceof} holds); a mod's own subclass is a mansion structure of its own, placed as 1.16 placed one: every biome within
 * 32 blocks of the chunk's centre is one of the structure's, the lowest surface under the mansion's corners is at least 60, the start is the game's
 * mansion there, and placing it fills the ground under it with cobblestone (in world generation through the structure's post-placement step).
 */
public class WoodlandMansionFeature1171 extends VanillaStructureFeature1171 {
    public WoodlandMansionFeature1171(Codec<NoneFeatureConfiguration> codec) {
        super(codec, null);
    }

    WoodlandMansionFeature1171(String name, String... structures) {
        super(NoneFeatureConfiguration.CODEC, name, structures);
    }

    @Override
    protected boolean linearSeparation() {
        return false;
    }

    @Override
    protected boolean isFeatureChunk(ChunkGenerator generator, BiomeSource biomeSource, long seed, WorldgenRandom random, int chunkX, int chunkZ,
            Biome biome, ChunkPos potential, FeatureConfiguration config) {
        for (Holder<Biome> near : biomesWithin(biomeSource, generator, chunkX * 16 + 9, generator.getSeaLevel(), chunkZ * 16 + 9, 32)) {
            if (!validStart(near)) return false;
        }
        return true;
    }

    /**
     * World generation places the start through 1.21.1's {@code StructureStart.placeInChunk}, which ends in the structure's {@code afterPlace} (this
     * processor): the foundation is filled there, as 1.21.1's own mansion does it.
     */
    @Override
    public PostPlacementProcessor1182 getPostPlacementProcessor() {
        return (level, structures, generator, random, box, chunk, pieces) -> fillFoundation(level, box, pieces);
    }

    /**
     * 1.16's mansion foundation (1.21.1's {@code WoodlandMansionStructure.afterPlace} is the same code): in {@code box}, under every block of the
     * mansion's lowest floor that lies in one of its pieces, cobblestone down to the first solid block that is not a liquid, ending above the level's
     * lowest block (1.16: above y 1).
     */
    static void fillFoundation(WorldGenLevel level, BoundingBox box, PiecesContainer pieces) {
        if (pieces.isEmpty()) return;
        BoundingBox own = pieces.calculateBoundingBox();
        int floor = own.minY();
        int bottom = level.getMinBuildHeight();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); ++x) {
            for (int z = box.minZ(); z <= box.maxZ(); ++z) {
                pos.set(x, floor, z);
                if (level.isEmptyBlock(pos) || !own.isInside(pos) || !pieces.isInsidePiece(pos)) continue;
                for (int y = floor - 1; y > bottom; --y) {
                    pos.setY(y);
                    if (!level.isEmptyBlock(pos) && !level.getBlockState(pos).liquid()) break;
                    level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 2);
                }
            }
        }
    }

    @Override
    public StructureStartFactory1171<FeatureConfiguration> getStartFactory() {
        return new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<FeatureConfiguration> create(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box,
                    int references, long seed) {
                return new WoodlandMansionStart(feature, chunkX, chunkZ, box, references, seed);
            }
        };
    }

    /** 1.16's and 1.17's {@code WoodlandMansionFeature.WoodlandMansionStart}. */
    public static class WoodlandMansionStart extends StructureStart1171<FeatureConfiguration> {
        public WoodlandMansionStart(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box, int references, long seed) {
            super(feature, chunkX, chunkZ, box, references, seed);
        }

        public WoodlandMansionStart(StructureFeature1171<FeatureConfiguration> feature, ChunkPos chunk, int references, long seed) {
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
            int y = EndCityFeature1171.lowestCorner(rotation, chunkX, chunkZ, generator);
            if (y < 60) return;
            BlockPos pos = new BlockPos(chunkX * 16 + 8, y + 1, chunkZ * 16 + 8);
            List<WoodlandMansionPieces.WoodlandMansionPiece> list = new LinkedList<>();
            WoodlandMansionPieces.generateMansion(templates, pos, rotation, list, this.random);
            this.pieces.addAll(list);
            this.calculateBoundingBox();
        }

        /** 1.16: after the pieces, the ground under the mansion's floor is filled with cobblestone down to the first solid block. */
        @Override
        public void placeInChunk(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, java.util.Random random, BoundingBox box,
                ChunkPos chunk) {
            super.placeInChunk(level, structures, generator, random, box, chunk);
            fillFoundation(level, box, new PiecesContainer(this.pieces));
        }
    }
}
