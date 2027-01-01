package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodNameTags1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook site (generic, {@code CoremodNameTags1122}): 1.12.2 coremods leave out or draw themselves the name over an entity. A no-op without such a hook. */
@CoremodHook
@Mixin(EntityRenderer.class)
public abstract class EntityRendererNameTagHook1122Mixin {
    @Inject(method = "renderNameTag", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodName1122(Entity entity, Component text, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, CallbackInfo ci) {
        if (CoremodNameTags1122.LABEL.listed() && CoremodNameTags1122.leftOut(entity, text, partialTick)) ci.cancel();
    }
}
