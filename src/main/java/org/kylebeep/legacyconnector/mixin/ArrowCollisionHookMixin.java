package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodProjectiles;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesWorld.ARROW_BOX}, {@code ARROW_TRACE}): 1.7.10 coremods changed the box an arrow sticks in and the
 * block its move hits. No-ops without such hooks.
 */
@CoremodHook
@Mixin(AbstractArrow.class)
public abstract class ArrowCollisionHookMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"),
            require = 0)
    private VoxelShape legacyconnector$coremodBox(BlockState state, BlockGetter level, BlockPos pos, Operation<VoxelShape> original) {
        VoxelShape shape = original.call(state, level, pos);
        return CoremodSitesWorld.ARROW_BOX.listed() ? CoremodProjectiles.arrowShape((AbstractArrow) (Object) this, pos, shape) : shape;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"), require = 0)
    private BlockHitResult legacyconnector$coremodTrace(Level level, ClipContext context, Operation<BlockHitResult> original) {
        BlockHitResult hit = original.call(level, context);
        return CoremodSitesWorld.ARROW_TRACE.listed() ? CoremodProjectiles.trace((AbstractArrow) (Object) this, context.getFrom(), context.getTo(), hit, true) : hit;
    }
}
