package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.20.1's navigations asked their own {@code isInLiquid()} where 1.21.1's ask the mob: a mod's override (fish in a fluid of the mod's own) is asked again. */
@Mixin({GroundPathNavigation.class, FlyingPathNavigation.class, WaterBoundPathNavigation.class, AmphibiousPathNavigation.class})
public abstract class OldLiquidNavigation1201Mixin {
    @WrapOperation(method = {"canUpdatePath", "canMoveDirectly"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;isInLiquid()Z"), require = 0)
    private boolean legacyconnector$ownLiquid(Mob mob, Operation<Boolean> original) {
        return (Object) this instanceof AskedOverrides1201.InLiquid own ? own.isInLiquid() : original.call(mob);
    }
}
