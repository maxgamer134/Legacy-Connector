package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.api.internal.InPlaceMods;
import org.kylebeep.legacyconnector.core.UnreadHosted;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The saved data of a translated mod's block entity that throws while loading is kept instead of dropped with the next save ({@link UnreadHosted}). */
@Mixin(BlockEntity.class)
public abstract class BlockEntityUnreadMixin implements UnreadHosted.Holder {
    @Unique private CompoundTag legacyconnector$original;
    @Unique private ListTag legacyconnector$displaced;

    @Override
    public void legacyconnector$keep(CompoundTag original, ListTag displaced) {
        legacyconnector$original = original;
        legacyconnector$displaced = displaced;
    }

    @Override
    public CompoundTag legacyconnector$original() {
        return legacyconnector$original;
    }

    @Override
    public ListTag legacyconnector$displaced() {
        return legacyconnector$displaced;
    }

    @Inject(method = "loadStatic", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$readKept(BlockPos pos, BlockState state, CompoundTag tag, HolderLookup.Provider registries,
            CallbackInfoReturnable<BlockEntity> cir) {
        if (UnreadHosted.hasKept(tag)) cir.setReturnValue(UnreadHosted.loadKept(pos, state, tag, registries, InPlaceMods::isContentNamespace));
    }

    @Inject(method = "loadStatic", at = @At("RETURN"), cancellable = true)
    private static void legacyconnector$keepWhatFailed(BlockPos pos, BlockState state, CompoundTag tag, HolderLookup.Provider registries,
            CallbackInfoReturnable<BlockEntity> cir) {
        if (cir.getReturnValue() != null) return;
        BlockEntity standIn = UnreadHosted.standIn(pos, state, tag, InPlaceMods::isContentNamespace);
        if (standIn != null) cir.setReturnValue(standIn);
    }
}
