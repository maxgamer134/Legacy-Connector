package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.worldgen.FelledTrees;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Old mods' leaves hear of a log or leaf of the game that went, where the old chunk called its {@code breakBlock}. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkFelledTreeMixin {
    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "onRemove(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void legacyconnector$felled(BlockState before, Level level, BlockPos pos, BlockState now, boolean moving, Operation<Void> remove) {
        remove.call(before, level, pos, now, moving);
        FelledTrees.gone(level, pos, before, now);
    }
}
