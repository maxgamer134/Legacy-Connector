package org.kylebeep.legacyconnector.mixin;

import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.AnimalPanic;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DroppedMembers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mod's class made from 1.20.1's {@code AnimalPanic(speed, shouldPanic)}: a hurt mob panics when that predicate says so. Every other one is the game's. */
@Mixin(AnimalPanic.class)
public abstract class OldPanic1201Mixin {
    @Unique
    private Predicate<PathfinderMob> legacyconnector$shouldPanic;

    @Inject(method = "<init>(FLjava/util/function/Function;)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$keep(float speed, Function<?, ?> causes, CallbackInfo ci) {
        legacyconnector$shouldPanic = DroppedMembers1201.takePanic();
    }

    @Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$ask(ServerLevel level, PathfinderMob mob, CallbackInfoReturnable<Boolean> cir) {
        if (legacyconnector$shouldPanic == null) return;
        cir.setReturnValue(mob.getBrain().hasMemoryValue(MemoryModuleType.HURT_BY) && legacyconnector$shouldPanic.test(mob));
    }
}
