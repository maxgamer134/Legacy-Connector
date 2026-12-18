package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.kylepitcock.legacyconnector.v1_18_2.migrate.Random1182;

import java.util.Random;

/** 1.17's {@code ColumnPlacer}: a column of {@code size} blocks upwards (cactus, sugar cane). */
public class ColumnPlacer1171 extends BlockPlacer1171 {
    final IntProvider size;

    /** 1.16's {@code ColumnPlacer(minSize, extraSize)}: {@code minSize + nextInt(nextInt(extraSize + 1) + 1)}, which is a bottom-biased int. */
    public ColumnPlacer1171(int minSize, int extraSize) {
        this(net.minecraft.util.valueproviders.BiasedToBottomInt.of(minSize, minSize + Math.max(0, extraSize)));
    }

    public ColumnPlacer1171(IntProvider size) {
        this.size = size;
    }

    @Override
    public void place(LevelAccessor level, BlockPos pos, BlockState state, Random random) {
        BlockPos.MutableBlockPos at = pos.mutable();
        int height = size.sample(Random1182.source(random));
        for (int i = 0; i < height; i++) {
            level.setBlock(at, state, 2);
            at.move(Direction.UP);
        }
    }

    @Override
    String typeName() {
        return "column_placer";
    }
}
