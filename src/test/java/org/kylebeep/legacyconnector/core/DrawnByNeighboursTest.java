package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** The old games worked the arms of a fence and the lines of redstone out while drawing; a mod that writes the plain block has it joined to what is beside it. */
class DrawnByNeighboursTest {
    private static final BlockPos AT = new BlockPos(5, 64, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        var blocks = new HashMap<BlockPos, BlockState>();
        blocks.put(AT.below(), Blocks.STONE.defaultBlockState());
        blocks.put(AT.east(), Blocks.STONE.defaultBlockState());
        blocks.put(AT.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        return BlocksLevel.withTiles(blocks, false).withServer();
    }

    private static BlockState by1122(BlocksLevel level, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5), block.getDefaultState(), 2);
        return level.getBlockState(AT);
    }

    private static BlockState by1710(BlocksLevel level, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).setBlock(5, 64, 5, block, 0, 2);
        return level.getBlockState(AT);
    }

    @Test
    void aFenceHasItsArms() throws Exception {
        for (var fence : new BlockState[] {by1122(level(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.OAK_FENCE), by1710(level(), legacyconnector.v1_7_10.net.minecraft.init.Blocks.fence)}) {
            assertTrue(fence.is(Blocks.OAK_FENCE), "" + fence);
            assertTrue(fence.getValue(BlockStateProperties.EAST) && fence.getValue(BlockStateProperties.NORTH), "" + fence);
            assertTrue(!fence.getValue(BlockStateProperties.WEST) && !fence.getValue(BlockStateProperties.SOUTH), "" + fence);
        }
    }

    @Test
    void redstoneHasItsLines() throws Exception {
        for (var wire : new BlockState[] {by1122(level(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_WIRE),
                by1710(level(), legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_wire)}) {
            assertTrue(wire.is(Blocks.REDSTONE_WIRE), "" + wire);
            assertEquals(RedstoneSide.SIDE, wire.getValue(RedStoneWireBlock.NORTH), "" + wire);
            assertEquals(RedstoneSide.SIDE, wire.getValue(RedStoneWireBlock.SOUTH), "a line goes on to the other side");
            assertEquals(RedstoneSide.NONE, wire.getValue(RedStoneWireBlock.EAST), "" + wire);
        }
    }

    /** Joined to nothing, redstone of the old games gave its power to all sides; today's dot gives none. */
    @Test
    void redstoneAloneReachesAllSides() throws Exception {
        for (int version = 0; version < 2; version++) {
            var level = BlocksLevel.withTiles(Map.of(AT.below(), Blocks.STONE.defaultBlockState()), false).withServer();
            var wire = version == 0 ? by1710(level, legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_wire)
                    : by1122(level, legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_WIRE);
            for (var side : RedStoneWireBlock.PROPERTY_BY_DIRECTION.values()) assertEquals(RedstoneSide.SIDE, wire.getValue(side), "" + wire);
        }
    }

    @Test
    void redstoneThatIsThereKeepsItsShape() throws Exception {
        var dot = Blocks.REDSTONE_WIRE.defaultBlockState();
        var level = BlocksLevel.withTiles(Map.of(AT, dot), false).withServer();
        assertEquals(dot, by1122(level, legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_WIRE));
        assertEquals(dot, by1710(level, legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_wire));
    }

    /** Joining changes what is written, not how: one write, with the flags the mod gave, and no other block asked for. */
    @Test
    void oneWriteWithTheModsFlags() throws Exception {
        for (int flags = 2; flags <= 3; flags++) {
            for (int version = 0; version < 2; version++) {
                for (int kind = 0; kind < 2; kind++) {
                    var level = level();
                    level.asked = new java.util.ArrayList<>();
                    if (version == 0) {
                        legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).setBlock(5, 64, 5,
                                kind == 0 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.fence : legacyconnector.v1_7_10.net.minecraft.init.Blocks.glass_pane, 0, flags);
                    } else {
                        new legacyconnector.v1_12_2.net.minecraft.world.World(level) {}.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5),
                                (kind == 0 ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.OAK_FENCE : legacyconnector.v1_12_2.net.minecraft.init.Blocks.GLASS_PANE).getDefaultState(), flags);
                    }
                    assertEquals(java.util.List.of("5, 64, 5 flags " + flags), level.asked, "version " + version);
                    assertTrue(level.getBlockState(AT).getValue(BlockStateProperties.EAST));
                }
            }
        }
    }

    /** Working the joints out only reads: every kind, with a level that notes whatever else it is asked. */
    @Test
    void nothingIsTold() throws Exception {
        var level = level();
        var told = new java.util.ArrayList<String>();
        var reads = (net.minecraft.world.level.LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.LevelAccessor.class}, (proxy, method, args) -> {
                    if (method.getReturnType() == void.class || method.getReturnType() == boolean.class && method.getName().matches("setBlock|removeBlock|destroyBlock|addFreshEntity"))
                        told.add(method.getName());
                    return method.invoke(level, args);
                });
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.OAK_FENCE, Blocks.NETHER_BRICK_FENCE, Blocks.GLASS_PANE, Blocks.IRON_BARS, Blocks.COBBLESTONE_WALL,
                Blocks.OAK_STAIRS, Blocks.OAK_FENCE_GATE, Blocks.REDSTONE_WIRE, Blocks.TRIPWIRE, Blocks.CHORUS_PLANT, Blocks.GRASS_BLOCK, Blocks.PODZOL, Blocks.MYCELIUM}) {
            assertTrue(WrittenKinds.joins(block.defaultBlockState()), "" + block);
            assertTrue(NeighbourUpdates.drawn(block.defaultBlockState(), reads, AT).is(block), "" + block);
        }
        assertEquals(java.util.List.of(), told);
    }

    /** A chunk being made is joined when it is finished: nothing around is even read (this region has no chunks to read). */
    @Test
    void notWhileTheLandIsMade() throws Exception {
        var region = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.WorldGenRegion.class);
        for (var state : new BlockState[] {Blocks.OAK_FENCE.defaultBlockState(), Blocks.REDSTONE_WIRE.defaultBlockState(), Blocks.CHORUS_PLANT.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState()})
            org.junit.jupiter.api.Assertions.assertSame(state, NeighbourUpdates.drawn(state, region, AT));
    }

    /** What a quarry or a builder writes by the thousand asks for nothing at all. */
    @Test
    void theRestAsksNothing() {
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.AIR, Blocks.STONE, Blocks.DIRT, Blocks.OAK_LOG, Blocks.OAK_LEAVES, Blocks.STONE_SLAB, Blocks.CHEST,
                Blocks.WATER, Blocks.SAND, Blocks.TORCH, Blocks.OAK_DOOR}) {
            org.junit.jupiter.api.Assertions.assertFalse(WrittenKinds.joins(block.defaultBlockState()), "" + block);
            org.junit.jupiter.api.Assertions.assertSame(block.defaultBlockState(), NeighbourUpdates.drawn(block.defaultBlockState(), null, AT));
        }
    }
}
