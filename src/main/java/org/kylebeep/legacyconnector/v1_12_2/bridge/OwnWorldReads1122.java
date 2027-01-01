package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;

/** What 1.12.2's {@code World} answers from its blocks and chunks, for a world a mod made itself ({@link OwnWorlds1122}): the ground, the boxes an entity meets. */
public final class OwnWorldReads1122 {
    private OwnWorldReads1122() {}

    /** {@code getTopSolidOrLiquidBlock}: above the first block from the top that blocks movement and is no leaves or foliage, y -1 without one. */
    public static BlockPos ground(World world, BlockPos pos) {
        Chunk chunk = world.getChunk(pos);
        BlockPos at = new BlockPos(pos.getX(), chunk.getTopFilledSegment() + 16, pos.getZ());
        while (at.getY() >= 0) {
            BlockPos below = at.down();
            var state = chunk.getBlockState(below);
            if (state.getMaterial().blocksMovement() && !state.getBlock().isLeaves(state, world, below) && !state.getBlock().isFoliage(world, below)) break;
            at = below;
        }
        return at;
    }

    /** The blocks' part of {@code getCollisionBoxes}: the cells the box meets and one around them, without the edges of that. */
    public static void boxes(World world, Entity entity, AxisAlignedBB box, List<AxisAlignedBB> out) {
        int x1 = MathHelper.floor(box.minX) - 1, x2 = MathHelper.ceil(box.maxX) + 1;
        int y1 = MathHelper.floor(box.minY) - 1, y2 = MathHelper.ceil(box.maxY) + 1;
        int z1 = MathHelper.floor(box.minZ) - 1, z2 = MathHelper.ceil(box.maxZ) + 1;
        for (int x = x1; x < x2; x++) {
            for (int z = z1; z < z2; z++) {
                boolean sideX = x == x1 || x == x2 - 1, sideZ = z == z1 || z == z2 - 1;
                if (sideX && sideZ || !world.isBlockLoaded(new BlockPos(x, 64, z))) continue;
                for (int y = y1; y < y2; y++) {
                    if ((sideX || sideZ) && y == y2 - 1) continue;
                    BlockPos at = new BlockPos(x, y, z);
                    world.getBlockState(at).addCollisionBoxToList(world, at, box, out, entity, false);
                }
            }
        }
    }
}
