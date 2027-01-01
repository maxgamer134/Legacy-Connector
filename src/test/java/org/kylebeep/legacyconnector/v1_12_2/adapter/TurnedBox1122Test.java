package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 asked each collision box of a block how far the entity may go: a mod's own box, half as high as its bounds in the west, stops it there. */
class TurnedBox1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    private static final class Half extends AxisAlignedBB {
        Half() {
            super(3, 70, 5, 4, 71, 6);
        }

        @Override
        public double calculateYOffset(AxisAlignedBB other, double by) {
            return other.maxX > 3.5 ? super.calculateYOffset(other, by) : new AxisAlignedBB(3, 70, 5, 4, 70.5, 6).calculateYOffset(other, by);
        }
    }

    private static final class Slanted extends Block {
        Slanted() {
            super(Material.ROCK);
        }

        @Override
        public void addCollisionBoxToList(IBlockState state, World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, AxisAlignedBB mask,
                List<AxisAlignedBB> boxes, Entity entity, boolean actual) {
            boxes.add(new Half());
        }

        /** The two halves, the nearer first. */
        @Override
        public RayTraceResult collisionRayTrace(IBlockState state, World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, Vec3d start, Vec3d end) {
            var low = new AxisAlignedBB(3, 70, 5, 3.5, 70.5, 6).calculateIntercept(start, end);
            var high = new AxisAlignedBB(3.5, 70, 5, 4, 71, 6).calculateIntercept(start, end);
            var met = low == null || high != null && start.squareDistanceTo(high.hitVec) < start.squareDistanceTo(low.hitVec) ? high : low;
            return met == null ? null : new RayTraceResult(met.hitVec, met.sideHit, pos);
        }
    }

    /** A look over the lower half goes past the block; one down onto it meets the half's own top, not that of the bounds. */
    @Test
    void aClickMeetsTheBoxsOwnSurface() throws ReflectiveOperationException {
        var level = slanted();
        var state = level.getBlockState(AT);
        var outline = state.getShape(level, AT);
        assertNull(outline.clip(new Vec3(3.25, 70.75, 3), new Vec3(3.25, 70.75, 8), AT));
        var down = outline.clip(new Vec3(3.25, 73, 5.5), new Vec3(3.25, 69, 5.5), AT);
        assertEquals(new Vec3(3.25, 70.5, 5.5), down.getLocation());
        assertEquals(Direction.UP, down.getDirection());
        assertEquals(AT, down.getBlockPos());
        assertEquals(71.0, outline.clip(new Vec3(3.75, 73, 5.5), new Vec3(3.75, 69, 5.5), AT).getLocation().y, 1.0E-9);
        assertEquals(new AABB(0, 0, 0, 1, 1, 1), outline.bounds());
        // the game's own look
        var look = level.clip(new net.minecraft.world.level.ClipContext(new Vec3(3.25, 70.75, 3), new Vec3(3.25, 70.75, 8),
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        assertEquals(net.minecraft.world.phys.HitResult.Type.MISS, look.getType());
    }

    @Test
    void anEntityStandsOnTheBoxsOwnSurface() throws ReflectiveOperationException {
        var level = slanted();
        var shape = level.getBlockState(AT).getCollisionShape(level, AT).move(3, 70, 5);
        assertEquals(new AABB(AT), shape.bounds());
        assertEquals(-1.5, shape.collide(Direction.Axis.Y, new AABB(3.0, 72, 5.2, 3.4, 73.8, 5.8), -4), 1.0E-9);
        assertEquals(-1.0, shape.collide(Direction.Axis.Y, new AABB(3.6, 72, 5.2, 4.0, 73.8, 5.8), -4), 1.0E-9);
        assertEquals(0.25, shape.collide(Direction.Axis.X, new AABB(2.0, 70, 5.2, 2.75, 71.8, 5.8), 1), 1.0E-9);
    }

    private static BlocksLevel slanted() throws ReflectiveOperationException {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        var block = new Slanted();
        block.mcc$modern = new Legacy1122PlainBlock(block, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        var state = ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
        return BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData();
    }
}
