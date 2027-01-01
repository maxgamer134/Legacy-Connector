package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.SLAB_BOUNDS}): the end of 1.7.10's {@code BlockSlab.setBlockBoundsBasedOnState}, where a coremod sets other
 * bounds. The outline and the collision box follow.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(SlabBlock.class)
public abstract class SlabBoundsHook1710Mixin {
    @ModifyReturnValue(method = "getShape", at = @At("RETURN"), require = 0)
    private VoxelShape legacyconnector$coremodBounds(VoxelShape shape, BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // the states are asked without a world while the game starts, before any mod is there
        return level == EmptyBlockGetter.INSTANCE ? shape : CoremodSitesEdits.slab(state, level, pos, shape);
    }
}
