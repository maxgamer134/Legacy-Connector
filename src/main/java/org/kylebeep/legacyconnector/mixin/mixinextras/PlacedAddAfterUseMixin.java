package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import org.kylebeep.legacyconnector.core.PlacedAdds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The other half of {@link LevelChunkPlacedAddMixin}: the call after the item's use is left out where Forge left it out. */
@Mixin(CommonHooks.class)
public abstract class PlacedAddAfterUseMixin {
    @WrapWithCondition(method = "onPlaceItemIntoWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;onPlace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private static boolean legacyconnector$addedAfterUse(BlockState placed, Level level, BlockPos pos, BlockState before, boolean moving) {
        return PlacedAdds.afterUse(placed);
    }
}
