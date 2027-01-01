package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;
import org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A 1.12.2 potion type registered under the name of one of the game's potions: that potion has the effects of the mod's type ({@link PotionTypes1122#taken}). */
@Mixin(Potion.class)
public abstract class PotionEffectsTaken1122Mixin {
    @Inject(method = "getEffects", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$effectsOfTheMods(CallbackInfoReturnable<List<MobEffectInstance>> cir) {
        Potion taken = PotionTypes1122.taken((Potion) (Object) this);
        if (taken != null) cir.setReturnValue(taken.getEffects());
    }

    @Inject(method = "hasInstantEffects", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$instantAsTheMods(CallbackInfoReturnable<Boolean> cir) {
        Potion taken = PotionTypes1122.taken((Potion) (Object) this);
        if (taken != null) cir.setReturnValue(taken.hasInstantEffects());
    }
}
