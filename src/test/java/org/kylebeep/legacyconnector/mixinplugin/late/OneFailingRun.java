package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GenRegionForTests;

/**
 * The game's own {@code applyBiomeDecoration} over one chunk, twice: two structures and four ores whose places come from the random the game gives them.
 * With {@code throws} the first structure, one placement modifier and one feature throw; with {@code quiet} they do nothing instead. Says where every
 * block came ({@link OneFailingTest}).
 */
final class OneFailingRun {
    private static boolean fails;

    public static void main(String[] args) throws Exception {
        fails = args[0].equals("throws");
        org.kylebeep.legacyconnector.GameForTests.boot();
        var configured = registry(Registries.CONFIGURED_FEATURE);
        var placed = registry(Registries.PLACED_FEATURE);
        var ores = new BiomeGenerationSettings.PlainBuilder();
        for (var ore : Map.of("a", Blocks.COAL_ORE, "b_modifier", Blocks.COPPER_ORE, "c", Blocks.IRON_ORE, "d_feature", Blocks.LAPIS_ORE, "e", Blocks.EMERALD_ORE)
                .entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            var feature = add(configured, ore.getKey(), new ConfiguredFeature<>(new Ore(ore.getValue(), ore.getKey().equals("d_feature")), NoneFeatureConfiguration.INSTANCE));
            List<PlacementModifier> modifiers = ore.getKey().equals("b_modifier") ? List.of(new Broken()) : List.of();
            ores.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, add(placed, ore.getKey(), new PlacedFeature(feature, modifiers)));
        }
        // as a 1.16.5 mod gives one to a biome: in no registry
        ores.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, Holder.direct(new PlacedFeature(Holder.direct(
                new ConfiguredFeature<>(new Ore(Blocks.REDSTONE_ORE, true), NoneFeatureConfiguration.INSTANCE)), List.of())));
        var biomes = registry(Registries.BIOME);
        var biome = biomes.register(net.minecraft.world.level.biome.Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(1).downfall(0).mobSpawnSettings(MobSpawnSettings.EMPTY)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build()).generationSettings(ores.build()).build(), RegistrationInfo.BUILT_IN);
        var structures = registry(Registries.STRUCTURE);
        add(structures, "broken_house", new House(Blocks.BRICKS, Blocks.GOLD_BLOCK));
        add(structures, "house", new House(Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK));

        for (var made : List.of(configured, placed, biomes, structures)) made.freeze();   // its holders have their values from here on
        var region = GenRegionForTests.empty();
        Allocated.set(region.getLevel(), net.minecraft.world.level.Level.class, "registryAccess",
                new RegistryAccess.ImmutableRegistryAccess(List.of(configured, placed, biomes, structures)).freeze());
        region.in(region.getLevel());
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) region.with(new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, region, biomes, null));
        Allocated.set(region, net.minecraft.server.level.WorldGenRegion.class, "center", region.getChunk(0, 0));
        var generator = new NoiseBasedChunkGenerator(new FixedBiomeSource(biome), Holder.direct(NoiseGeneratorSettings.dummy()));
        var starts = new StructureManager(region, null, null) {
            @Override public boolean shouldGenerateStructures() { return true; }
            @Override public List<StructureStart> startsForStructure(SectionPos at, Structure of) { return List.of(((House) of).start()); }
        };
        for (int time = 0; time < 2; time++) {
            region.blocks.clear();
            try {
                generator.applyBiomeDecoration(region, region.getChunk(0, 0), starts);
            } catch (Throwable t) {
                System.out.println("escaped " + t);
            }
            var where = new TreeMap<String, java.util.TreeSet<String>>();
            region.blocks.forEach((pos, state) -> where.computeIfAbsent(state.getBlock().builtInRegistryHolder().key().location().getPath(), k -> new java.util.TreeSet<>())
                    .add(pos.toShortString().replace(", ", ",")));
            where.forEach((block, at) -> System.out.println("placed " + block + " " + at));
        }
        System.exit(0);
    }

    private static <T> MappedRegistry<T> registry(ResourceKey<Registry<T>> key) {
        return new MappedRegistry<>(key, com.mojang.serialization.Lifecycle.stable());
    }

    private static <T> Holder.Reference<T> add(MappedRegistry<T> to, String name, T what) {
        return to.register(ResourceKey.create(to.key(), ResourceLocation.fromNamespaceAndPath("newmod", name)), what, RegistrationInfo.BUILT_IN);
    }

    private static void spread(WorldGenLevel level, RandomSource random, Block block) {
        for (int i = 0; i < 5; i++) level.setBlock(new BlockPos(random.nextInt(16), random.nextInt(200), random.nextInt(16)), block.defaultBlockState(), 2);
    }

    private static final class Ore extends Feature<NoneFeatureConfiguration> {
        private final Block block;
        private final boolean broken;

        Ore(Block block, boolean broken) {
            super(NoneFeatureConfiguration.CODEC);
            this.block = block;
            this.broken = broken;
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> at) {
            if (broken) {
                if (fails) throw new IllegalStateException("a broken feature");
                return false;
            }
            spread(at.level(), at.random(), block);
            return true;
        }
    }

    private static final class Broken extends PlacementModifier {
        @Override
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            if (fails) throw new AbstractMethodError("a broken modifier");
            return Stream.empty();
        }

        @Override public PlacementModifierType<?> type() { return null; }
    }

    /** Two pieces; of the broken one the first throws once its blocks are there. */
    private static final class House extends Structure {
        private final Block first, second;

        House(Block first, Block second) {
            super(new StructureSettings(HolderSet.direct(), Map.of(), GenerationStep.Decoration.SURFACE_STRUCTURES, TerrainAdjustment.NONE));
            this.first = first;
            this.second = second;
        }

        StructureStart start() {
            return new StructureStart(this, new ChunkPos(0, 0), 0, new PiecesContainer(List.of(new Room(first, first == Blocks.BRICKS), new Room(second, false))));
        }

        @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) { return Optional.empty(); }
        @Override public StructureType<?> type() { return null; }
    }

    private static final class Room extends StructurePiece {
        private final Block block;
        private final boolean broken;

        Room(Block block, boolean broken) {
            super(null, 0, new BoundingBox(0, 0, 0, 15, 200, 15));
            this.block = block;
            this.broken = broken;
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos at) {
            spread(level, random, block);
            if (broken && fails) throw new NullPointerException("a broken piece");
        }

        @Override
        protected void addAdditionalSaveData(net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext context, net.minecraft.nbt.CompoundTag tag) { }
    }
}
