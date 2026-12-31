package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesHeads.CACTUS} and {@code CACTUS_1122}): 1.7.10 and 1.12.2 coremods put a hook at the head of
 * {@code BlockCactus.canBlockStay}, whose answer stood for the game's (a cactus beside a block, on another ground). A no-op without such hooks.
 */
@CoremodHook
@Mixin(CactusBlock.class)
public abstract class CactusStayHookMixin {
    @Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodCactusStays(BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesHeads.CACTUS.listed() && !CoremodSitesHeads.CACTUS_1122.listed()) return;
        if (!state.is(Blocks.CACTUS) || !(level instanceof LevelAccessor world)) return;
        Boolean answer = CoremodSitesHeads.cactusStays(state, world, pos);
        if (answer != null) cir.setReturnValue(answer);
    }
}
