package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import org.kylebeep.legacyconnector.v1_18_2.client.RenderLayers1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Puts back Forge 40's {@code ItemBlockRenderTypes.canRenderInLayer(BlockState, RenderType)} (an {@code E} row of
 * {@code forward/1.20.1/mixin-targets.tsv}) so that 1.18.2 mods' injections into it keep a target, and lets their answers pick the block's layers
 * ({@link RenderLayers1182}). Applied before mods' mixins (priority).
 */
@Mixin(value = ItemBlockRenderTypes.class, priority = 100)
public abstract class ItemBlockRenderTypesLegacy1182Mixin {
    private static boolean canRenderInLayer(BlockState state, RenderType type) {
        return RenderLayers1182.baseContains(state, type);
    }

    @Inject(method = "getRenderLayers(Lnet/minecraft/world/level/block/state/BlockState;)Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/ChunkRenderTypeSet;", at = @At("RETURN"),
            cancellable = true)
    private static void legacyconnector$legacyLayers(BlockState state, CallbackInfoReturnable<ChunkRenderTypeSet> cir) {
        ChunkRenderTypeSet layers = RenderLayers1182.layers(state, cir.getReturnValue());
        if (layers != null) cir.setReturnValue(layers);
    }
}
