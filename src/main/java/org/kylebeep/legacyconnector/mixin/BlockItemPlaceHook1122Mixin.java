package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesMore1122.MAY_PLACE}): 1.12.2 coremods decide whether a block may be placed at a position first thing in {@code World.mayPlace}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(BlockItem.class)
public abstract class BlockItemPlaceHook1122Mixin {
    @Inject(method = "canPlace", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodMayPlace(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesMore1122.MAY_PLACE.listed()) return;
        Boolean may = CoremodSitesMore1122.mayPlace(context.getLevel(), state, context.getClickedPos());
        if (may != null) cir.setReturnValue(may);
    }
}
