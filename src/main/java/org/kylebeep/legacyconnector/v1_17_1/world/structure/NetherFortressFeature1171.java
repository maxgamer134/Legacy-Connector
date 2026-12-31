package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * 1.16's and 1.17's {@code NetherFortressFeature} (forward stage A2). {@code StructureFeature.NETHER_BRIDGE} is the view of the game's fortresses as this
 * class (a mod also reads the constant through this class); a mod's own subclass is a fortress structure of its own, placed as 1.16 placed one: two
 * chunks in five of the grid's take it, and the start grows the game's fortress pieces from a bridge crossing, then sits between y 48 and 70. Its area
 * spawns 1.16's fortress mobs.
 */
public class NetherFortressFeature1171 extends VanillaStructureFeature1171 {
    private static final Supplier<List<MobSpawnSettings.SpawnerData>> FORTRESS_ENEMIES = Suppliers.memoize(() -> List.of(
            new MobSpawnSettings.SpawnerData(EntityType.BLAZE, 10, 2, 3),
            new MobSpawnSettings.SpawnerData(EntityType.ZOMBIFIED_PIGLIN, 5, 4, 4),
            new MobSpawnSettings.SpawnerData(EntityType.WITHER_SKELETON, 8, 5, 5),
            new MobSpawnSettings.SpawnerData(EntityType.SKELETON, 2, 5, 5),
            new MobSpawnSettings.SpawnerData(EntityType.MAGMA_CUBE, 3, 4, 4)));

    public NetherFortressFeature1171(Codec<NoneFeatureConfiguration> codec) {
        super(codec, null);
    }

    NetherFortressFeature1171(String name, String... structures) {
        super(NoneFeatureConfiguration.CODEC, name, structures);
    }

    @Override
    protected boolean isFeatureChunk(ChunkGenerator generator, BiomeSource biomeSource, long seed, WorldgenRandom random, int chunkX, int chunkZ,
            Biome biome, ChunkPos potential, FeatureConfiguration config) {
        return random.nextInt(5) < 2;
    }

    @Override
    public StructureStartFactory1171<FeatureConfiguration> getStartFactory() {
        return new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<FeatureConfiguration> create(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box,
                    int references, long seed) {
                return new NetherBridgeStart(feature, chunkX, chunkZ, box, references, seed);
            }
        };
    }

    @Override
    public List<MobSpawnSettings.SpawnerData> getSpecialEnemies() {
        return FORTRESS_ENEMIES.get();
    }

    /** 1.16's and 1.17's {@code NetherFortressFeature.NetherBridgeStart}. */
    public static class NetherBridgeStart extends StructureStart1171<FeatureConfiguration> {
        public NetherBridgeStart(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box, int references, long seed) {
            super(feature, chunkX, chunkZ, box, references, seed);
        }

        public NetherBridgeStart(StructureFeature1171<FeatureConfiguration> feature, ChunkPos chunk, int references, long seed) {
            super(feature, chunk, references, seed);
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
            NetherFortressPieces.StartPiece start = new NetherFortressPieces.StartPiece(this.random, (chunkX << 4) + 2, (chunkZ << 4) + 2);
            this.pieces.add(start);
            start.addChildren(start, this, this.random);
            List<StructurePiece> pending = start.pendingChildren;
            while (!pending.isEmpty()) {
                StructurePiece piece = pending.remove(this.random.nextInt(pending.size()));
                piece.addChildren(start, this, this.random);
            }
            this.calculateBoundingBox();
            this.moveInsideHeights(org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(this.random), 48, 70);
        }
    }
}
