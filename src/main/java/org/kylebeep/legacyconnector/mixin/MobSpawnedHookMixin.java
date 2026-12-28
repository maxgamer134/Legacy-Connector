package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesMobs.SPAWNED_LIVING}): 1.7.10 coremods ran a hook at the end of {@code EntityLiving.onSpawnWithEgg}
 * ({@code func_110161_a}), after the class's own spawn setup. Its place is the end of {@code Mob.finalizeSpawn}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(Mob.class)
public abstract class MobSpawnedHookMixin {
    @Inject(method = "finalizeSpawn", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodSpawnedLiving(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason type, SpawnGroupData data,
            CallbackInfoReturnable<SpawnGroupData> cir) {
        if (CoremodSitesMobs.SPAWNED_LIVING.site().listed()) CoremodSitesMobs.spawned(CoremodSitesMobs.SPAWNED_LIVING, (Mob) (Object) this, level);
    }
}
