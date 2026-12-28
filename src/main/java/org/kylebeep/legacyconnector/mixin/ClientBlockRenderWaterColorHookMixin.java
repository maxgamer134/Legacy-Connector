package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site of the water colour (generic, {@link CoremodSitesBlockRender#WATER_COLOR}): 1.7.10's {@code BlockLiquid.colorMultiplier} for water.
 * The modern water tint of every path (vanilla's water, bubble column and water cauldron block colours, NeoForge's water fluid tint, which vanilla's
 * liquid renderer and Sodium's fluid renderer both ask) is {@code BiomeColors.getAverageWaterColor}. Mesher threads only read a cache the client thread
 * fills. A no-op without such a hook.
 */
@CoremodHook
@Mixin(BiomeColors.class)
public abstract class ClientBlockRenderWaterColorHookMixin {
    @Inject(method = "getAverageWaterColor(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"), cancellable = true,
            require = 0)
    private static void legacyconnector$coremodWaterColor(BlockAndTintGetter getter, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (!CoremodSitesBlockRender.WATER_COLOR.listed()) return;
        int modern = cir.getReturnValueI();
        int tint = CoremodSitesBlockRender.waterTint(getter, pos, modern);
        if (tint != modern) cir.setReturnValue(tint);
    }
}
