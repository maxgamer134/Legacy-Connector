package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEntryPointSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A translated 1.20.1 entity whose {@code findDimensionEntryPoint} answers null does not change dimension ({@link LegacyEntryPointSource}). */
@Mixin(Entity.class)
public abstract class EntityLegacyEntryPoint1201Mixin {
    @Inject(method = "changeDimension", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$legacyEntryPoint(TeleportTransition transition, CallbackInfoReturnable<Entity> cir) {
        if (this instanceof LegacyEntryPointSource && !LegacyEntryPointSource.allows(this, transition.newLevel())) cir.setReturnValue(null);
    }
}
