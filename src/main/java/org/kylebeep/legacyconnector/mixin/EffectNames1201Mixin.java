package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EffectNames1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An old mod's effect under the name of one of the game's has that effect's turns and, where the mod leaves it to the base class, its work ({@link EffectNames1201}). */
@Mixin(MobEffect.class)
public abstract class EffectNames1201Mixin {
    @ModifyReturnValue(method = "shouldApplyEffectTickThisTick", at = @At("RETURN"))
    private boolean legacyconnector$turnsOfTheName(boolean turn, int duration, int amplifier) {
        if (turn) return true;
        MobEffect game = EffectNames1201.turns((MobEffect) (Object) this);
        return game != null && game.shouldApplyEffectTickThisTick(duration, amplifier);
    }

    @Inject(method = "applyEffectTick", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$workOfTheName(LivingEntity entity, int amplifier, CallbackInfoReturnable<Boolean> cir) {
        MobEffect game = EffectNames1201.work((MobEffect) (Object) this);
        if (game != null) cir.setReturnValue(game.applyEffectTick(entity, amplifier));
    }

    @Inject(method = "applyInstantenousEffect", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$splashOfTheName(Entity source, Entity indirectSource, LivingEntity entity, int amplifier, double health, CallbackInfo ci) {
        MobEffect game = EffectNames1201.instant((MobEffect) (Object) this);
        if (game == null) return;
        game.applyInstantenousEffect(source, indirectSource, entity, amplifier, health);
        ci.cancel();
    }
}
