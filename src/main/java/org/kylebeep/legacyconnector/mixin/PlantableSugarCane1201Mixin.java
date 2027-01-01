package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_20_1.net.minecraftforge.common.PlantType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SugarCaneBlock;
import org.spongepowered.asm.mixin.Mixin;

/** Forge 1.20.1's {@code SugarCaneBlock} was an {@code IPlantable} of the beach type ({@link PlantableVanilla1201Mixin}). */
@Mixin(SugarCaneBlock.class)
public abstract class PlantableSugarCane1201Mixin implements IPlantable {
    @Override
    public PlantType getPlantType(BlockGetter level, BlockPos pos) {
        return PlantType.BEACH;
    }

    /** Always the default state, whatever stands there. */
    @Override
    public net.minecraft.world.level.block.state.BlockState getPlant(BlockGetter level, BlockPos pos) {
        return ((net.minecraft.world.level.block.Block) (Object) this).defaultBlockState();
    }
}
