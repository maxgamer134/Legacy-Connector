package org.kylebeep.legacyconnector;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;

/** The little of a level a furnace asks for when its input changes: recipes (none), and to be told that it changed. Made without its constructor. */
public final class FurnaceLevel extends ServerLevel {
    private RecipeManager recipes;

    private FurnaceLevel() {
        super(null, null, null, null, null, null, null, false, 0, null, false, null);
    }

    public static FurnaceLevel create() {
        try {
            return Allocated.of(FurnaceLevel.class);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Override
    public RecipeManager recipeAccess() {
        if (recipes == null) recipes = new RecipeManager(RegistryAccess.EMPTY);
        return recipes;
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState getBlockState(BlockPos pos) {
        return net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState();
    }

    @Override
    public boolean setBlock(BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int flags) {
        return true;
    }

    @Override
    public void blockEntityChanged(BlockPos pos) {}

    @Override
    public void updateNeighbourForOutputSignal(BlockPos pos, Block block) {}
}
