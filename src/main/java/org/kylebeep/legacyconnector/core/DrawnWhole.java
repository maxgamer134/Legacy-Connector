package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A hosted block whose outline is not the shape that is clicked. The old games clicked what the block's own trace answered and outlined the bounds it left,
 * the whole cube for the many blocks that set them back.
 */
public interface DrawnWhole {
    /** What is outlined for {@code player}, or null when it is the shape that is clicked. */
    VoxelShape mcc$drawnWhole(Level level, BlockPos pos, Player player);

    /** {@code drawn}, or null where the click has the same shape. */
    static VoxelShape differing(VoxelShape drawn, VoxelShape clicked) {
        return drawn == null || clicked == null || drawn.isEmpty() || clicked.isEmpty() || drawn.bounds().equals(clicked.bounds()) ? null : drawn;
    }
}
