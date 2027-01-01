package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10 asked each collision box of a block how far the entity may go: a mod's own box, half as high as its bounds in the west, stops it there. */
class TurnedBox1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    private static final class Half extends AxisAlignedBB {
        Half() {
            super(3, 70, 5, 4, 71, 6);
        }

        @Override
        public double calculateYOffset(AxisAlignedBB other, double by) {
            return other.maxX > 3.5 ? super.calculateYOffset(other, by) : AxisAlignedBB.getBoundingBox(3, 70, 5, 4, 70.5, 6).calculateYOffset(other, by);
        }
    }

    private static final class Slanted extends Block {
        Slanted() {
            super(Material.rock);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List boxes, Entity entity) {
            boxes.add(new Half());
        }
    }

    @Test
    void anEntityStandsOnTheBoxsOwnSurface() throws ReflectiveOperationException {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        var block = new Slanted();
        block.mcc$modern = LegacyBlockAdapter.create(block).block();
        var state = ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData();
        var shape = state.getCollisionShape(level, AT).move(3, 70, 5);
        assertEquals(new AABB(AT), shape.bounds());
        assertEquals(-1.5, shape.collide(Direction.Axis.Y, new AABB(3.0, 72, 5.2, 3.4, 73.8, 5.8), -4), 1.0E-9);
        assertEquals(-1.0, shape.collide(Direction.Axis.Y, new AABB(3.6, 72, 5.2, 4.0, 73.8, 5.8), -4), 1.0E-9);
        assertEquals(0.25, shape.collide(Direction.Axis.X, new AABB(2.0, 70, 5.2, 2.75, 71.8, 5.8), 1), 1.0E-9);
    }
}
