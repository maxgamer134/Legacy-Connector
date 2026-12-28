package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.util.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** The portal arithmetic of 1.15: corners, shares and exits, compared with the values 1.15.2's own code gives. */
class Portals1152Test {
    private static BlockPattern.BlockPatternMatch portal(Direction.Axis along, Direction.AxisDirection side) {
        return Portals1152.match(new BlockUtil.FoundRectangle(new BlockPos(10, 64, 20), 2, 3), along, side, null);
    }

    @Test
    void theFirstCornerDependsOnTheFront() {
        assertEquals(new BlockPos(11, 66, 20), portal(Direction.Axis.X, Direction.AxisDirection.POSITIVE).getFrontTopLeft());
        assertEquals(Direction.SOUTH, portal(Direction.Axis.X, Direction.AxisDirection.POSITIVE).getForwards());
        assertEquals(new BlockPos(10, 66, 20), portal(Direction.Axis.X, Direction.AxisDirection.NEGATIVE).getFrontTopLeft());
        assertEquals(new BlockPos(10, 66, 20), portal(Direction.Axis.Z, Direction.AxisDirection.POSITIVE).getFrontTopLeft());
        assertEquals(new BlockPos(10, 66, 21), portal(Direction.Axis.Z, Direction.AxisDirection.NEGATIVE).getFrontTopLeft());
    }

    @Test
    void anEntityLeavesWhereItEnteredWhenTheFrontsFaceEachOther() {
        for (Direction.Axis along : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
            BlockPattern.BlockPatternMatch in = portal(along, Direction.AxisDirection.POSITIVE), out = portal(along, Direction.AxisDirection.NEGATIVE);
            Vec3 at = along == Direction.Axis.X ? new Vec3(10.7, 64.0, 20.5) : new Vec3(10.5, 64.0, 20.7);
            Vec3 offset = Portals1152.offset(in, at), speed = new Vec3(0.1, 0.2, 0.3);
            LegacyPatternPortalInfo1152 info = Portals1152.output(out, in.getForwards(), new BlockPos(10, 64, 20), offset.y, speed, offset.x);
            assertEquals(0.0, info.pos.distanceTo(at), 1e-9, along + " " + info.pos);
            assertEquals(speed, info.speed);
            assertEquals(0, info.angle);
        }
    }

    @Test
    void aTurnedPortalTurnsTheEntity() {
        LegacyPatternPortalInfo1152 info = Portals1152.output(portal(Direction.Axis.Z, Direction.AxisDirection.POSITIVE), Direction.NORTH,
                new BlockPos(10, 64, 20), 1.0, new Vec3(0.1, 0.2, 0.3), 0.25);
        assertEquals(new Vec3(10.5, 64.0, 21.5), info.pos);
        assertEquals(new Vec3(0.3, 0.2, -0.1), info.speed); // yaw +270: south (+z) becomes east (+x)
        assertEquals(270, info.angle);
    }
}
