package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.SavedBlockStates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A block state an older version wrote into a mod's own data keeps what the game renamed since ({@link SavedBlockStates}). */
@Mixin(NbtUtils.class)
public abstract class NbtUtilsSavedStatesMixin {
    @Inject(method = "readBlockState", at = @At("RETURN"), cancellable = true)
    private static void legacyconnector$olderState(HolderGetter<Block> blocks, CompoundTag tag, CallbackInfoReturnable<BlockState> cir) {
        BlockState read = cir.getReturnValue(), now = SavedBlockStates.now(read, tag);
        if (now != read) cir.setReturnValue(now);
    }
}
