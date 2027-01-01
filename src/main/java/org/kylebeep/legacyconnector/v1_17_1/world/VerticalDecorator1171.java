package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;

/** 1.17's {@code VerticalDecorator}: the position moved to the height a subclass names ({@link #y}). */
public abstract class VerticalDecorator1171<DC extends DecoratorConfiguration1171> extends FeatureDecorator1171<DC> {
    public VerticalDecorator1171(Codec<DC> codec) {
        super(codec);
    }

    protected abstract int y(DecorationContext1171 context, Random random, DC config, int y);

    @Override
    public final Stream<BlockPos> getPositions(DecorationContext1171 context, Random random, DC config, BlockPos pos) {
        return Stream.of(new BlockPos(pos.getX(), y(context, random, config, pos.getY()), pos.getZ()));
    }
}
