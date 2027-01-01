package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.core.EndlessEffects;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An endless effect does not count; the game asks its potion with the entity's age instead. A potion of a mod for 1.19.3 or older knows only a number that falls
 * from the largest one ({@link EndlessEffects}): it is asked with that. Potions of the game and of newer mods are asked as ever.
 */
@Mixin(MobEffectInstance.class)
public abstract class EndlessEffectTickLegacyMixin implements EndlessEffects.Lived {
    @Unique
    private int legacyconnector$lived;

    @Shadow
    public abstract boolean isInfiniteDuration();

    @Shadow
    public abstract Holder<MobEffect> getEffect();

    @Override
    public int legacyconnector$lived() {
        return legacyconnector$lived;
    }

    // the argument, so that VanillaSwapEffectTick1122Mixin hands it to the potion a 1.12.2 mod put in place of one of the game's
    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;shouldApplyEffectTickThisTick(II)Z"), index = 0)
    private int legacyconnector$countDown(int duration) {
        if (!isInfiniteDuration()) return duration;
        MobEffect effect = getEffect().value();
        return EndlessEffects.ofOldMod(effect) || VanillaSwap1122.effectSwapOf(effect) != null ? EndlessEffects.OLD - legacyconnector$lived : duration;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void legacyconnector$live(LivingEntity entity, Runnable onExpiration, CallbackInfoReturnable<Boolean> cir) {
        if (isInfiniteDuration()) legacyconnector$lived++;
        else legacyconnector$lived = 0;
    }
}
