package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.NeighbourNotices1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A block set with its neighbours to be told: 1.12.2's event says that observers are told too ({@link NeighbourNotices1122#changed}). */
@Mixin(Level.class)
public abstract class LevelChangedNeighbours1122Mixin {
    @WrapOperation(method = "markAndNotifyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;blockUpdated(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V"))
    private void legacyconnector$tellNeighbours(Level level, BlockPos pos, Block block, Operation<Void> original) {
        NeighbourNotices1122.changed(pos, () -> original.call(level, pos, block));
    }
}
