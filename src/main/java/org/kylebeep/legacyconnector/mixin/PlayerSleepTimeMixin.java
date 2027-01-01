package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.SleepAsk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A sleeping player's tick asks whether it is time to sleep: the old events learn which question it is ({@link SleepAsk}). */
@Mixin(Player.class)
public abstract class PlayerSleepTimeMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/event/EventHooks;canEntityContinueSleeping(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/player/Player$BedSleepingProblem;)Z"))
    private boolean legacyconnector$asksTime(LivingEntity sleeper, Player.BedSleepingProblem problem, Operation<Boolean> original) {
        return SleepAsk.time(sleeper, () -> original.call(sleeper, problem));
    }
}
