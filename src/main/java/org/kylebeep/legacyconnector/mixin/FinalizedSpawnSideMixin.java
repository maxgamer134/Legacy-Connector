package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.neoforge.event.EventHooks;
import org.kylebeep.legacyconnector.core.ServerWork;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A mob gets its first equipment and data on the server only. A mod that builds a rough far view places structure pieces on a thread of its own, outside any
 * chunk stage and any decoration, so the event itself carries the mark old listeners read as their side ({@link ServerWork#step}).
 */
@Mixin(EventHooks.class)
public abstract class FinalizedSpawnSideMixin {
    @WrapMethod(method = "finalizeMobSpawn")
    private static SpawnGroupData legacyconnector$serverSide(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason type, SpawnGroupData data,
                                                             Operation<SpawnGroupData> original) {
        return ServerWork.step(() -> original.call(mob, level, difficulty, type, data));
    }
}
