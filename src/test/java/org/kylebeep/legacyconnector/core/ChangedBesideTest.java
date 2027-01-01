package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** An update that waited for its chunk tells a block where the changed block entity is, as the old games did at once. */
class ChangedBesideTest {
    private static final BlockPos HERE = new BlockPos(8, 60, 8);

    /** Notes who it is told of. */
    private static final class Told extends Block {
        private boolean asksThroughBlocks;
        private Set<BlockPos> of;

        private Told() {
            super(null);
        }

        @Override
        public boolean getWeakChanges(BlockState state, LevelReader level, BlockPos pos) {
            return asksThroughBlocks;
        }

        @Override
        public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
            assertEquals(HERE, pos);
            of.add(neighbor);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Set<BlockPos> told(boolean asksThroughBlocks, Block source, Map<BlockPos, Block> around) throws Exception {
        var block = Allocated.of(Told.class);
        block.asksThroughBlocks = asksThroughBlocks;
        block.of = new HashSet<>();
        Allocated.set(block, BlockBehaviour.class, "properties", BlockBehaviour.Properties.of());
        var blocks = new HashMap<BlockPos, BlockState>();
        around.forEach((pos, b) -> blocks.put(pos, b.defaultBlockState()));
        blocks.put(HERE, new BlockState(block, new it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap<>(), null));
        NeighbourUpdates.changedBeside(BlocksLevel.of(blocks).withServer(), HERE, source.defaultBlockState());
        return block.of;
    }

    @Test
    void theOneBesideIt() throws Exception {
        for (boolean through : List.of(true, false)) {
            assertEquals(Set.of(HERE.east(), HERE.above()), told(through, Blocks.CHEST, Map.of(HERE.east(), Blocks.CHEST, HERE.above(), Blocks.CHEST, HERE.west(), Blocks.FURNACE)));
        }
    }

    @Test
    void theOneBehindASolidBlockOnlyIfItAsksForThat() throws Exception {
        var around = Map.of(HERE.east(), Blocks.STONE, HERE.east(2), Blocks.CHEST, HERE.west(), Blocks.GLASS, HERE.west(2), Blocks.CHEST);
        assertEquals(Set.of(HERE.east(2)), told(true, Blocks.CHEST, around));
        assertEquals(Set.of(), told(false, Blocks.CHEST, around));
    }

    @Test
    void aBlockWithoutABlockEntityChangedNothing() throws Exception {
        assertEquals(Set.of(), told(true, Blocks.STONE, Map.of(HERE.east(), Blocks.STONE)));
    }
}
