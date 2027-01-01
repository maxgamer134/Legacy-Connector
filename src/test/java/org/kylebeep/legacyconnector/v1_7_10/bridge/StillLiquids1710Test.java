package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** 1.7.10's still water moved when a neighbour changed and not by itself; its flowing water got an update when it was placed. */
class StillLiquids1710Test {
    private static final BlockPos AT = new BlockPos(3, 60, 3);

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    /** What the game would be told at each write, where it schedules a new liquid's first update. */
    private static World writing(List<Boolean> still) throws Exception {
        var level = BlocksLevel.withTiles(Map.of(), false);
        Allocated.set(level, BlocksLevel.class, "blocks", new HashMap<BlockPos, BlockState>() {
            @Override
            public BlockState put(BlockPos pos, BlockState state) {
                if (state.getBlock() instanceof LiquidBlock) still.add(StillLiquids1710.settled(pos));
                return super.put(pos, state);
            }
        });
        return World.mcc$wrap((Level) level);
    }

    @Test
    void onlyAFlowingBlockFlowsWhenItIsPlaced() throws Exception {
        var still = new ArrayList<Boolean>();
        var world = writing(still);
        world.setBlock(3, 60, 3, Blocks.water, 0, 3);
        world.setBlock(5, 60, 3, Blocks.flowing_lava, 0, 3);
        world.setBlock(7, 60, 3, Blocks.lava, 0, 3);
        world.setBlock(9, 60, 3, Blocks.flowing_water, 0, 3);
        assertEquals(List.of(true, false, true, false), still);
        assertFalse(StillLiquids1710.settled(AT), "the write is over");
    }

    @Test
    void newMetadataAddsNoBlock() throws Exception {
        var still = new ArrayList<Boolean>();
        var world = writing(still);
        world.setBlock(3, 60, 3, Blocks.water, 0, 3);
        world.setBlockMetadataWithNotify(3, 60, 3, 2, 3);
        assertEquals(List.of(true, true), still);
        assertFalse(StillLiquids1710.settled(AT));
    }

    @Test
    void oneWriteInsideAnother() {
        var water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        assertFalse(StillLiquids1710.placing(AT, Blocks.stone, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()));
        assertTrue(StillLiquids1710.placing(AT, Blocks.water, water));
        assertTrue(StillLiquids1710.settled(AT));
        assertFalse(StillLiquids1710.settled(AT.above()), "another one is the game's");
        assertTrue(StillLiquids1710.placing(AT, Blocks.flowing_water, water), "a mod's handler makes it flow");
        assertFalse(StillLiquids1710.settled(AT));
        StillLiquids1710.placed();
        assertTrue(StillLiquids1710.settled(AT));
        StillLiquids1710.placed();
        assertFalse(StillLiquids1710.settled(AT));
    }
}
