package org.kylebeep.legacyconnector.mixin;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.model.SkullModelBase;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.7.10 and 1.12.2 drew every head (placed, worn, held) through {@code TileEntitySkullRenderer} ({@code func_152674_a}, {@code func_188190_a}), where coremods hook the head model
 * ({@link CoremodSites.Client#SKULL_MODEL}: a player-model mod binds the owner's custom head there). Every 1.21.1 head asks
 * {@code getRenderType(type, profile)} and then {@code renderSkull(...)}; for a player head with a profile, while such a hook is listed, the head is offered
 * to the hooks with the legacy model, and drawn through it when a hook put its own part in it ({@code TileEntitySkullRenderer.mcc$drawHooked}).
 */
@Mixin(SkullBlockRenderer.class)
public abstract class SkullRenderCoremodHookMixin {
    /** The profile of the player head being drawn, between getRenderType and renderSkull (the render thread only). */
    private static GameProfile lc$pendingHead;
    /** The render type getRenderType answered for it: a renderSkull call with another one is not that head. */
    private static RenderType lc$pendingType;

    @Inject(method = "getRenderType(Lnet/minecraft/world/level/block/SkullBlock$Type;Lnet/minecraft/world/item/component/ResolvableProfile;)Lnet/minecraft/client/renderer/RenderType;",
            at = @At("RETURN"), require = 0)
    private static void lc$rememberHead(SkullBlock.Type type, @Nullable ResolvableProfile profile, CallbackInfoReturnable<RenderType> cir) {
        lc$pendingHead = type == SkullBlock.Types.PLAYER && profile != null
                && (CoremodSites.Client.SKULL_MODEL.listed() || CoremodSitesPlayer1122.SKULL_START.listed()) ? profile.gameProfile() : null;
        lc$pendingType = lc$pendingHead != null ? cir.getReturnValue() : null;
    }

    @Inject(method = "renderSkull(Lnet/minecraft/core/Direction;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/SkullModelBase;Lnet/minecraft/client/renderer/RenderType;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void lc$hookedHead(@Nullable Direction direction, float yRot, float animation, PoseStack pose, MultiBufferSource buffers, int light,
            SkullModelBase model, RenderType renderType, CallbackInfo ci) {
        GameProfile profile = lc$pendingHead;
        RenderType expected = lc$pendingType;
        lc$pendingHead = null;
        lc$pendingType = null;
        if (profile == null || expected != renderType || !CoremodSites.Client.SKULL_MODEL.active() && !CoremodSitesPlayer1122.SKULL_START.active()) return;
        int face = direction == null ? 1 : switch (direction) {
            case NORTH -> 2;
            case SOUTH -> 3;
            case WEST -> 4;
            case EAST -> 5;
            default -> 1;
        };
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            if (legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer.mcc$drawHooked(profile, face, face == 1 ? yRot : 0.0F)
                    || legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer.mcc$drawHooked(profile, direction, direction == null ? yRot : 0.0F, animation)) {
                ci.cancel();
            }
        } finally {
            RenderContext.end();
        }
    }
}
