package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesMobs.SPAWNED_ZOMBIE}): 1.7.10 coremods ran a hook at the end of {@code EntityZombie.onSpawnWithEgg}
 * ({@code func_110161_a}), after the class's own spawn setup. Its place is the end of {@code net.minecraft.world.entity.monster.zombie.Zombie.finalizeSpawn}. A no-op without such a hook.
 *
 * <p>Also {@code CoremodSitesServer.ZOMBIE_GROUP}: the hook right after the group data cast reads and changes the group data; its place is where
 * {@code finalizeSpawn} tests its ZombieGroupData (the third load of the data, after the new data for a null one is made).
 */
@CoremodHook
@Mixin(net.minecraft.world.entity.monster.zombie.Zombie.class)
public abstract class ZombieSpawnedHookMixin {
    @Inject(method = "finalizeSpawn", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodSpawnedZombie(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason type, SpawnGroupData data,
            CallbackInfoReturnable<SpawnGroupData> cir) {
        if (CoremodSitesMobs.SPAWNED_ZOMBIE.site().listed()) CoremodSitesMobs.spawned(CoremodSitesMobs.SPAWNED_ZOMBIE, (Mob) (Object) this, level);
    }

    @ModifyVariable(method = "finalizeSpawn", at = @At(value = "LOAD", ordinal = 2), argsOnly = true, require = 0)
    private SpawnGroupData legacyconnector$coremodZombieGroup(SpawnGroupData data) {
        if (!CoremodSitesServer.ZOMBIE_GROUP.listed()) return data;
        return CoremodSitesServer.zombieGroup((net.minecraft.world.entity.monster.zombie.Zombie) (Object) this, data);
    }
}
