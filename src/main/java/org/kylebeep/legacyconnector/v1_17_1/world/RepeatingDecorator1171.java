package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;

/** 1.17's {@code RepeatingDecorator}: the position as often as a subclass counts ({@link #count}); nothing for a count of zero or less. */
public abstract class RepeatingDecorator1171<DC extends DecoratorConfiguration1171> extends FeatureDecorator1171<DC> {
    public RepeatingDecorator1171(Codec<DC> codec) {
        super(codec);
    }

    protected abstract int count(Random random, DC config, BlockPos pos);

    @Override
    public Stream<BlockPos> getPositions(DecorationContext1171 context, Random random, DC config, BlockPos pos) {
        return IntStream.range(0, count(random, config, pos)).mapToObj(i -> pos);
    }
}
