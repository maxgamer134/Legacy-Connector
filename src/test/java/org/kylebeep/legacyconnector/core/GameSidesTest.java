package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;

/**
 * Forge's World.isSideSolid asked the block's own rule, for the game's blocks too. The expected sides are read from Forge 1.7.10's and 1.12.2's Block.isSideSolid
 * (d u n s w e), not from today's shapes.
 */
class GameSidesTest {
    private record One(BlockState state) implements BlockGetter {
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pos.equals(BlockPos.ZERO) ? state : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static String world1710(BlockState state) {
        var out = new StringBuilder();
        var view = BlockAccessView.of(new One(state));
        for (var side : legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) {
            if (view.isSideSolid(0, 0, 0, side, false)) out.append(side.mcc$modern().getName().charAt(0));
        }
        return out.toString();
    }

    private static String world1122(BlockState state) {
        var out = new StringBuilder();
        var view = WorldBridge1122.access(new One(state));
        for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) {
            if (view.isSideSolid(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 0, 0), side, false)) out.append(side.mcc$modern().getName().charAt(0));
        }
        return out.toString();
    }

    private static void is(String old, String later, BlockState state) {
        assertEquals(old, world1710(state), "1.7.10 " + state);
        assertEquals(later, world1122(state), "1.12.2 " + state);
    }

    @Test
    void whatIsSeenThroughHasNoSolidSide() {
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.GLASS, Blocks.WHITE_STAINED_GLASS, Blocks.ICE, Blocks.GLOWSTONE, Blocks.TNT, Blocks.BEACON}) {
            is("", "", block.defaultBlockState());
        }
        is("dunswe", "dunswe", Blocks.STONE.defaultBlockState());
        is("dunswe", "dunswe", Blocks.REDSTONE_BLOCK.defaultBlockState());
        is("nswe", "nswe", Blocks.FARMLAND.defaultBlockState());
        is("u", "u", Blocks.HOPPER.defaultBlockState());
    }

    @Test
    void theUndersideOfASlabCountsFrom18On() {
        var slab = Blocks.OAK_SLAB.defaultBlockState();
        var type = net.minecraft.world.level.block.SlabBlock.TYPE;
        is("", "d", slab);
        is("u", "u", slab.setValue(type, net.minecraft.world.level.block.state.properties.SlabType.TOP));
        is("dunswe", "dunswe", slab.setValue(type, net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
    }

    @Test
    void aStairIsSolidWhereItClimbsWhateverItsCorner() {
        var stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        for (var shape : StairsShape.values()) {
            String more = switch (shape) {
                case INNER_LEFT -> "e";
                case INNER_RIGHT -> "w";
                default -> "";
            };
            is("n", "dn" + more, stair.setValue(StairBlock.SHAPE, shape));
            more = switch (shape) {
                case INNER_LEFT -> "w";
                case INNER_RIGHT -> "e";
                default -> "";
            };
            is("un", "un" + more, stair.setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.SHAPE, shape));
        }
    }

    /** 1.12.2's "stone_slab" and "stone_stairs" are the smooth stone slab and the cobblestone stairs of today; a mod that reads today's own and puts them back keeps them. */
    @Test
    void aBlockWithAReusedNameStaysItself() {
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.STONE_SLAB, Blocks.STONE_STAIRS, Blocks.SMOOTH_STONE_SLAB, Blocks.COBBLESTONE_STAIRS}) {
            var legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(block.defaultBlockState());
            assertEquals(block, org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(legacy).getBlock());
        }
    }

    /** 1.7.10's "stone_slab" and "stone_stairs" are other blocks too: today's own keep the sides their shape has, which the version did not know. */
    @Test
    void todaysStoneSlabAndStairsKeepTheirSides() {
        var type = net.minecraft.world.level.block.SlabBlock.TYPE;
        var slab = Blocks.STONE_SLAB.defaultBlockState();
        assertEquals("dunswe", world1710(slab.setValue(type, net.minecraft.world.level.block.state.properties.SlabType.DOUBLE)));
        assertEquals("u", world1710(slab.setValue(type, net.minecraft.world.level.block.state.properties.SlabType.TOP)));
        assertEquals("dn", world1710(Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH)));
        assertEquals("n", world1710(Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH)));
        assertEquals("dunswe", world1710(Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(type, net.minecraft.world.level.block.state.properties.SlabType.DOUBLE)));
        // the blocks 1.7.10 did not have whose name it used for another
        var reused = new java.util.TreeSet<String>();
        for (var block : BuiltInRegistries.BLOCK) {
            var old = BlockAccessView.of(new One(block.defaultBlockState())).getBlock(0, 0, 0);
            if (old.mcc$vanilla == null || old.mcc$vanilla.legacyId() >= 0) continue;
            assertTrue(old.mcc$modernOnly(), block.toString());
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.block(old.mcc$vanilla.legacyName()) != null) reused.add(BuiltInRegistries.BLOCK.getKey(block).getPath());
        }
        assertEquals("[pumpkin, stone_slab, stone_stairs]", reused.toString());
    }

    /** The world and the block at the position say the same, for every state of every block of the game that the version had. */
    @Test
    void theWorldAndTheBlockAgree() {
        var wrong = new TreeMap<String, String>();
        int seen1710 = 0, seen1122 = 0;
        for (var block : BuiltInRegistries.BLOCK) for (var state : block.getStateDefinition().getPossibleStates()) {
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")) continue;
            var old = BlockAccessView.of(new One(state));
            var side1710 = legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP;
            if (legacyconnector.v1_7_10.net.minecraft.block.Block.mcc$gameSideSolid(old.getBlock(0, 0, 0), old, 0, 0, 0, side1710) != null) {
                seen1710++;
                var out = new StringBuilder();
                for (var side : legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) {
                    if (old.getBlock(0, 0, 0).isSideSolid(old, 0, 0, 0, side)) out.append(side.mcc$modern().getName().charAt(0));
                }
                if (!out.toString().equals(world1710(state))) wrong.put("1.7.10 " + state, out + " and " + world1710(state));
            }
            var later = WorldBridge1122.access(new One(state));
            var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 0, 0);
            var there = later.getBlockState(at);
            seen1122++;
            var out = new StringBuilder();
            for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) {
                if (there.getBlock().isSideSolid(there, later, at, side)) out.append(side.mcc$modern().getName().charAt(0));
            }
            if (!out.toString().equals(world1122(state))) wrong.put("1.12.2 " + state, out + " and " + world1122(state));
        }
        assertTrue(seen1710 > 1000 && seen1122 > 10000, seen1710 + " and " + seen1122 + " states");
        assertEquals("{}", wrong.toString());
    }
}
