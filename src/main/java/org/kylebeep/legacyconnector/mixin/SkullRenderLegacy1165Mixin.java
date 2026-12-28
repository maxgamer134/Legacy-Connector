package org.kylebeep.legacyconnector.mixin;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;
import org.kylebeep.legacyconnector.v1_16_5.client.Skulls1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.16's static {@code SkullTileEntityRenderer.render(direction, yRot, type, profile, animation, pose, buffers, light)} and {@code getRenderType(type,
 * profile)}, put back on {@code SkullBlockRenderer} ({@code E} rows of {@code forward/1.20.1/mixin-targets.tsv}) so that 1.16.5 mods' injections into
 * them (a mod drawing its own skull type there) still have a target. Applied before mods' mixins (priority). Every 1.21.1 head (block, item, worn) asks
 * {@code getRenderType(type, profile)} and then {@code renderSkull(..., model, renderType)}; for a 1.16.5 mod's own skull type ({@link Skulls1165}) that
 * draw goes through the 1.16 method, as 1.16 drew every head, whose own body draws it the 1.21.1 way.
 *
 * <p>{@code getRenderType(type, profile)} kept its shape until 1.20.1, and every head asked it, vanilla's too: a 1.20.1 mod that gives the creeper head
 * its own texture there is asked for every head again. The 1.21.1 method's answer goes through the old one, whose body returns it unchanged.
 */
@Mixin(value = SkullBlockRenderer.class, priority = 100)
public abstract class SkullRenderLegacy1165Mixin {
    /** The type and profile of the head being drawn, between getRenderType and renderSkull (the render thread only). */
    private static SkullBlock.Type lc$pendingType;
    private static GameProfile lc$pendingProfile;
    private static SkullModelBase lc$drawModel;
    private static RenderType lc$drawType;

    @Inject(method = "getRenderType(Lnet/minecraft/world/level/block/SkullBlock$Type;Lnet/minecraft/world/item/component/ResolvableProfile;)Lnet/minecraft/client/renderer/rendertype/RenderType;",
            at = @At("HEAD"))
    private static void lc$rememberType(SkullBlock.Type type, @Nullable ResolvableProfile profile, CallbackInfoReturnable<RenderType> cir) {
        if (lc$drawType != null) return;   // the 1.16 method's own getRenderType call
        lc$pendingType = Skulls1165.isLegacyType(type) ? type : null;
        lc$pendingProfile = lc$pendingType != null && profile != null ? profile.gameProfile() : null;
    }

    /** The 1.21.1 method's answer while the old method is asked about it, and whether either of them runs for the other. */
    private static RenderType lc$answer;
    private static boolean lc$asking;

    @Inject(method = "getRenderType(Lnet/minecraft/world/level/block/SkullBlock$Type;Lnet/minecraft/world/item/component/ResolvableProfile;)Lnet/minecraft/client/renderer/rendertype/RenderType;",
            at = @At("RETURN"), cancellable = true)
    private static void lc$askOldMethod(SkullBlock.Type type, @Nullable ResolvableProfile profile, CallbackInfoReturnable<RenderType> cir) {
        if (lc$asking) return;   // the old method was called itself: its injections ran
        RenderType answer = cir.getReturnValue();
        lc$asking = true;
        lc$answer = answer;
        try {
            RenderType asked = getRenderType(type, profile == null ? null : profile.gameProfile());
            if (asked != answer) cir.setReturnValue(asked);
        } finally {
            lc$asking = false;
            lc$answer = null;
        }
    }

    @Inject(method = "renderSkull(Lnet/minecraft/core/Direction;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/SkullModelBase;Lnet/minecraft/client/renderer/rendertype/RenderType;)V",
            at = @At("HEAD"), cancellable = true)
    private static void lc$legacyDraw(@Nullable Direction direction, float yRot, float animation, PoseStack pose, MultiBufferSource buffers, int light,
            SkullModelBase model, RenderType renderType, CallbackInfo ci) {
        SkullBlock.Type type = lc$pendingType;
        if (type == null || lc$drawType != null) return;
        GameProfile profile = lc$pendingProfile;
        lc$pendingType = null;
        lc$pendingProfile = null;
        lc$drawModel = model;
        lc$drawType = renderType;
        try {
            renderSkull(direction, yRot, type, profile, animation, pose, buffers, light);
        } finally {
            lc$drawModel = null;
            lc$drawType = null;
        }
        ci.cancel();
    }

    /** 1.16's {@code render(direction, yRot, type, profile, animation, pose, buffers, light)}: the head of the type, drawn the 1.21.1 way. */
    private static void renderSkull(@Nullable Direction direction, float yRot, SkullBlock.Type type, @Nullable GameProfile profile, float animation,
            PoseStack pose, MultiBufferSource buffers, int light) {
        SkullModelBase model = lc$drawModel != null ? lc$drawModel : Skulls1165.model(type);
        RenderType renderType = lc$drawType != null ? lc$drawType : getRenderType(type, profile);
        lc$pendingType = null;   // a direct call's own getRenderType call is not a head still to come
        lc$pendingProfile = null;
        if (model == null) return;
        SkullModelBase previousModel = lc$drawModel;
        RenderType previousType = lc$drawType;
        lc$drawModel = model;
        lc$drawType = renderType;
        try {
            SkullBlockRenderer.renderSkull(direction, yRot, animation, pose, buffers, light, model, renderType);
        } finally {
            lc$drawModel = previousModel;
            lc$drawType = previousType;
        }
    }

    /** 1.16-1.20.1's {@code getRenderType(type, profile)} (1.21.1 takes a resolvable profile). */
    private static RenderType getRenderType(SkullBlock.Type type, @Nullable GameProfile profile) {
        if (lc$asking) return lc$answer;
        lc$asking = true;
        try {
            return SkullBlockRenderer.getRenderType(type, profile == null ? null : new ResolvableProfile(profile));
        } finally {
            lc$asking = false;
        }
    }
}
