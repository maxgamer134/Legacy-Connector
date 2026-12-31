package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Predicate;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import org.kylebeep.legacyconnector.core.UnloadedPattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A block pattern at the edge of the loaded area ({@link UnloadedPattern}). */
@Mixin(BlockPattern.class)
public abstract class UnloadedPatternMixin {
    @WrapOperation(method = "matches(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/core/Direction;Lcom/google/common/cache/LoadingCache;)Lnet/minecraft/world/level/block/state/pattern/BlockPattern$BlockPatternMatch;",
            at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"), require = 0)
    private boolean legacyconnector$notLoaded(Predicate<BlockInWorld> part, Object block, Operation<Boolean> original) {
        return UnloadedPattern.matches(b -> original.call(part, b), (BlockInWorld) block);
    }
}
