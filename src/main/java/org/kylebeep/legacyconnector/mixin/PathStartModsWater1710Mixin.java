package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.FlyNodeEvaluator;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A mob in water starts its path at the water's surface, which these look for block by block: a 1.7.10 mod's water counts. */
@Mixin({WalkNodeEvaluator.class, FlyNodeEvaluator.class, GroundPathNavigation.class})
public abstract class PathStartModsWater1710Mixin {
    @WrapOperation(method = {"getStart", "getSurfaceY"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"), require = 0)
    private boolean legacyconnector$modsWater(BlockState state, Block water, Operation<Boolean> original) {
        return original.call(state, water) || MaterialWater1710.isWater(state);
    }
}
