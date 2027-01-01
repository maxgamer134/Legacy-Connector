package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.SwampHutPiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * 1.16's and 1.17's {@code SwamplandHutFeature} (forward stage A2). {@code StructureFeature.SWAMP_HUT}, typed as this class in 1.16, is the view of the
 * game's swamp huts; it answers 1.16's spawn lists of the hut's area (a witch; a cat), which mods read to spawn the hut's mobs themselves. A mod's own
 * subclass is a hut structure of its own: the game's hut piece at the chunk's corner.
 */
public class SwamplandHutFeature1171 extends VanillaStructureFeature1171 {
    private static final Supplier<List<MobSpawnSettings.SpawnerData>> SWAMPHUT_ENEMIES =
            Suppliers.memoize(() -> List.of(new MobSpawnSettings.SpawnerData(EntityType.WITCH, 1, 1, 1)));
    private static final Supplier<List<MobSpawnSettings.SpawnerData>> SWAMPHUT_ANIMALS =
            Suppliers.memoize(() -> List.of(new MobSpawnSettings.SpawnerData(EntityType.CAT, 1, 1, 1)));

    public SwamplandHutFeature1171(Codec<NoneFeatureConfiguration> codec) {
        super(codec, null);
    }

    SwamplandHutFeature1171(String name, String... structures) {
        super(NoneFeatureConfiguration.CODEC, name, structures);
    }

    @Override
    public StructureStartFactory1171<FeatureConfiguration> getStartFactory() {
        return new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<FeatureConfiguration> create(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box,
                    int references, long seed) {
                return new FeatureStart(feature, chunkX, chunkZ, box, references, seed);
            }
        };
    }

    @Override
    public List<MobSpawnSettings.SpawnerData> getSpecialEnemies() {
        return SWAMPHUT_ENEMIES.get();
    }

    @Override
    public List<MobSpawnSettings.SpawnerData> getSpecialAnimals() {
        return SWAMPHUT_ANIMALS.get();
    }

    /** 1.16's and 1.17's {@code SwamplandHutFeature.FeatureStart}: the hut piece at the chunk's corner. */
    public static class FeatureStart extends StructureStart1171<FeatureConfiguration> {
        public FeatureStart(StructureFeature1171<FeatureConfiguration> feature, int chunkX, int chunkZ, BoundingBox box, int references, long seed) {
            super(feature, chunkX, chunkZ, box, references, seed);
        }

        public FeatureStart(StructureFeature1171<FeatureConfiguration> feature, ChunkPos chunk, int references, long seed) {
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
            this.pieces.add(new SwampHutPiece(this.random, chunkX * 16, chunkZ * 16));
            this.calculateBoundingBox();
        }
    }
}
