package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesMore1122} gravity constants, RUNNING_PARTICLES, INSIDE_BLOCK): 1.12.2 coremods replace the gravity constants of entity ticks with a hook (the modern gravity is scaled by the answer over the constant), skip the running particles, and call a hook after each block an entity is inside. A no-op without such a hook.
 */
@CoremodHook
@Mixin(Entity.class)
public abstract class EntityHook1122Mixin {
    @Inject(method = "getGravity", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodGravityConstant1122(CallbackInfoReturnable<Double> cir) {
        if (!CoremodSitesMore1122.gravityListed()) return;
        double value = cir.getReturnValueD();
        double changed = CoremodSitesMore1122.gravity((Entity) (Object) this, value);
        if (changed != value) cir.setReturnValue(changed);
    }

    @Inject(method = "spawnSprintParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodRunningParticles(CallbackInfo ci) {
        if (CoremodSitesMore1122.RUNNING_PARTICLES.listed() && !CoremodSitesMore1122.runningParticles((Entity) (Object) this)) ci.cancel();
    }

    @WrapOperation(method = "checkInsideBlocks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;entityInside(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)V"),
            require = 0)
    private void legacyconnector$coremodInsideBlock(BlockState state, Level level, BlockPos pos, Entity entity, Operation<Void> original) {
        original.call(state, level, pos, entity);
        if (CoremodSitesMore1122.INSIDE_BLOCK.listed()) CoremodSitesMore1122.insideBlock(entity, pos);
    }

    @Inject(method = "turn", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodTurned(double yRot, double xRot, CallbackInfo ci) {
        if (org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.TURN.listed()) {
            org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.turned((Entity) (Object) this, yRot);
        }
    }
}
