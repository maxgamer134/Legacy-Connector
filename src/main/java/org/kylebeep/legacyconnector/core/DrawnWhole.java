package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A hosted block whose outline is not the shape that is clicked. The old games clicked what the block's own trace answered and outlined the bounds it left,
 * the whole cube for the many blocks that set them back, or the selection box of a block that answers one of its own.
 */
public interface DrawnWhole {
    /** What is outlined for {@code player}, or null when it is the shape that is clicked. */
    VoxelShape mcc$drawnWhole(Level level, BlockPos pos, Player player);

    /** {@code drawn}, or null where the click has the same shape. */
    static VoxelShape differing(VoxelShape drawn, VoxelShape clicked) {
        return drawn == null || clicked == null || drawn.isEmpty() || clicked.isEmpty() || same(drawn.bounds(), clicked.bounds()) ? null : drawn;
    }

    /** Far from the origin of the world a box loses its last digits. */
    private static boolean same(net.minecraft.world.phys.AABB a, net.minecraft.world.phys.AABB b) {
        return Math.abs(a.minX - b.minX) < 1.0E-5D && Math.abs(a.minY - b.minY) < 1.0E-5D && Math.abs(a.minZ - b.minZ) < 1.0E-5D
                && Math.abs(a.maxX - b.maxX) < 1.0E-5D && Math.abs(a.maxY - b.maxY) < 1.0E-5D && Math.abs(a.maxZ - b.maxZ) < 1.0E-5D;
    }
}
