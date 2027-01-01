package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodAsked1122.Client.texture}): 1.12.2 coremods answer {@code getEntityTexture} of the game's renderers. Applied only
 * when a coremod hooks one ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(LivingEntityRenderer.class)
public abstract class EntityTextureHook1122Mixin {
    @WrapOperation(method = "getRenderType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/resources/ResourceLocation;"),
            require = 0)
    private ResourceLocation legacyconnector$coremodTexture(LivingEntityRenderer<?, ?> renderer, Entity entity, Operation<ResourceLocation> original) {
        return CoremodAsked1122.Client.texture(entity, original.call(renderer, entity));
    }
}
