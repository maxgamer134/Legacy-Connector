package org.kylebeep.legacyconnector.v1_17_1.world;

import com.google.common.collect.ImmutableList;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

/**
 * 1.17's {@code Features.ORE_..._TARGET_LIST}: what each of the game's ores replaces, stone by the ore and deepslate by its deepslate ore, and the two
 * configurations it kept beside them. Mods built their own veins of vanilla ore from them; 1.18 rebuilt the lists as locals of OreFeatures. Read by
 * the rows of forward/1.17.1/mc-fields.tsv.
 */
public final class OreTargets1171 {
    private OreTargets1171() {
    }

    /** Built when a mod first asks: the blocks are not there yet when this class is only looked up. */
    private static final class Built {
        static final Map<String, ImmutableList<OreConfiguration.TargetBlockState>> LISTS = Map.of(
                "ORE_IRON_TARGET_LIST", targets(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
                "ORE_REDSTONE_TARGET_LIST", targets(Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
                "ORE_GOLD_TARGET_LIST", targets(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
                "ORE_DIAMOND_TARGET_LIST", targets(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
                "ORE_LAPIS_TARGET_LIST", targets(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
                "ORE_EMERALD_TARGET_LIST", targets(Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE),
                "ORE_COPPER_TARGET_LIST", targets(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
                "ORE_COAL_TARGET_LIST", targets(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
                "ORE_INFESTED_TARGET_LIST", targets(Blocks.INFESTED_STONE, Blocks.INFESTED_DEEPSLATE));

        static final Map<String, OreConfiguration> CONFIGS = Map.of(
                "ORE_IRON_CONFIG", new OreConfiguration(list("ORE_IRON_TARGET_LIST"), 9),
                "ORE_REDSTONE_CONFIG", new OreConfiguration(list("ORE_REDSTONE_TARGET_LIST"), 8));
    }

    private static ImmutableList<OreConfiguration.TargetBlockState> targets(Block stone, Block deepslate) {
        return ImmutableList.of(OreConfiguration.target(OrePredicates1171.STONE_ORE_REPLACEABLES, stone.defaultBlockState()),
                OreConfiguration.target(OrePredicates1171.DEEPSLATE_ORE_REPLACEABLES, deepslate.defaultBlockState()));
    }

    /** {@code Features.ORE_..._TARGET_LIST}. */
    public static ImmutableList<OreConfiguration.TargetBlockState> list(String field) {
        return Built.LISTS.get(field);
    }

    /** {@code OreFeatures.ORE_..._TARGET_LIST} (1.18.2 types them {@code List}). */
    public static java.util.List<OreConfiguration.TargetBlockState> targetList(String field) {
        return list(field);
    }

    /** {@code Features.ORE_IRON_CONFIG} and {@code ORE_REDSTONE_CONFIG}. */
    public static OreConfiguration config(String field) {
        return Built.CONFIGS.get(field);
    }
}
