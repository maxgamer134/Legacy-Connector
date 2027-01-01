package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The bush's own answer which ground it takes: Forge's {@code Block.canSustainPlant} asked it before its rules by plant type. */
@Mixin(BushBlock.class)
public interface BushSoilAccessor {
    @Invoker("mayPlaceOn")
    boolean legacyconnector$mayPlaceOn(BlockState soil, BlockGetter level, BlockPos pos);
}
