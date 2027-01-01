package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook site (generic, {@code CoremodSitesGen.FIRE_ADDED}) for fire that world generation writes: 1.7.10's chunk called {@code onBlockAdded} for it
 * too, a generation region calls nothing on the block. A no-op without such a hook.
 */
@CoremodHook
@Mixin(WorldGenRegion.class)
public abstract class GeneratedFireHookMixin {
    @WrapMethod(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", require = 0)
    private boolean legacyconnector$coremodGeneratedFire(BlockPos pos, BlockState state, int flags, int recursionLeft, Operation<Boolean> original) {
        if (!CoremodSitesGen.FIRE_ADDED.listed() || !state.is(Blocks.FIRE)) return original.call(pos, state, flags, recursionLeft);
        WorldGenRegion region = (WorldGenRegion) (Object) this;
        BlockPos at = pos.immutable();
        BlockState old = region.getBlockState(at);
        boolean placed = original.call(pos, state, flags, recursionLeft);
        if (placed && CoremodSitesGen.fireSet(state, old)) CoremodSitesGen.fireAdded(region, at);
        return placed;
    }
}
