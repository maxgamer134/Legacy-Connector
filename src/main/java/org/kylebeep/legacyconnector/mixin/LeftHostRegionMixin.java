package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.LeftHost;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * An unfinished chunk keeps the block entity of the block that stood there before, and a finished one refuses it by its type. The host of legacy tile
 * entities fits every block of the game, so a chest generated over a mod's machine would hold the machine: it goes with its block here, before whoever
 * placed the chest asks for its block entity ({@link LeftHost#replaced}). The same for a mod's block over another one.
 */
@Mixin(WorldGenRegion.class)
public abstract class LeftHostRegionMixin {
    @WrapOperation(method = "setBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState legacyconnector$leftHost(ChunkAccess chunk, BlockPos pos, BlockState state, boolean moved, Operation<BlockState> original) {
        BlockState before = original.call(chunk, pos, state, moved);
        if (before != null && before.hasBlockEntity() && state.hasBlockEntity() && before.getBlock() != state.getBlock()
                && LeftHost.replaced(chunk.getBlockEntity(pos), state)) chunk.removeBlockEntity(pos);
        return before;
    }
}
