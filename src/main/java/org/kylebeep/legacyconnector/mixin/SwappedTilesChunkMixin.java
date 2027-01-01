package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.SwappedTiles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A chunk makes the old mod's tile entity for a vanilla block that runs its block ({@link SwappedTiles}); the game casts such a block to its own kind with an entity. */
@Mixin(LevelChunk.class)
public abstract class SwappedTilesChunkMixin {
    @Shadow
    @Final
    Level level;

    /** The second question is of the block that was placed: answered no, the game leaves its block entity to what was done here. */
    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;hasBlockEntity()Z", ordinal = 1))
    private boolean legacyconnector$swappedPlaced(BlockState state, Operation<Boolean> original, @Local(argsOnly = true) BlockPos pos) {
        var maker = SwappedTiles.of(state);
        if (maker == null) return original.call(state);
        SwappedTiles.placed((LevelChunk) (Object) this, maker, pos, state);
        return false;
    }

    @Inject(method = "createBlockEntity", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$swappedCreate(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        BlockState state = ((LevelChunk) (Object) this).getBlockState(pos);
        var maker = SwappedTiles.of(state);
        if (maker != null) cir.setReturnValue(maker.make(pos, state));
    }

    @Inject(method = "promotePendingBlockEntity", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$swappedPromote(BlockPos pos, CompoundTag tag, CallbackInfoReturnable<BlockEntity> cir) {
        LevelChunk chunk = (LevelChunk) (Object) this;
        BlockState state = chunk.getBlockState(pos);
        var maker = SwappedTiles.of(state);
        BlockEntity made = maker == null ? null : SwappedTiles.load(maker, pos, state, tag, level.registryAccess());
        if (made == null) return;
        made.setLevel(level);
        chunk.addAndRegisterBlockEntity(made);
        cir.setReturnValue(made);
    }
}
