package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.SetWalkTargetFromBlockMemory;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import org.kylebeep.legacyconnector.v1_18_2.migrate.WalkTargets1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.18.2's {@code SetWalkTargetFromBlockMemory} was a behavior object (fields memoryType, speedModifier, closeEnoughDist, tooFarDistance,
 * tooLongUnreachableDuration) whose {@code start(level, villager, time)} set the walk target; mods cancelled that start to keep a villager where it is
 * (Blue Skies' shovelers and nightwatchers near their job site). 1.21.1 builds the behavior in {@code create(...)}. Each behavior {@code create} returns now
 * goes with a 1.18.2-shaped object (its fields answered by {@link WalkTargets1182}, mc-calls $get$ rows) whose put-back {@code start} (E row) runs before
 * the 1.21.1 one: a cancelled start skips it, as before. Applied before mods' mixins (priority).
 */
@Mixin(value = SetWalkTargetFromBlockMemory.class, priority = 100)
public abstract class SetWalkTargetFromBlockMemoryLegacy1182Mixin {
    @Inject(method = "create", at = @At("RETURN"), cancellable = true)
    private static void lc$legacyBehavior(MemoryModuleType<GlobalPos> memory, float speed, int closeEnough, int tooFar, int tooLongUnreachable,
            CallbackInfoReturnable<OneShot<Villager>> cir) {
        cir.setReturnValue(WalkTargets1182.wrap(cir.getReturnValue(), memory, speed, closeEnough, tooFar, tooLongUnreachable));
    }

    /** 1.18.2 {@code start}: its own work is the 1.21.1 behavior, run after it when no mod cancelled it. */
    protected void start(ServerLevel level, Villager villager, long time) {
        WalkTargets1182.proceed(this);
    }
}
