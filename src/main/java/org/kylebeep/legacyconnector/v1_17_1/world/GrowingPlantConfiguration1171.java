package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/** 1.17's {@code GrowingPlantConfiguration} (1.18 replaced it with the block column): how tall, which way, the blocks of the body and of the tip. */
public class GrowingPlantConfiguration1171 implements FeatureConfiguration {
    public static final Codec<GrowingPlantConfiguration1171> CODEC = RecordCodecBuilder.create(i -> i.group(
            SimpleWeightedRandomList.wrappedCodec(IntProvider.NON_NEGATIVE_CODEC).fieldOf("height_distribution").forGetter(c -> c.heightDistribution),
            Direction.CODEC.fieldOf("direction").forGetter(c -> c.direction),
            BlockStateProvider.CODEC.fieldOf("body_provider").forGetter(c -> c.bodyProvider),
            BlockStateProvider.CODEC.fieldOf("head_provider").forGetter(c -> c.headProvider),
            Codec.BOOL.fieldOf("allow_water").forGetter(c -> c.allowWater)).apply(i, GrowingPlantConfiguration1171::new));

    public final SimpleWeightedRandomList<IntProvider> heightDistribution;
    public final Direction direction;
    public final BlockStateProvider bodyProvider;
    public final BlockStateProvider headProvider;
    public final boolean allowWater;

    public GrowingPlantConfiguration1171(SimpleWeightedRandomList<IntProvider> heightDistribution, Direction direction, BlockStateProvider bodyProvider,
            BlockStateProvider headProvider, boolean allowWater) {
        this.heightDistribution = heightDistribution;
        this.direction = direction;
        this.bodyProvider = bodyProvider;
        this.headProvider = headProvider;
        this.allowWater = allowWater;
    }
}
