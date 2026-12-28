package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_18_2.migrate.HookedQuads1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"): Sodium asks a block's model for its quads itself, so a translated mod's hook of that question in the game's
 * block renderer (a part cut out of a wall's face for what is set into it) never ran for chunks. The hooks are asked here too ({@link HookedQuads1182}).
 * Two reads for every question when no mod has such a hook; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.frapi.render.AbstractBlockRenderContext", remap = false)
public abstract class SodiumHookedQuadsMixin {
    private static final String MODEL = "bufferDefaultModel(Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;)V";

    @Inject(method = MODEL, at = @At("HEAD"), remap = false, require = 0)
    private void legacyconnector$beginHooked(BakedModel model, BlockState state, CallbackInfo ci) {
        HookedQuads1182.begin();
    }

    @WrapOperation(method = MODEL, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/caffeinemc/mods/sodium/client/services/PlatformModelAccess;getQuads(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;"
                    + "Lnet/minecraft/core/BlockPos;Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;"
                    + "Lnet/minecraft/core/Direction;Lnet/minecraft/util/RandomSource;Lnet/minecraft/client/renderer/rendertype/RenderType;"
                    + "Lnet/caffeinemc/mods/sodium/client/services/SodiumModelData;)Ljava/util/List;"), remap = false, require = 0)
    private List<BakedQuad> legacyconnector$hookedQuads(@Coerce Object access, BlockAndTintGetter level, BlockPos pos, BakedModel model, BlockState state, Direction side,
            RandomSource random, RenderType layer, @Coerce Object data, Operation<List<BakedQuad>> original) {
        List<BakedQuad> hooked = HookedQuads1182.quads(level, pos, model, state, side, layer, data);
        return hooked != null ? hooked : original.call(access, level, pos, model, state, side, random, layer, data);
    }
}
