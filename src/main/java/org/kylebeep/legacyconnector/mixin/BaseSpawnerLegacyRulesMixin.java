package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.core.SpawnerRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A spawner of 1.4.7 to 1.12.2 created the mob, set it at the candidate position and asked only the mob's own spawn rule; 1.21.1 first
 * rejects a candidate whose box collides and one the type's spawn placement refuses, before any mob exists. A hosted legacy type skips both
 * (the mob host asks the legacy rule once the mob exists), so a mob that may spawn inside or beside blocks is asked at all (#516, OreSpawn
 * worms of a buried spawner). Other types keep the game's checks. See {@link SpawnerRules}.
 */
@Mixin(BaseSpawner.class)
public abstract class BaseSpawnerLegacyRulesMixin {
    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;noCollision(Lnet/minecraft/world/phys/AABB;)Z"), require = 0)
    private boolean legacyconnector$legacyBoxCheck(ServerLevel level, AABB box, Operation<Boolean> original,
            @Local Optional<EntityType<?>> entityType) {
        if (entityType.isPresent() && !SpawnerRules.preChecksApply(entityType.get())) return true;
        return original.call(level, box);
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/SpawnPlacements;checkSpawnRules(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)Z"),
            require = 0)
    private boolean legacyconnector$legacyPlacementCheck(EntityType<?> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos,
            RandomSource random, Operation<Boolean> original) {
        if (!SpawnerRules.preChecksApply(type)) return true;
        return original.call(type, level, reason, pos, random);
    }
}
