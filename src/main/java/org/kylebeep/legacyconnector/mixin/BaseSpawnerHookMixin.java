package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SpawnData;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesWorld.SPAWNER_MOB/SPAWNER_PLAYER}, {@code CoremodSitesEdits.SPAWNER_ACTIVE}): 1.7.10 coremods answered whether a mob spawner is active
 * (a player in range) and whether the mob it rolled may spawn there (DragonAPI's spawner events: spawners that work without players nearby,
 * or that refuse mobs). Spawner blocks only; a no-op without such hooks.
 */
@CoremodHook
@Mixin(BaseSpawner.class)
public abstract class BaseSpawnerHookMixin {
    @Inject(method = "isNearPlayer", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodNearPlayer(Level level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesWorld.spawnerListed()) return;
        Boolean answer = CoremodSitesWorld.spawnerActivated(level, pos);
        if (answer != null) cir.setReturnValue(answer);
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/event/EventHooks;checkSpawnPositionSpawner(Lnet/minecraft/world/entity/Mob;Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/level/SpawnData;Lnet/minecraft/world/level/BaseSpawner;)Z"),
            require = 0)
    private boolean legacyconnector$coremodSpawnerMob(Mob mob, net.minecraft.world.level.ServerLevelAccessor accessor, MobSpawnType type, SpawnData data, BaseSpawner spawner,
            Operation<Boolean> original, @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos pos) {
        if (CoremodSitesWorld.SPAWNER_MOB.listed()) {
            Boolean answer = CoremodSitesWorld.spawnerMobAllowed(mob, level, pos);
            if (answer != null) return answer;
        }
        return original.call(mob, accessor, type, data, spawner);
    }
}
