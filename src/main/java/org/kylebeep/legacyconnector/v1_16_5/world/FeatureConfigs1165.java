package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.HolderSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.BlockPileConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NetherForestVegetationConfig;
import net.minecraft.world.level.levelgen.feature.configurations.SpringConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.LeaveVineDecorator;
import net.minecraft.world.level.material.Fluids;

import org.kylebeep.legacyconnector.v1_17_1.world.ColumnPlacer1171;
import org.kylebeep.legacyconnector.v1_17_1.world.DoublePlantPlacer1171;
import org.kylebeep.legacyconnector.v1_17_1.world.RandomPatchConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.SimpleBlockPlacer1171;
import org.kylebeep.legacyconnector.v1_17_1.world.WeightedStateProvider1171;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Common1192;

/**
 * Forward stages A1/A2: the configuration constants of 1.16/1.17 that 1.18 removed ({@code forward/1.17.1/mc-fields.tsv}), built as 1.16 built them:
 * {@code Features.Configs} (grass, flower, berry, cane patches in 1.16's random patch shape; the lava springs; the nether forest piles) and
 * {@code HugeFungusConfiguration}'s four fungus configurations. Since 1.18 the game keeps these only inside its configured feature data.
 *
 * <p>The nether piles are 1.21.1's {@link NetherForestVegetationConfig} (a {@link BlockPileConfiguration}) with 1.16's fixed spread of 8 by 4, so
 * both the block pile and the nether forest vegetation feature take them. The fungi get the replaceable-blocks predicate 1.20 added
 * ({@link Common1192#fungusReplaceable}).
 *
 * <p>Checked against the bytecode of 1.16.5's {@code Features$Configs}, {@code HugeFungusConfig}, {@code NetherVegetationFeature} (spread 8, 4) and
 * {@code LeaveVineTreeDecorator} (one side in four): blocks, weights, tries, spreads and flags are the same.
 */
public final class FeatureConfigs1165 {
    private static final Map<String, Object> CACHE = new ConcurrentHashMap<>();

    private FeatureConfigs1165() {
    }

    /** {@code Features.Configs.NAME} of a random patch (1.16's shape). */
    public static RandomPatchConfiguration1171 patch(String name) {
        return (RandomPatchConfiguration1171) CACHE.computeIfAbsent(name, FeatureConfigs1165::buildPatch);
    }

    /** {@code Features.Configs.LAVA_SPRING_CONFIG} / {@code CLOSED_NETHER_SPRING_CONFIG}. */
    public static SpringConfiguration spring(String name) {
        return (SpringConfiguration) CACHE.computeIfAbsent(name, n -> switch (n) {
            case "CLOSED_NETHER_SPRING_CONFIG" -> new SpringConfiguration(Fluids.LAVA.defaultFluidState(), false, 5, 0, blocks(Blocks.NETHERRACK));
            default -> new SpringConfiguration(Fluids.LAVA.defaultFluidState(), true, 4, 1,
                    blocks(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE));
        });
    }

    /** {@code Features.Configs.CRIMSON_FOREST_CONFIG}, {@code WARPED_FOREST_CONFIG}, {@code NETHER_SPROUTS_CONFIG}. */
    public static BlockPileConfiguration pile(String name) {
        return (BlockPileConfiguration) CACHE.computeIfAbsent(name, n -> new NetherForestVegetationConfig(switch (n) {
            case "CRIMSON_FOREST_CONFIG" -> weighted(Blocks.CRIMSON_ROOTS, 87, Blocks.CRIMSON_FUNGUS, 11, Blocks.WARPED_FUNGUS, 1);
            case "WARPED_FOREST_CONFIG" -> weighted(Blocks.WARPED_ROOTS, 85, Blocks.CRIMSON_ROOTS, 1, Blocks.WARPED_FUNGUS, 13, Blocks.CRIMSON_FUNGUS, 1);
            default -> BlockStateProvider.simple(Blocks.NETHER_SPROUTS);
        }, 8, 4));
    }

    /** {@code HugeFungusConfiguration.HUGE_CRIMSON_FUNGI_PLANTED_CONFIG} and the three others. */
    public static HugeFungusConfiguration fungus(String name) {
        return (HugeFungusConfiguration) CACHE.computeIfAbsent(name, n -> {
            boolean planted = !n.contains("NOT_PLANTED");
            boolean warped = n.contains("WARPED");
            return new HugeFungusConfiguration(
                    (warped ? Blocks.WARPED_NYLIUM : Blocks.CRIMSON_NYLIUM).defaultBlockState(),
                    (warped ? Blocks.WARPED_STEM : Blocks.CRIMSON_STEM).defaultBlockState(),
                    (warped ? Blocks.WARPED_WART_BLOCK : Blocks.NETHER_WART_BLOCK).defaultBlockState(),
                    Blocks.SHROOMLIGHT.defaultBlockState(), Common1192.fungusReplaceable(planted), planted);
        });
    }

    /** {@code LeaveVineDecorator.INSTANCE} (and its constructor without arguments): 1.16 hung vines on one side in four. */
    public static LeaveVineDecorator leaveVine() {
        return new LeaveVineDecorator(0.25F);
    }

    /** {@code LeaveVineDecorator.INSTANCE} read as a field (the field name is passed). */
    public static LeaveVineDecorator leaveVine(String name) {
        return (LeaveVineDecorator) CACHE.computeIfAbsent("LeaveVineDecorator." + name, n -> leaveVine());
    }

    private static Object buildPatch(String name) {
        return switch (name) {
            case "TAIGA_GRASS_CONFIG" -> grass(weighted(Blocks.SHORT_GRASS, 1, Blocks.FERN, 4)).tries(32).build();
            case "JUNGLE_GRASS_CONFIG" -> grass(weighted(Blocks.SHORT_GRASS, 3, Blocks.FERN, 1))
                    .blacklist(Set.of(Blocks.PODZOL.defaultBlockState())).tries(32).build();
            case "DEFAULT_FLOWER_CONFIG" -> grass(weighted(Blocks.POPPY, 2, Blocks.DANDELION, 1)).tries(64).build();
            case "DEAD_BUSH_CONFIG" -> grass(BlockStateProvider.simple(Blocks.DEAD_BUSH)).tries(4).build();
            case "SWEET_BERRY_BUSH_CONFIG" -> grass(BlockStateProvider.simple(Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3)))
                    .tries(64).whitelist(Set.of(Blocks.GRASS_BLOCK)).noProjection().build();
            case "TALL_GRASS_CONFIG" -> new RandomPatchConfiguration1171.GrassConfigurationBuilder(BlockStateProvider.simple(Blocks.TALL_GRASS),
                    DoublePlantPlacer1171.INSTANCE).tries(64).noProjection().build();
            case "SUGAR_CANE_CONFIG" -> new RandomPatchConfiguration1171.GrassConfigurationBuilder(BlockStateProvider.simple(Blocks.SUGAR_CANE),
                    new ColumnPlacer1171(2, 2)).tries(20).xspread(4).yspread(0).zspread(4).noProjection().needWater().build();
            default -> grass(BlockStateProvider.simple(Blocks.SHORT_GRASS)).tries(32).build();   // DEFAULT_GRASS_CONFIG
        };
    }

    /** 1.16's {@code oreConfig.state}: the block of its one target (1.17 made the target and the state a list of pairs). */
    public static net.minecraft.world.level.block.state.BlockState oreState(net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration ore) {
        return ore.targetStates.isEmpty() ? Blocks.AIR.defaultBlockState() : ore.targetStates.get(0).state;
    }

    /** 1.16's {@code oreConfig.target}: the rule of its one target. */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest oreTarget(
            net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration ore) {
        return ore.targetStates.isEmpty() ? net.minecraft.world.level.levelgen.structure.templatesystem.AlwaysTrueTest.INSTANCE : ore.targetStates.get(0).target;
    }

    /**
     * 1.16/1.17's {@code new SimpleRandomFeatureConfiguration(List<Supplier<ConfiguredFeature>>)}: one of the features at the position, each as a placed
     * feature without placement of its own (1.18 made the list placed features).
     */
    public static net.minecraft.world.level.levelgen.feature.configurations.SimpleRandomFeatureConfiguration simpleRandom(java.util.List<?> features) {
        java.util.List<net.minecraft.core.Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature>> placed = new java.util.ArrayList<>();
        for (Object o : features) {
            Object f = o instanceof java.util.function.Supplier<?> s ? s.get() : o;
            if (f instanceof net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> c) {
                placed.add(net.minecraft.core.Holder.direct(new net.minecraft.world.level.levelgen.placement.PlacedFeature(net.minecraft.core.Holder.direct(c), java.util.List.of())));
            }
        }
        return new net.minecraft.world.level.levelgen.feature.configurations.SimpleRandomFeatureConfiguration(HolderSet.direct(placed));
    }

    /** 1.16/1.17's {@code config.features}: suppliers of the configured features. */
    public static java.util.List<java.util.function.Supplier<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>> simpleRandomFeatures(
            net.minecraft.world.level.levelgen.feature.configurations.SimpleRandomFeatureConfiguration config) {
        java.util.List<java.util.function.Supplier<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>> out = new java.util.ArrayList<>();
        config.features.forEach(h -> out.add(() -> h.value().feature().value()));
        return out;
    }

    /** What 1.16's disk and simple block configurations held that 1.21.1's do not, by configuration (weak, identity: the records compare by value). */
    private static final Map<Object, Object> LEGACY = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** 1.16's disk configuration fields. */
    private record Disk(net.minecraft.world.level.block.state.BlockState state, java.util.List<net.minecraft.world.level.block.state.BlockState> targets) {
    }

    /** 1.16's simple block conditions: the states it may stand on, replace and stand under (1.16 placed only where all three lists held the state there). */
    public record SimpleBlockConditions(java.util.List<net.minecraft.world.level.block.state.BlockState> placeOn,
            java.util.List<net.minecraft.world.level.block.state.BlockState> placeIn, java.util.List<net.minecraft.world.level.block.state.BlockState> placeUnder) {
    }

    /**
     * 1.16's {@code new DiskConfiguration(state, radius, halfHeight, targets)}: 1.19.3's disk ({@code Worldgen1192.diskConfiguration}), keeping the state and
     * targets for 1.16's {@code config.state}/{@code config.targets}.
     */
    public static net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration disk(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.util.valueproviders.IntProvider radius, int halfHeight, java.util.List<net.minecraft.world.level.block.state.BlockState> targets) {
        net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration disk =
                org.kylebeep.legacyconnector.v1_19_2.migrate.Worldgen1192.diskConfiguration(state, radius, halfHeight, targets);
        LEGACY.put(disk, new Disk(state, java.util.List.copyOf(targets)));
        return disk;
    }

    /** 1.16's {@code config.state}: the state it was made with; for a disk made the 1.19.3 way, the state its provider places where no rule applies. */
    public static net.minecraft.world.level.block.state.BlockState diskState(net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration config) {
        if (LEGACY.get(config) instanceof Disk d) return d.state();
        return config.stateProvider().fallback().getState(net.minecraft.util.RandomSource.create(0L), net.minecraft.core.BlockPos.ZERO);
    }

    /**
     * 1.16's {@code config.targets}: the states it was made with. A disk read from data names the blocks in a predicate: the default state of each, as
     * 1.16 to 1.18 compared blocks only. Empty for any other predicate.
     */
    public static java.util.List<net.minecraft.world.level.block.state.BlockState> diskTargets(net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration config) {
        if (LEGACY.get(config) instanceof Disk d) return d.targets();
        if (config.target().type() != net.minecraft.world.level.levelgen.blockpredicates.BlockPredicateType.MATCHING_BLOCKS) return java.util.List.of();
        try {
            java.util.List<net.minecraft.world.level.block.state.BlockState> states = new java.util.ArrayList<>();
            for (Object block : (net.minecraft.core.HolderSet<?>) MatchingBlocks.BLOCKS.get(config.target())) {
                states.add(((net.minecraft.world.level.block.Block) ((net.minecraft.core.Holder<?>) block).value()).defaultBlockState());
            }
            return states;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The blocks of 1.21.1's {@code MatchingBlocksPredicate}, a package-private class. */
    private static final class MatchingBlocks {
        static final java.lang.reflect.Field BLOCKS;

        static {
            try {
                BLOCKS = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(
                        Class.forName("net.minecraft.world.level.levelgen.blockpredicates.MatchingBlocksPredicate"), "blocks");
            } catch (ClassNotFoundException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /**
     * 1.16's {@code new SimpleBlockConfiguration(state, placeOn, placeIn, placeUnder)}: 1.18's simple block of the state; the three lists are kept and
     * become a filter where the feature is configured ({@code Features1165.configured}).
     */
    public static net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration simpleBlock(net.minecraft.world.level.block.state.BlockState state,
            java.util.List<net.minecraft.world.level.block.state.BlockState> placeOn, java.util.List<net.minecraft.world.level.block.state.BlockState> placeIn,
            java.util.List<net.minecraft.world.level.block.state.BlockState> placeUnder) {
        net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration config =
                new net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration(BlockStateProvider.simple(state));
        LEGACY.put(config, new SimpleBlockConditions(java.util.List.copyOf(placeOn), java.util.List.copyOf(placeIn), java.util.List.copyOf(placeUnder)));
        return config;
    }

    /** The 1.16 conditions of a simple block configuration made by {@link #simpleBlock}, or null. */
    public static SimpleBlockConditions simpleBlockConditions(Object config) {
        return LEGACY.get(config) instanceof SimpleBlockConditions c ? c : null;
    }

    /** 1.16's {@code new RandomBooleanFeatureConfiguration(Supplier featureTrue, Supplier featureFalse)}: each as a placed feature without placement of its own. */
    public static net.minecraft.world.level.levelgen.feature.configurations.RandomBooleanFeatureConfiguration randomBoolean(java.util.function.Supplier<?> featureTrue,
            java.util.function.Supplier<?> featureFalse) {
        return new net.minecraft.world.level.levelgen.feature.configurations.RandomBooleanFeatureConfiguration(placed(featureTrue.get()), placed(featureFalse.get()));
    }

    /** 1.17's {@code new VegetationPatchConfiguration(...)}: the replaceable blocks by their tag's id, the vegetation as a supplier of a configured feature. */
    public static net.minecraft.world.level.levelgen.feature.configurations.VegetationPatchConfiguration vegetationPatch(net.minecraft.resources.ResourceLocation replaceable,
            net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider ground, java.util.function.Supplier<?> vegetation,
            net.minecraft.world.level.levelgen.placement.CaveSurface surface, net.minecraft.util.valueproviders.IntProvider depth, float extraBottomBlockChance,
            int verticalRange, float vegetationChance, net.minecraft.util.valueproviders.IntProvider xzRadius, float extraEdgeColumnChance) {
        return new net.minecraft.world.level.levelgen.feature.configurations.VegetationPatchConfiguration(
                net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, replaceable), ground, placed(vegetation.get()), surface, depth,
                extraBottomBlockChance, verticalRange, vegetationChance, xzRadius, extraEdgeColumnChance);
    }

    private static net.minecraft.core.Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature> placed(Object feature) {
        if (feature instanceof net.minecraft.world.level.levelgen.placement.PlacedFeature p) return net.minecraft.core.Holder.direct(p);
        if (feature instanceof net.minecraft.core.Holder<?> h && h.value() instanceof net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> c) {
            return net.minecraft.core.Holder.direct(new net.minecraft.world.level.levelgen.placement.PlacedFeature(net.minecraft.core.Holder.direct(c), java.util.List.of()));
        }
        if (feature instanceof net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> c) {
            return net.minecraft.core.Holder.direct(new net.minecraft.world.level.levelgen.placement.PlacedFeature(net.minecraft.core.Holder.direct(c), java.util.List.of()));
        }
        throw new IllegalArgumentException("Not a 1.16 or 1.17 configured feature: " + feature);
    }

    /** 1.16's {@code new CountConfiguration(UniformInt)} (1.16 {@code FeatureSpread}). */
    public static net.minecraft.world.level.levelgen.feature.configurations.CountConfiguration count(net.minecraft.util.valueproviders.UniformInt count) {
        return new net.minecraft.world.level.levelgen.feature.configurations.CountConfiguration(count);
    }

    /** 1.16's {@code config.count()} as a {@code UniformInt}: the provider itself when it is one, else one over its range. */
    public static net.minecraft.util.valueproviders.UniformInt countUniform(net.minecraft.world.level.levelgen.feature.configurations.CountConfiguration config) {
        net.minecraft.util.valueproviders.IntProvider c = config.count();
        return c instanceof net.minecraft.util.valueproviders.UniformInt u ? u : net.minecraft.util.valueproviders.UniformInt.of(c.getMinValue(), c.getMaxValue());
    }

    /** 1.16's {@code ReplaceBlockConfiguration.state}: the state of its first target (1.16 had exactly one). */
    public static net.minecraft.world.level.block.state.BlockState replaceState(net.minecraft.world.level.levelgen.feature.configurations.ReplaceBlockConfiguration config) {
        return config.targetStates.isEmpty() ? Blocks.AIR.defaultBlockState() : config.targetStates.get(0).state;
    }

    /** {@code ReplaceBlockConfiguration.target} of 1.14 to 1.16: the state its first target replaces (air for a rule that names no state). */
    public static net.minecraft.world.level.block.state.BlockState replaceTarget(net.minecraft.world.level.levelgen.feature.configurations.ReplaceBlockConfiguration config) {
        if (config.targetStates.isEmpty()) return Blocks.AIR.defaultBlockState();
        var rule = net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,
                config.targetStates.get(0).target).result().map(com.google.gson.JsonElement::getAsJsonObject).orElseGet(com.google.gson.JsonObject::new);
        if (rule.has("block_state")) {
            return net.minecraft.world.level.block.state.BlockState.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, rule.get("block_state")).result()
                    .orElseGet(Blocks.AIR::defaultBlockState);
        }
        if (!rule.has("block")) return Blocks.AIR.defaultBlockState();
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(rule.get("block").getAsString())).defaultBlockState();
    }

    /** 1.16's {@code WeightedStateProvider.weightedList}: a copy of its entries as 1.16's weighted list. */
    public static org.kylebeep.legacyconnector.v1_16_5.migrate.WeightedList1165<net.minecraft.world.level.block.state.BlockState> weightedList(WeightedStateProvider provider) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.WeightedList1165<net.minecraft.world.level.block.state.BlockState> out = new org.kylebeep.legacyconnector.v1_16_5.migrate.WeightedList1165<>();
        for (net.minecraft.util.random.WeightedEntry.Wrapper<net.minecraft.world.level.block.state.BlockState> e : provider.weightedList.unwrap()) {
            out.add(e.data(), e.getWeight().asInt());
        }
        return out;
    }

    /** The dirt 1.16's trees put under their trunk (1.17 made it a provider of the tree configuration): dirt. */
    public static BlockStateProvider dirtProvider() {
        return BlockStateProvider.simple(Blocks.DIRT);
    }

    private static RandomPatchConfiguration1171.GrassConfigurationBuilder grass(BlockStateProvider provider) {
        return new RandomPatchConfiguration1171.GrassConfigurationBuilder(provider, SimpleBlockPlacer1171.INSTANCE);
    }

    /** 1.16's {@code new WeightedStateProvider().add(state, weight)...}: blocks and weights alternate. */
    private static WeightedStateProvider weighted(Object... blocksAndWeights) {
        WeightedStateProvider provider = WeightedStateProvider1171.create();
        for (int i = 0; i < blocksAndWeights.length; i += 2) {
            provider = WeightedStateProvider1171.add(provider, ((Block) blocksAndWeights[i]).defaultBlockState(), (Integer) blocksAndWeights[i + 1]);
        }
        return provider;
    }

    private static HolderSet<Block> blocks(Block... blocks) {
        return HolderSet.direct(Block::builtInRegistryHolder, blocks);
    }

    /** {@code carver.canReplaceBlock(state, above)}, 1.16's own test: a block a carver replaces, sand and gravel only where no water lies on them. */
    public static boolean canReplaceBlock(net.minecraft.world.level.levelgen.carver.WorldCarver<?> carver, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.state.BlockState above) {
        return state.is(net.minecraft.tags.BlockTags.OVERWORLD_CARVER_REPLACEABLES)
                && (!state.is(net.minecraft.world.level.block.Blocks.SAND) && !state.is(net.minecraft.world.level.block.Blocks.GRAVEL)
                || !above.getFluidState().is(net.minecraft.tags.FluidTags.WATER));
    }

    /** The field {@code CarverConfiguration.NONE}. */
    public static NoneCarverConfiguration1165 noCarverConfiguration() {
        return NoneCarverConfiguration1165.INSTANCE;
    }
}
