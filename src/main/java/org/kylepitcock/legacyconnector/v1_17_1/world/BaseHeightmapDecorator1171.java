package org.kylepitcock.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** 1.16/1.17's {@code BaseHeightmapDecorator}: the position moved up to a heightmap a subclass names ({@link #type}), nothing where the column is empty. */
public abstract class BaseHeightmapDecorator1171<DC extends DecoratorConfiguration1171> extends FeatureDecorator1171<DC> {
    protected BaseHeightmapDecorator1171(Codec<DC> codec) {
        super(codec);
    }

    protected abstract Heightmap.Types type(DC config);

    @Override
    public Stream<BlockPos> getPositions(DecorationContext1171 context, Random random, DC config, BlockPos pos) {
        int y = context.getHeight(type(config), pos.getX(), pos.getZ());
        return y > context.getMinBuildHeight() ? Stream.of(new BlockPos(pos.getX(), y, pos.getZ())) : Stream.of();
    }
}
