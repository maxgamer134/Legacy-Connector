package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Collection;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.core.ColourlessEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A hosted mod's effect of colour 0 gives off no particles, as until 1.20.1 ({@link ColourlessEffects}); the first read of the effects is the particles'. */
@Mixin(LivingEntity.class)
public abstract class ColourlessEffectsMixin {
    @ModifyExpressionValue(method = "updateSynchronizedMobEffectParticles", require = 0,
            at = @At(value = "INVOKE", target = "Ljava/util/Map;values()Ljava/util/Collection;", ordinal = 0))
    private Collection<MobEffectInstance> legacyconnector$colourlessEffects(Collection<MobEffectInstance> effects) {
        return ColourlessEffects.withParticles(effects);
    }
}
