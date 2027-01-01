package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.FungusBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Which plants old Forge asked its sapling event for. */
public final class Saplings {
    private Saplings() {}

    /** A sapling that becomes a tree. The game asks one event for big mushrooms and fungi as well; the old game asked none for a mushroom. */
    public static boolean growsTree(BlockState plant) {
        return !(plant.getBlock() instanceof MushroomBlock) && !(plant.getBlock() instanceof FungusBlock);
    }
}
