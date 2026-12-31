package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Blocks1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Up to 1.19.2 a waterlogged block had no room for more water ({@code !WATERLOGGED && fluid == WATER}), so a bucket emptied on it put the water beside it;
 * 1.21.1 says yes for any water and the bucket is emptied into nothing. A block of an old mod that inherits the answer, or asks super for it, gets the
 * old one; the game's own blocks and newer mods' keep 1.21.1's.
 */
@Mixin(SimpleWaterloggedBlock.class)
public interface SimpleWaterloggedBlockMixin {
    @Inject(method = "canPlaceLiquid", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$oldWetBlock(Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        if (Blocks1192.oldWetBlock(state)) cir.setReturnValue(false);
    }
}
