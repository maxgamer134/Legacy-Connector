package org.kylepitcock.legacyconnector.v1_16_5.world;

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

import org.kylepitcock.legacyconnector.v1_17_1.world.ColumnPlacer1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.DoublePlantPlacer1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.RandomPatchConfiguration1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.SimpleBlockPlacer1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.WeightedStateProvider1171;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.Common1192;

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
}
