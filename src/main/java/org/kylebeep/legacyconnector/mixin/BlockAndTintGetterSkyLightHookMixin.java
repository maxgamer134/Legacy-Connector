package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSites.Client.SKY_LIGHT}): 1.7.10 coremods hook the result of {@code World.getSkyBlockTypeBrightness}; the
 * 1.21 client reads a block's light through {@code BlockAndTintGetter.getBrightness} (the client level, and the region chunk meshing reads). The sky light
 * is passed through the hooks there. Sodium's level slice overrides the method (compat {@code SodiumSliceSkyLightMixin}). No-op without such hooks.
 */
@CoremodHook
@Mixin(BlockAndTintGetter.class)
public interface BlockAndTintGetterSkyLightHookMixin {
    @Inject(method = "getBrightness", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodSkyLight(LightLayer layer, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (layer != LightLayer.SKY || !CoremodSites.Client.SKY_LIGHT.listed()) return;
        Object self = this;
        Level level = self instanceof Level l ? l : self instanceof RenderSectionRegion region ? ((RenderChunkRegionLevelAccess) region).legacyconnector$level() : null;
        if (level == null) return;
        int light = cir.getReturnValueI();
        int hooked = CoremodSites.Client.skyLight(level, pos, light);
        if (hooked != light) cir.setReturnValue(hooked);
    }
}
