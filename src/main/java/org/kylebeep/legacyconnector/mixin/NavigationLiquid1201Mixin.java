package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAnswers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A legacy mod's navigation is asked itself whether its mob is in a liquid, as up to 1.20.1 ({@link OldAnswers1201#inLiquid}). */
@Mixin({GroundPathNavigation.class, WaterBoundPathNavigation.class, FlyingPathNavigation.class})
public abstract class NavigationLiquid1201Mixin {
    @WrapOperation(method = "canUpdatePath", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;isInLiquid()Z"))
    private boolean legacyconnector$askTheNavigation(Mob mob, Operation<Boolean> original) {
        return OldAnswers1201.inLiquid((PathNavigation) (Object) this, () -> original.call(mob));
    }
}
