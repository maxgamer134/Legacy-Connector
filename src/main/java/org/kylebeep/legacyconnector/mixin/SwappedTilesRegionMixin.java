package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.SwappedTiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The same in world generation, where the block entity waits as a stub until somebody asks for it ({@link SwappedTiles}). */
@Mixin(WorldGenRegion.class)
public abstract class SwappedTilesRegionMixin {
    @Inject(method = "getBlockEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;getString(Ljava/lang/String;)Ljava/lang/String;"), cancellable = true)
    private void legacyconnector$swappedStub(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir, @Local ChunkAccess chunk, @Local CompoundTag tag, @Local BlockState state) {
        var maker = SwappedTiles.of(state);
        BlockEntity made = maker == null ? null : SwappedTiles.load(maker, pos, state, tag, ((WorldGenRegion) (Object) this).registryAccess());
        if (made == null) return;
        chunk.setBlockEntity(made);
        cir.setReturnValue(made);
    }

    /** Asked only for a finished chunk, right before the game casts the block. */
    @Inject(method = "setBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getBlock()Lnet/minecraft/world/level/block/Block;"), cancellable = true)
    private void legacyconnector$swappedSet(BlockPos pos, BlockState state, int flags, int limit, CallbackInfoReturnable<Boolean> cir, @Local ChunkAccess chunk) {
        var maker = SwappedTiles.of(state);
        if (maker == null) return;
        BlockEntity made = maker.make(pos, state);
        if (made != null) chunk.setBlockEntity(made);
        else chunk.removeBlockEntity(pos);
        if (state.hasPostProcess((WorldGenRegion) (Object) this, pos)) chunk.markPosForPostprocessing(pos); // the rest of the method
        cir.setReturnValue(true);
    }
}
