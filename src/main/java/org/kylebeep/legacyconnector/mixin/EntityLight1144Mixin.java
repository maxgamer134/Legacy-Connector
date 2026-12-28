package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_14_4.migrate.EntityLight1144;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A 1.14.4 entity with its own {@code getLightColor()} is drawn in that light, a burning one in full light, as 1.14's render dispatcher did. Every other
 * entity is lit as before, and without a 1.14.4 or 1.13.2 mod the mixin is not applied at all ({@code LegacyMixinPlugin}).
 */
@Mixin(EntityRenderer.class)
public abstract class EntityLight1144Mixin {
    @Inject(method = "getPackedLightCoords", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$ownLight(Entity entity, float partialTicks, CallbackInfoReturnable<Integer> cir) {
        if (entity instanceof EntityLight1144 own) cir.setReturnValue(entity.isOnFire() ? LightTexture.FULL_BRIGHT : own.getLightColor());
    }
}
