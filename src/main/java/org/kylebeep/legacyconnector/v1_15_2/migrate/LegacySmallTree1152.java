package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.List;
import java.util.Optional;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.featuresize.FeatureSize;
import net.minecraft.world.level.levelgen.feature.featuresize.TwoLayersFeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.trunkplacers.StraightTrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;

/**
 * 1.15's {@code SmallTreeConfiguration} (MCP {@code TreeFeatureConfig}): heights as plain numbers where 1.16 has a trunk placer and value providers. It is
 * a 1.21.1 tree configuration with a straight trunk of those heights, so the game's tree feature grows it; the numbers stay readable.
 */
public class LegacySmallTree1152 extends TreeConfiguration {
    /** 1.15's name of {@link TreeConfiguration#foliageProvider}. */
    public final BlockStateProvider leavesProvider;
    public final int baseHeight;
    public final int heightRandA;
    public final int heightRandB;
    public final int trunkHeight;
    public final int trunkHeightRandom;
    public final int trunkTopOffset;
    public final int trunkTopOffsetRandom;
    public final int foliageHeight;
    public final int foliageHeightRandom;
    public final int maxWaterDepth;
    Object sapling;

    LegacySmallTree1152(LegacyTreeBuilder1152 b) {
        this(b, new StraightTrunkPlacer(TreeParts1152.height(b.baseHeight), TreeParts1152.spread(b.heightRandA), TreeParts1152.spread(b.heightRandB)),
                TreeParts1152.foliage(b), new TwoLayersFeatureSize(1, 0, 1));
    }

    LegacySmallTree1152(LegacyTreeBuilder1152 b, TrunkPlacer trunk, FoliagePlacer foliage, FeatureSize size) {
        super(b.trunkProvider, trunk, b.leavesProvider, foliage, Optional.empty(), BlockStateProvider.simple(Blocks.DIRT),
                size, List.copyOf(b.decorators), b.ignoreVines, false);
        leavesProvider = b.leavesProvider;
        baseHeight = b.baseHeight;
        heightRandA = b.heightRandA;
        heightRandB = b.heightRandB;
        trunkHeight = b.trunkHeight;
        trunkHeightRandom = b.trunkHeightRandom;
        trunkTopOffset = b.trunkTopOffset;
        trunkTopOffsetRandom = b.trunkTopOffsetRandom;
        foliageHeight = b.foliageHeight;
        foliageHeightRandom = b.foliageHeightRandom;
        maxWaterDepth = b.maxWaterDepth;
        sapling = b.sapling;
    }

    /** 1.15's {@code deserialize(dynamic)}, handed to a feature's constructor: 1.15 trees are given as objects, never read as data. */
    public static LegacySmallTree1152 deserialize(com.mojang.serialization.Dynamic<?> data) {
        throw new IllegalArgumentException("a 1.15 tree configuration cannot be read from data");
    }

    /** Forge 31's {@code deserializeJungle(dynamic)}: {@link #deserialize} with the jungle sapling as the tree's plant. */
    public static LegacySmallTree1152 deserializeJungle(com.mojang.serialization.Dynamic<?> data) {
        return deserialize(data);
    }

    /** Forge 31's {@code deserializeAcacia(dynamic)}: the same with the acacia sapling. */
    public static LegacySmallTree1152 deserializeAcacia(com.mojang.serialization.Dynamic<?> data) {
        return deserialize(data);
    }
}
