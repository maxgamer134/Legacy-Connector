package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.core.SpawnerRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A spawner of 1.4.7 to 1.12.2 created the mob, set it at the candidate position and asked only the mob's own spawn rule; 1.21.1 first
 * rejects a candidate whose box collides and one the type's spawn placement refuses, before any mob exists. A hosted legacy type skips both
 * (the mob host asks the legacy rule once the mob exists), so a mob that may spawn inside or beside blocks is asked at all (#516, OreSpawn
 * worms of a buried spawner). Other types keep the game's checks; while a 1.12.2 mod listens for {@code CheckSpawn}, a place they refuse still gets its
 * mob and the old mods alone are asked about it. See {@link SpawnerRules}.
 */
@Mixin(BaseSpawner.class)
public abstract class BaseSpawnerLegacyRulesMixin {
    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;noCollision(Lnet/minecraft/world/phys/AABB;)Z"), require = 0)
    private boolean legacyconnector$legacyBoxCheck(ServerLevel level, AABB box, Operation<Boolean> original,
            @Local Optional<EntityType<?>> entityType, @Share("refused") LocalBooleanRef refused) {
        refused.set(false); // the next candidate
        if (entityType.isPresent() && !SpawnerRules.preChecksApply(entityType.get())) return true;
        if (original.call(level, box)) return true;
        if (entityType.isEmpty() || !SpawnerRules.asked(entityType.get())) return false;
        refused.set(true);
        return true;
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/SpawnPlacements;checkSpawnRules(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)Z"),
            require = 0)
    private boolean legacyconnector$legacyPlacementCheck(EntityType<?> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
            RandomSource random, Operation<Boolean> original, @Share("refused") LocalBooleanRef refused) {
        if (!SpawnerRules.preChecksApply(type) || refused.get()) return true;
        if (original.call(type, level, reason, pos, random)) return true;
        if (!SpawnerRules.asked(type)) return false;
        refused.set(true);
        return true;
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/event/EventHooks;checkSpawnPositionSpawner(Lnet/minecraft/world/entity/Mob;Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/level/SpawnData;Lnet/minecraft/world/level/BaseSpawner;)Z"),
            require = 0)
    private boolean legacyconnector$legacyQuestion(Mob mob, ServerLevelAccessor accessor, MobSpawnType reason, SpawnData data, BaseSpawner spawner,
            Operation<Boolean> original, @Local(argsOnly = true) ServerLevel level, @Share("refused") LocalBooleanRef refused) {
        return refused.get() ? SpawnerRules.allowed(mob, level, spawner) : original.call(mob, accessor, reason, data, spawner);
    }
}
