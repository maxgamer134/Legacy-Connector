package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.MapColor;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.material.MaterialLiquid;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidBase;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.12.2's fluid blocks beside the game's own: BlockFluidBase.getDensity asked for the fluid of any block, water (1000) and lava (3000) included. */
class FluidMeetsWater1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(0, 64, 0);
    private static final BlockPos LEGACY = new BlockPos(0, 64, 0);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Shows what the test asks. */
    private static class River extends BlockFluidClassic {
        River(String name, int density) {
            super(new Fluid(name, new ResourceLocation("test", "still"), new ResourceLocation("test", "flow")).setDensity(density), new MaterialLiquid(MapColor.PINK));
        }

        boolean flowsInto(IBlockAccess world, BlockPos pos) {
            return canFlowInto(world, pos);
        }

        boolean keeps(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
            return Boolean.FALSE.equals(displacements.get(block));
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.World world(BlockState there) throws Exception {
        return WorldBridge1122.wrap(level(there));
    }

    private static BlocksLevel level(BlockState there) throws Exception {
        var blocks = new HashMap<net.minecraft.core.BlockPos, BlockState>();
        blocks.put(AT.below(), Blocks.STONE.defaultBlockState());
        for (Direction side : Direction.Plane.HORIZONTAL) blocks.put(AT.relative(side), there);
        return BlocksLevel.of(blocks).withServer().writable();
    }

    private static void check(BlockState there, int density, boolean flows) throws Exception {
        var world = world(there);
        var beside = LEGACY.east();
        var river = new River("meets_" + density, density);
        String what = density + " beside " + there;
        assertEquals(flows, river.canDisplace(world, beside), what);
        assertEquals(flows, river.flowsInto(world, beside), what);
        assertEquals(flows, river.displaceIfPossible(world, beside), what);
    }

    @Test
    void onlyAHeavierFluidTakesThePlaceOfWaterAndLava() throws Exception {
        assertEquals(1000, BlockFluidBase.getDensity(world(Blocks.WATER.defaultBlockState()), LEGACY.east()));
        assertEquals(3000, BlockFluidBase.getDensity(world(Blocks.LAVA.defaultBlockState()), LEGACY.east()));
        assertEquals(300, BlockFluidBase.getTemperature(world(Blocks.WATER.defaultBlockState()), LEGACY.east()));
        assertEquals(1300, BlockFluidBase.getTemperature(world(Blocks.LAVA.defaultBlockState()), LEGACY.east()));
        assertEquals(Integer.MAX_VALUE, BlockFluidBase.getDensity(world(Blocks.STONE.defaultBlockState()), LEGACY.east()));
        check(Blocks.WATER.defaultBlockState(), 900, false);
        check(Blocks.WATER.defaultBlockState(), 1000, false);
        check(Blocks.WATER.defaultBlockState(), 1100, true);
        check(Blocks.LAVA.defaultBlockState(), 2900, false);
        check(Blocks.LAVA.defaultBlockState(), 3000, false);
        check(Blocks.LAVA.defaultBlockState(), 3100, true);
        check(Blocks.STONE.defaultBlockState(), 9000, false);
    }

    /** The game's liquid around a source on a flat floor: the update put its flow in the place of any, before the liquid's own turn came. */
    @Test
    void theUpdateLeavesWaterAndLavaThatAreNotLighter() throws Exception {
        Object[][] cases = {{Blocks.WATER, 900, false}, {Blocks.WATER, 1000, false}, {Blocks.WATER, 1100, true},
                {Blocks.LAVA, 2900, false}, {Blocks.LAVA, 3000, false}, {Blocks.LAVA, 3100, true}};
        for (Object[] one : cases) {
            var liquid = ((net.minecraft.world.level.block.Block) one[0]).defaultBlockState();
            var level = level(liquid);
            var answers = new ArrayList<Boolean>();
            var river = new River("spreads_" + one[1], (int) one[1]) {
                @Override
                public boolean displaceIfPossible(legacyconnector.v1_12_2.net.minecraft.world.World world, BlockPos pos) {
                    answers.add(super.displaceIfPossible(world, pos));
                    return false;
                }
            };
            river.updateTick(WorldBridge1122.wrap(level), LEGACY, river.getDefaultState(), new Random(1));
            boolean takes = (boolean) one[2];
            assertEquals(List.of(takes, takes, takes, takes), answers, one[1] + " beside " + liquid);
        }
    }

    /** What Forge named in defaultDisplacements stays, though a ladder's material blocks no movement. */
    @Test
    void aLadderIsNotWashedAway() throws Exception {
        assertFalse(Material.CIRCUITS.blocksMovement());
        check(Blocks.LADDER.defaultBlockState(), 9000, false);
        var river = new River("listed", 1000);
        for (var kept : new legacyconnector.v1_12_2.net.minecraft.block.Block[] {legacyconnector.v1_12_2.net.minecraft.init.Blocks.LADDER,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.REEDS, legacyconnector.v1_12_2.net.minecraft.init.Blocks.CAKE,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.OAK_FENCE}) assertTrue(river.keeps(kept), String.valueOf(kept));
    }
}
