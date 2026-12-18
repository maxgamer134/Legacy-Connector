package org.kylepitcock.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;

/** 1.16/1.17's {@code SimpleFeatureDecorator}: a decorator whose positions depend only on the random, the configuration and the position. */
public abstract class SimpleFeatureDecorator1171<DC extends DecoratorConfiguration1171> extends FeatureDecorator1171<DC> {
    protected SimpleFeatureDecorator1171(Codec<DC> codec) {
        super(codec);
    }

    @Override
    public Stream<BlockPos> getPositions(DecorationContext1171 context, Random random, DC config, BlockPos pos) {
        return place(random, config, pos);
    }

    protected abstract Stream<BlockPos> place(Random random, DC config, BlockPos pos);
}
