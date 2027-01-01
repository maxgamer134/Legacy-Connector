package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.llamalad7.mixinextras.sugar.Local;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesChunk1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesChunk1122.DISPLAY_TICKED}): 1.12.2 coremods act on each block that had its display tick (leaves that fall, motes
 * that rise). A no-op without such a hook.
 */
@CoremodHook
@Mixin(ClientLevel.class)
public abstract class ClientLevelDisplayTickHook1122Mixin {
    @Inject(method = "doAnimateTick", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"),
            require = 0)
    private void legacyconnector$coremodDisplayTicked(int x, int y, int z, int range, RandomSource random, Block marker, BlockPos.MutableBlockPos pos, CallbackInfo ci,
            @Local BlockState state) {
        if (CoremodSitesChunk1122.DISPLAY_TICKED.listed()) CoremodSitesChunk1122.displayTicked((ClientLevel) (Object) this, pos, state);
    }
}
