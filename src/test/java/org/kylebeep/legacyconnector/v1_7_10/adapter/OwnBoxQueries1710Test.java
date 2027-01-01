package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * World.getCollidingBoundingBoxes of 1.7.10 handed each block the asked box and the list (x and z of the cells the box meets, y from one below): what the block
 * put there is what the caller gets, of whatever class. 1.12.2's getCollisionBoxes did the same.
 */
class OwnBoxQueries1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    private static RegistryAsItWas blocks;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    private static BlockState host(Block legacy) {
        return LegacyBlockAdapter.create(legacy).block().defaultBlockState();
    }

    /** A box of a mod's own class. */
    static final class Ramp extends AxisAlignedBB {
        Ramp(double x1, double y1, double z1, double x2, double y2, double z2) {
            super(x1, y1, z1, x2, y2, z2);
        }
    }

    /** Asks the world for its neighbour's boxes before it adds its own, as frames and covers do. */
    static class Frame extends Block {
        final List<AxisAlignedBB> asked = new ArrayList<>();
        List<?> beside;
        boolean asks;

        Frame() {
            super(Material.rock);
        }

        @Override
        public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list, Entity entity) {
            asked.add(mask);
            if (asks) {
                asks = false;
                beside = world.func_147461_a(AxisAlignedBB.getBoundingBox(x + 1.1, y + 0.1, z + 0.1, x + 1.9, y + 0.9, z + 0.9));
            }
            var ramp = new Ramp(x, y, z, x + 1, y + 1.5, z + 1);
            if (ramp.intersectsWith(mask)) list.add(ramp);
        }
    }

    private static World world(Map<BlockPos, BlockState> blocks) throws Exception {
        return World.mcc$wrap(BlocksLevel.of(blocks).withWorldData().withServer());
    }

    @Test
    void theCallerGetsTheBlocksOwnBoxes() throws Exception {
        var frame = new Frame();
        var world = world(Map.of(AT, host(frame)));
        var mask = AxisAlignedBB.getBoundingBox(3.2, 70.2, 5.2, 3.8, 70.8, 5.8);
        var boxes = world.func_147461_a(mask);
        assertEquals(1, boxes.size(), boxes.toString());
        assertSame(Ramp.class, boxes.get(0).getClass());
        assertEquals(1, frame.asked.size());
        assertSame(mask, frame.asked.get(0));
    }

    /** One cell below the box: the block stands 1.5 high. */
    @Test
    void theBlockBelowIsAskedToo() throws Exception {
        var world = world(Map.of(AT, host(new Frame())));
        assertEquals(1, world.func_147461_a(AxisAlignedBB.getBoundingBox(3.2, 71.2, 5.2, 3.8, 71.8, 5.8)).size());
        assertEquals(0, world.func_147461_a(AxisAlignedBB.getBoundingBox(3.2, 71.6, 5.2, 3.8, 71.8, 5.8)).size());
    }

    @Test
    void aQuestionInsideTheAnswerIsItsOwn() throws Exception {
        var frame = new Frame();
        frame.asks = true;
        var other = new Frame();
        var world = world(Map.of(AT, host(frame), AT.east(), host(other), AT.west(), Blocks.STONE.defaultBlockState()));
        var boxes = world.func_147461_a(AxisAlignedBB.getBoundingBox(2.2, 70.2, 5.2, 3.8, 70.8, 5.8));
        assertEquals(1, frame.beside.size());
        assertEquals(4.0, ((AxisAlignedBB) frame.beside.get(0)).minX);
        assertEquals(2, boxes.size(), "the stone's and the frame's");
        assertEquals(1, boxes.stream().filter(b -> b.getClass() == Ramp.class).count());
    }

    /** A box that says itself what it meets. */
    static final class Nowhere extends AxisAlignedBB {
        Nowhere() {
            super(3.2, 70.2, 5.2, 3.8, 70.8, 5.8);
        }

        @Override
        public boolean intersectsWith(AxisAlignedBB other) {
            return false;
        }
    }

    @Test
    void theAskedBoxDecides() throws Exception {
        var world = world(Map.of(AT, Blocks.STONE.defaultBlockState()));
        assertEquals(1, world.func_147461_a(AxisAlignedBB.getBoundingBox(3.2, 70.2, 5.2, 3.8, 70.8, 5.8)).size());
        assertEquals(0, world.func_147461_a(new Nowhere()).size());
    }

    /** What walks through the world is no such question: it still meets the shape. */
    @Test
    void theGameStillMeetsTheShape() throws Exception {
        var state = host(new Frame());
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().withServer();
        World.mcc$wrap(level).func_147461_a(AxisAlignedBB.getBoundingBox(3.2, 70.2, 5.2, 3.8, 70.8, 5.8));
        assertEquals(1.5, state.getCollisionShape(level, AT, net.minecraft.world.phys.shapes.CollisionContext.empty()).max(net.minecraft.core.Direction.Axis.Y), 1e-6);
    }

    static final class Ramp1122 extends legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB {
        Ramp1122(double x1, double y1, double z1, double x2, double y2, double z2) {
            super(x1, y1, z1, x2, y2, z2);
        }
    }

    static class Frame1122 extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        final List<Object> asked = new ArrayList<>();

        Frame1122() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        }

        @Override
        public void addCollisionBoxToList(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.World world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB mask,
                List<legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB> list, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, boolean actual) {
            asked.add(mask);
            list.add(new Ramp1122(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
        }
    }

    @Test
    void theCallerIn1122GetsTheBlocksOwnBoxes() throws Exception {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
        var frame = new Frame1122();
        var host = new Legacy1122PlainBlock(frame, BlockBehaviour.Properties.of());
        frame.mcc$modern = host;
        var world = WorldBridge1122.wrap(BlocksLevel.of(Map.of(AT, host.defaultBlockState())).withWorldData().withServer());
        var mask = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(3.2, 70.2, 5.2, 3.8, 70.8, 5.8);
        var boxes = world.getCollisionBoxes(null, mask);
        assertEquals(1, boxes.size());
        assertSame(Ramp1122.class, boxes.get(0).getClass());
        assertTrue(frame.asked.size() == 1 && frame.asked.get(0) == mask);
    }
}
