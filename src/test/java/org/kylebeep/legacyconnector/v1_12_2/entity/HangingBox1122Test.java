package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityHanging;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The box {@code EntityHanging.updateBoundingBox} gives a mod's picture stays on it when the game sets its place again, as a client does after the spawn. */
class HangingBox1122Test {
    public static class Board extends EntityHanging {
        public Board(World world) {
            super(world);
        }

        void hang(BlockPos at, EnumFacing facing) {
            mcc$set$hangingPosition(this, at);
            updateFacingWithBoundingBox(facing);
        }

        @Override
        public int getWidthPixels() {
            return 32;
        }

        @Override
        public int getHeightPixels() {
            return 16;
        }

        @Override
        public void onBroken(Entity by) {}

        @Override
        public void playPlaceSound() {}
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static void near(AABB expected, AABB is, String when) {
        assertEquals(expected.minX, is.minX, 1.0E-6, when);
        assertEquals(expected.minY, is.minY, 1.0E-6, when);
        assertEquals(expected.minZ, is.minZ, 1.0E-6, when);
        assertEquals(expected.maxX, is.maxX, 1.0E-6, when);
        assertEquals(expected.maxY, is.maxY, 1.0E-6, when);
        assertEquals(expected.maxZ, is.maxZ, 1.0E-6, when);
    }

    @Test
    void theBoxStaysOnIt() throws Exception {
        var board = HostedMob1122.thing(Board.class, BlocksLevel.of(Map.of()).withWorldData(), EntityType.ITEM_FRAME);
        board.hang(new BlockPos(10, 64, 20), EnumFacing.EAST);
        // updateBoundingBox: a 32nd of the pixels to each side, half a block along the wall for an even width
        var box = new AABB(10.0, 64.0, 19.0, 10.0625, 65.0, 21.0);
        var host = board.mcc$entity;
        near(box, host.getBoundingBox(), "hung");
        host.setPos(host.getX(), host.getY(), host.getZ());
        near(box, host.getBoundingBox(), "its place set again");
        host.setPos(host.getX() + 3.0D, host.getY(), host.getZ());
        near(box.move(3.0D, 0.0D, 0.0D), host.getBoundingBox(), "moved");
    }
}
