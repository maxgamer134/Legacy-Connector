package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * 1.16's and 1.17's {@code StrongholdFeature} (forward stage A2). {@code StructureFeature.STRONGHOLD} is the view of the game's strongholds as this
 * class; a mod's own subclass is a stronghold structure of its own: a chunk takes it when it is one of the world's stronghold ring positions (1.16's
 * {@code generator.hasStronghold(chunk)}, now the ring placement of the game's stronghold set), and the start grows the game's stronghold pieces until
 * they hold a portal room, then sinks them below sea level.
 */
public class StrongholdFeature1171 extends VanillaStructureFeature1171 {
    public StrongholdFeature1171(Codec<NoneFeatureConfiguration> codec) {
        super(codec, null);
    }

    StrongholdFeature1171(String name, String... structures) {
        super(NoneFeatureConfiguration.CODEC, name, structures);
    }

    @Override
    protected boolean isFeatureChunk(ChunkGenerator generator, BiomeSource biomeSource, long seed, WorldgenRandom random, int chunkX, int chunkZ,
            Biome biome, ChunkPos potential, FeatureConfiguration config) {
        return hasStronghold(generator, new ChunkPos(chunkX, chunkZ));
    }

    /**
     * 1.16's {@code ChunkGenerator.hasStronghold(chunk)}: a generator's own answer when its class declares one (its own stronghold layout), else the
     * chunk is one of the ring positions of the game's strongholds in the generator's level.
     */
    static boolean hasStronghold(ChunkGenerator generator, ChunkPos chunk) {
        Boolean own = org.kylebeep.legacyconnector.v1_16_5.world.Locate1165.ownHasStronghold(generator, chunk);
        if (own != null) return own;
        ServerLevel level = org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182.levelOf(generator);
        if (level == null) return false;
        Holder<StructureSet> set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getHolder(BuiltinStructureSets.STRONGHOLDS).orElse(null);
        if (set == null || !(set.value().placement() instanceof ConcentricRingsStructurePlacement rings)) return false;
        List<ChunkPos> positions = level.getChunkSource().getGeneratorState().getRingPositionsFor(rings);
        return positions != null && positions.contains(chunk);
    }

    @Override
    public StructureStartFactory1171<FeatureConfiguration> getStartFactory() {
        return new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<FeatureConfiguration> create(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box,
                    int references, long seed) {
                return new StrongholdStart(feature, chunkX, chunkZ, box, references, seed);
            }
        };
    }

    /** 1.16's and 1.17's {@code StrongholdFeature.StrongholdStart}. */
    public static class StrongholdStart extends StructureStart1171<FeatureConfiguration> {
        private final long seed;

        public StrongholdStart(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box, int references, long seed) {
            super(feature, chunkX, chunkZ, box, references, seed);
            this.seed = seed;
        }

        public StrongholdStart(StructureFeature1171<FeatureConfiguration> feature, ChunkPos chunk, int references, long seed) {
            super(feature, chunk, references, seed);
            this.seed = seed;
        }

        /**
         * 1.16 declared this start's piece generation with {@code NoneFeatureConfiguration} (javac bridged the general form to it), so a mod calls or
         * overrides that form; the general form 1.21.1's layer calls hands on to it.
         */
        @Override
        public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int chunkX, int chunkZ, Biome biome,
                FeatureConfiguration config) {
            generatePieces(registries, generator, templates, chunkX, chunkZ, biome,
                    config instanceof NoneFeatureConfiguration none ? none : NoneFeatureConfiguration.INSTANCE);
        }

        public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int chunkX, int chunkZ, Biome biome,
                NoneFeatureConfiguration config) {
            org.kylebeep.legacyconnector.core.worldgen.PieceLayouts.alone(() -> layOut(generator, chunkX, chunkZ));
        }

        private void layOut(ChunkGenerator generator, int chunkX, int chunkZ) {
            int attempt = 0;
            StrongholdPieces.StartPiece start;
            do {
                this.pieces.clear();
                this.boundingBox = org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.unknownBox();
                this.random.setLargeFeatureSeed(this.seed + (long) attempt++, chunkX, chunkZ);
                StrongholdPieces.resetPieces();
                start = new StrongholdPieces.StartPiece(this.random, (chunkX << 4) + 2, (chunkZ << 4) + 2);
                this.pieces.add(start);
                start.addChildren(start, this, this.random);
                List<StructurePiece> pending = start.pendingChildren;
                while (!pending.isEmpty()) {
                    StructurePiece piece = pending.remove(this.random.nextInt(pending.size()));
                    piece.addChildren(start, this, this.random);
                }
                this.calculateBoundingBox();
                this.moveBelowSeaLevel(generator.getSeaLevel(), Random1182.random(this.random), 10);
            } while (this.pieces.isEmpty() || start.portalRoomPiece == null);
        }
    }
}
