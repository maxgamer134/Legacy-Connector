package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * {@code World.rayTraceBlocks} of a world a mod made itself (a multiblock preview, a schematic): the game has no level behind it, so the line is walked as
 * 1.12.2 walked it, cell by cell, over the states the mod's own {@code getBlockState} answers.
 */
public final class OwnWorldTrace1122 {
    private OwnWorldTrace1122() {}

    public static RayTraceResult trace(World world, Vec3d start, Vec3d end, boolean stopOnLiquid, boolean ignoreBlockWithoutBoundingBox, boolean returnLastUncollidableBlock) {
        if (Double.isNaN(start.x) || Double.isNaN(start.y) || Double.isNaN(start.z) || Double.isNaN(end.x) || Double.isNaN(end.y) || Double.isNaN(end.z)) return null;
        int toX = MathHelper.floor(end.x), toY = MathHelper.floor(end.y), toZ = MathHelper.floor(end.z);
        int x = MathHelper.floor(start.x), y = MathHelper.floor(start.y), z = MathHelper.floor(start.z);
        BlockPos pos = new BlockPos(x, y, z);
        var state = world.getBlockState(pos);
        if ((!ignoreBlockWithoutBoundingBox || state.getCollisionBoundingBox(world, pos) != Block.NULL_AABB) && state.getBlock().canCollideCheck(state, stopOnLiquid)) {
            var hit = state.collisionRayTrace(world, pos, start, end);
            if (hit != null) return hit;
        }
        RayTraceResult last = null;
        for (int steps = 200; steps >= 0; steps--) {
            if (Double.isNaN(start.x) || Double.isNaN(start.y) || Double.isNaN(start.z)) return null;
            if (x == toX && y == toY && z == toZ) return returnLastUncollidableBlock ? last : null;
            // the face of this cell the line leaves through
            double faceX = toX > x ? x + 1.0D : x, faceY = toY > y ? y + 1.0D : y, faceZ = toZ > z ? z + 1.0D : z;
            double dx = end.x - start.x, dy = end.y - start.y, dz = end.z - start.z;
            double atX = toX == x ? 999.0D : (faceX - start.x) / dx, atY = toY == y ? 999.0D : (faceY - start.y) / dy, atZ = toZ == z ? 999.0D : (faceZ - start.z) / dz;
            if (atX == -0.0D) atX = -1.0E-4D;
            if (atY == -0.0D) atY = -1.0E-4D;
            if (atZ == -0.0D) atZ = -1.0E-4D;
            EnumFacing side;
            if (atX < atY && atX < atZ) {
                side = toX > x ? EnumFacing.WEST : EnumFacing.EAST;
                start = new Vec3d(faceX, start.y + dy * atX, start.z + dz * atX);
            } else if (atY < atZ) {
                side = toY > y ? EnumFacing.DOWN : EnumFacing.UP;
                start = new Vec3d(start.x + dx * atY, faceY, start.z + dz * atY);
            } else {
                side = toZ > z ? EnumFacing.NORTH : EnumFacing.SOUTH;
                start = new Vec3d(start.x + dx * atZ, start.y + dy * atZ, faceZ);
            }
            x = MathHelper.floor(start.x) - (side == EnumFacing.EAST ? 1 : 0);
            y = MathHelper.floor(start.y) - (side == EnumFacing.UP ? 1 : 0);
            z = MathHelper.floor(start.z) - (side == EnumFacing.SOUTH ? 1 : 0);
            pos = new BlockPos(x, y, z);
            state = world.getBlockState(pos);
            if (ignoreBlockWithoutBoundingBox && state.getMaterial() != Material.PORTAL && state.getCollisionBoundingBox(world, pos) == Block.NULL_AABB) continue;
            if (state.getBlock().canCollideCheck(state, stopOnLiquid)) {
                var hit = state.collisionRayTrace(world, pos, start, end);
                if (hit != null) return hit;
            } else {
                last = new RayTraceResult(RayTraceResult.Type.MISS, start, side, pos);
            }
        }
        return returnLastUncollidableBlock ? last : null;
    }
}
