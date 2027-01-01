package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleRandomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.placement.NoiseBasedCountPlacement;
import net.minecraft.world.level.levelgen.placement.NoiseThresholdCountPlacement;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.world.ConfiguredDecorator1171;
import org.kylebeep.legacyconnector.v1_17_1.world.DecoratedFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.DefaultFlowerFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171;
import org.kylebeep.legacyconnector.v1_17_1.world.NoiseCountFactorDecoratorConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.NoiseDependantDecoratorConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.RandomPatchConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.SimpleBlockPlacer1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;

/** Helpers behind the 1.16 world generation rows of 2026-12-18 (decorators, decorated features, configurations, structure constants, trees). */
class WorldgenRows1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void noiseDecoratorsBecomeTheGamesNoiseCountPlacements() {
        List<PlacementModifier> threshold = FeatureDecorator1171.COUNT_NOISE.configured(new NoiseDependantDecoratorConfiguration1171(-0.8D, 5, 10)).modifiers();
        assertEquals(1, threshold.size());
        assertInstanceOf(NoiseThresholdCountPlacement.class, threshold.get(0));
        List<PlacementModifier> biased = FeatureDecorator1171.COUNT_NOISE_BIASED.configured(new NoiseCountFactorDecoratorConfiguration1171(80, 80.0D, 0.3D)).modifiers();
        assertEquals(1, biased.size());
        assertInstanceOf(NoiseBasedCountPlacement.class, biased.get(0));
    }

    @Test
    void decoratedConfigurationKeepsItsFeatureAndDecorator() {
        ConfiguredFeature<?, ?> inner = new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
        ConfiguredDecorator1171 decorator = FeatureDecorator1171.COUNT_NOISE.configured(new NoiseDependantDecoratorConfiguration1171(0.0D, 1, 2));
        DecoratedFeature1171.Config config = DecoratedFeature1171.config1171(() -> inner, decorator);
        assertSame(inner, DecoratedFeature1171.feature1171(config).get());
        assertEquals(decorator.modifiers(), DecoratedFeature1171.decorator1171(config).modifiers());
    }

    @Test
    void oreConfigurationAnswersItsOneTarget() {
        OreConfiguration ore = new OreConfiguration(new BlockMatchTest(Blocks.STONE), Blocks.DIAMOND_ORE.defaultBlockState(), 8);
        assertSame(Blocks.DIAMOND_ORE.defaultBlockState(), FeatureConfigs1165.oreState(ore));
        assertInstanceOf(BlockMatchTest.class, FeatureConfigs1165.oreTarget(ore));
    }

    @Test
    void simpleRandomListKeepsEveryFeature() {
        ConfiguredFeature<?, ?> a = new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
        ConfiguredFeature<?, ?> b = new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE);
        SimpleRandomFeatureConfiguration config = FeatureConfigs1165.simpleRandom(List.of((java.util.function.Supplier<?>) () -> a, (java.util.function.Supplier<?>) () -> b));
        var back = FeatureConfigs1165.simpleRandomFeatures(config);
        assertEquals(2, back.size());
        assertSame(a, back.get(0).get());
        assertSame(b, back.get(1).get());
    }

    @Test
    void structureConstantsStandForTheGamesStructures() {
        var plains = StructureFeatures1165.field("VILLAGE_PLAINS");
        assertSame(plains, StructureFeatures1165.field("VILLAGE_PLAINS"));
        assertSame(StructureFeature1171.VILLAGE, plains.feature);
        assertEquals(ResourceLocation.withDefaultNamespace("village_plains"), StructureFeatures1165.structureOf(plains));
        assertEquals(ResourceLocation.withDefaultNamespace("shipwreck_beached"), StructureFeatures1165.structureOf(StructureFeatures1165.field("SHIPWRECH_BEACHED")));
        assertEquals(ResourceLocation.withDefaultNamespace("fortress"), StructureFeatures1165.structureOf(StructureFeatures1165.field("NETHER_BRIDGE")));
        assertNull(StructureFeatures1165.structureOf(new Object()));
    }

    @Test
    void erodedBadlandsAndFrozenOceanBuildersRaiseTheirExtensions() {
        var config = org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.CONFIG_HELL;
        // it raises its pillars itself
        assertNull(SurfaceExtensions1165.tagOf(new org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165(
                org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.ERODED_BADLANDS, config)));
        assertSame(SurfaceExtensions1165.FROZEN_OCEAN, SurfaceExtensions1165.tagOf(new org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165(
                org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.FROZEN_OCEAN, config)));
        assertNull(SurfaceExtensions1165.tagOf(new org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165(
                org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.BADLANDS, config)));
        // a biome outside the tags: the vanilla key test alone decides
        var plains = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        assertFalse(SurfaceExtensions1165.extends116(plains, net.minecraft.world.level.biome.Biomes.ERODED_BADLANDS));
        assertFalse(SurfaceExtensions1165.extends116(plains, net.minecraft.world.level.biome.Biomes.DESERT));
        assertTrue(SurfaceExtensions1165.json(List.of("m:hoodoos")).contains("\"required\":false"));
    }

    @Test
    void defaultLandStructuresAre116s() {
        var lookup = net.minecraft.data.registries.VanillaRegistries.createLookup();
        var builder = new net.minecraft.world.level.biome.BiomeGenerationSettings.Builder(
                lookup.lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE),
                lookup.lookupOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_CARVER));
        BiomeMembers1165.addDefaultOverworldLandStructures(builder);
        // 1.16.5: mineshaft and stronghold, joined to those structures' biome tags once the biome built in code has an id
        assertEquals(List.of(ResourceLocation.withDefaultNamespace("mineshaft"), ResourceLocation.withDefaultNamespace("stronghold")),
                BiomeTerrain1165.pendingStarts(builder));
        var mesa = new net.minecraft.world.level.biome.BiomeGenerationSettings.Builder(
                lookup.lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE),
                lookup.lookupOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_CARVER));
        BiomeMembers1165.addDefaultOverworldLandMesaStructures(mesa);
        assertEquals(List.of(ResourceLocation.withDefaultNamespace("mineshaft_mesa"), ResourceLocation.withDefaultNamespace("stronghold")),
                BiomeTerrain1165.pendingStarts(mesa));
        // the reverse lookup's constant for a vanilla structure
        assertSame(StructureFeatures1165.field("STRONGHOLD"), StructureFeatures1165.constantFor(ResourceLocation.withDefaultNamespace("stronghold")));
        assertNull(StructureFeatures1165.constantFor(ResourceLocation.withDefaultNamespace("trial_chambers")));
    }

    @Test
    void defaultFlowerFeatureReadsItsPatchConfiguration() {
        RandomPatchConfiguration1171 config = new RandomPatchConfiguration1171.GrassConfigurationBuilder(
                BlockStateProvider.simple(Blocks.POPPY), SimpleBlockPlacer1171.INSTANCE).tries(64).xspread(7).yspread(3).zspread(7).build();
        DefaultFlowerFeature1171 feature = new DefaultFlowerFeature1171(RandomPatchConfiguration1171.CODEC);
        assertEquals(64, feature.getCount(config));
        Random random = new Random(1L);
        BlockPos origin = new BlockPos(0, 64, 0);
        for (int i = 0; i < 200; i++) {
            BlockPos p = feature.getPos(random, origin, config);
            assertTrue(Math.abs(p.getX()) < 7 && Math.abs(p.getY() - 64) < 3 && Math.abs(p.getZ()) < 7, p.toString());
        }
        assertSame(Blocks.POPPY.defaultBlockState(), feature.getRandomFlower(random, origin, config));
    }

    @Test
    void treeSetsHandRecordedBlocksToTheGamesSetter() {
        Set<BlockPos> seen = new HashSet<>();
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        net.minecraft.world.level.BlockGetter level = new net.minecraft.world.level.BlockGetter() {
            @Override
            public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
                return null;
            }

            @Override
            public BlockState getBlockState(BlockPos pos) {
                return log;
            }

            @Override
            public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
                return net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();
            }

            @Override
            public int getHeight() {
                return 256;
            }

            @Override
            public int getMinBuildHeight() {
                return 0;
            }
        };
        Set<BlockPos> logs = Trees1165.logs(new Reader(level), (pos, state) -> {
            assertSame(log, state);
            seen.add(pos);
        });
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(1, 2, 3);
        assertTrue(logs.add(mutable));
        mutable.set(9, 9, 9);
        assertTrue(logs.contains(new BlockPos(1, 2, 3)));
        assertEquals(Set.of(new BlockPos(1, 2, 3)), seen);
    }

    @Test
    void noiseSettingsKeepTheValuesA116ConstructorGave() {
        var made = NoiseSettings1165.create(128, new NoiseSamplingSettings1165(1.0D, 2.0D, 80.0D, 160.0D), new NoiseSlideSettings1165(-10, 3, 0),
                new NoiseSlideSettings1165(15, 3, 0), 1, 2, 0.5D, -0.25D, false, true, false, false);
        assertEquals(128, made.height());
        assertEquals(0.5D, NoiseSettings1165.densityFactor(made));
        assertEquals(-0.25D, NoiseSettings1165.densityOffset(made));
        assertEquals(15, NoiseSettings1165.bottomSlideSettings(made).target());
        assertEquals(2.0D, NoiseSettings1165.noiseSamplingSettings(made).yScale());
        assertTrue(NoiseSettings1165.randomDensityOffset(made));
        // the same sizes made by the game have 1.16's nether values, not the mod's
        var nether = new net.minecraft.world.level.levelgen.NoiseSettings(0, 128, 1, 2);
        assertEquals(0.019921875D, NoiseSettings1165.densityOffset(nether));
        assertEquals(-0.46875D, NoiseSettings1165.densityOffset(new net.minecraft.world.level.levelgen.NoiseSettings(-64, 384, 1, 2)));
    }

    @Test
    void aModPlacerOfARegisteredTypeIsWrittenAndReadByItsCodec() {
        var codec = com.mojang.serialization.Codec.INT.fieldOf("height").xmap(TestPlacer::new, p -> p.height).codec();
        var type = new org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacerType1171<>(codec);
        net.minecraft.core.Registry.register((net.minecraft.core.Registry) ((legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper<?>) org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacerType1171.registry()).mcc$registry(),
                ResourceLocation.fromNamespaceAndPath("mod", "test_placer"), type);
        TestPlacer.TYPE = type;
        var json = org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacer1171.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, new TestPlacer(7))
                .getOrThrow();
        assertEquals("mod:test_placer", json.getAsJsonObject().get("type").getAsString());
        var back = org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacer1171.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(7, assertInstanceOf(TestPlacer.class, back).height);
    }

    static final class TestPlacer extends org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacer1171 {
        static org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacerType1171<?> TYPE;
        final int height;

        TestPlacer(int height) {
            this.height = height;
        }

        @Override
        public void place(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state, Random random) {
        }

        @Override
        protected org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacerType1171<?> type() {
            return TYPE;
        }
    }

    /** A simulated reader over a block getter (the game's tree passes its world generation level, which is both). */
    private record Reader(net.minecraft.world.level.BlockGetter getter) implements net.minecraft.world.level.LevelSimulatedReader, net.minecraft.world.level.BlockGetter {
        @Override
        public boolean isStateAtPosition(BlockPos pos, java.util.function.Predicate<BlockState> predicate) {
            return predicate.test(getter.getBlockState(pos));
        }

        @Override
        public boolean isFluidAtPosition(BlockPos pos, java.util.function.Predicate<net.minecraft.world.level.material.FluidState> predicate) {
            return predicate.test(getter.getFluidState(pos));
        }

        @Override
        public <T extends net.minecraft.world.level.block.entity.BlockEntity> java.util.Optional<T> getBlockEntity(BlockPos pos,
                net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
            return java.util.Optional.empty();
        }

        @Override
        public BlockPos getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types type, BlockPos pos) {
            return pos;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return getter.getBlockState(pos);
        }

        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
            return getter.getFluidState(pos);
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public int getMinBuildHeight() {
            return 0;
        }
    }

    /** A mod's jigsaw piece subclass (1.16's piece factory). */
    static final class ModPiece extends net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece {
        ModPiece(net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates,
                net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement element, BlockPos pos, int delta,
                net.minecraft.world.level.block.Rotation rotation, net.minecraft.world.level.levelgen.structure.BoundingBox box) {
            super(templates, element, pos, delta, rotation, box, net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
        }
    }

    @Test
    void assembledPoolPiecesAreMadeThroughTheModsFactory() {
        var box = new net.minecraft.world.level.levelgen.structure.BoundingBox(1, 2, 3, 9, 8, 7);
        var piece = new net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece(null,
                net.minecraft.world.level.levelgen.structure.pools.EmptyPoolElement.INSTANCE, new BlockPos(1, 2, 3), 4,
                net.minecraft.world.level.block.Rotation.CLOCKWISE_90, box,
                net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
        var junction = new net.minecraft.world.level.levelgen.structure.pools.JigsawJunction(5, 6, 7, 1,
                net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID);
        piece.addJunction(junction);
        var made = org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182.throughFactory(piece, ModPiece::new, null);
        ModPiece mod = assertInstanceOf(ModPiece.class, made);
        assertEquals(new BlockPos(1, 2, 3), mod.getPosition());
        assertEquals(4, mod.getGroundLevelDelta());
        assertEquals(net.minecraft.world.level.block.Rotation.CLOCKWISE_90, mod.getRotation());
        assertEquals(box, mod.getBoundingBox());
        assertEquals(List.of(junction), mod.getJunctions());
        // vanilla's factory keeps the assembled piece, and a piece the mod made already is not made twice
        assertSame(piece, org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182.throughFactory(piece,
                (t, e, p, d, r, b) -> new net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece(t, e, p, d, r, b,
                        net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING), null));
        assertSame(mod, org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182.throughFactory(mod, ModPiece::new, null));
    }
}
