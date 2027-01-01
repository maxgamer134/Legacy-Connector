package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEnds1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook site {@code CoremodSitesEnds1710.PORTAL_MAY}: 1.7.10's {@code BlockPortal.onEntityCollidedWithBlock}. */
@CoremodHook
@Mixin(NetherPortalBlock.class)
public abstract class PortalTouchHook1710Mixin {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodPortalTouch(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        if (CoremodSitesEnds1710.PORTAL_MAY.listed() && CoremodSitesEnds1710.keptOut(state, level, pos, entity)) ci.cancel();
    }
}
