package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StateEdits1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.12.2 coremods answer how much a block darkens the corners beside it ({@code IBlockState.getAmbientOcclusionLightValue}); the game's chunk building, Sodium's
 * and Embeddium's ask the modern state. Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockShadeHook1122Mixin {
    @Shadow
    protected abstract BlockState asState();

    @ModifyReturnValue(method = "getShadeBrightness", at = @At("RETURN"), require = 0)
    private float legacyconnector$editedShade(float shade, BlockGetter level, BlockPos pos) {
        return StateEdits1122.corners(shade, asState());
    }
}
