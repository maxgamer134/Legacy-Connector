package org.kylebeep.legacyconnector.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** {@code LivingEntity.tickEffects} for the legacy {@code updatePotionEffects}'s super call (a coremod's override dispatched by the swap slot). */
@Mixin(net.minecraft.world.entity.LivingEntity.class)
public interface LivingEntityTickEffectsInvoker {
    @Invoker("tickEffects")
    void legacyconnector$tickEffects();
}
