package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.kylebeep.legacyconnector.core.ChunkReadGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells whose data is written into a chunk one of whose mods could not read its own ({@link ChunkReadGuard#asked}). */
@Mixin(value = ChunkDataEvent.class, remap = false)
abstract class ChunkDataTurnMixin {
    @Inject(method = "getData", at = @At("HEAD"))
    private void legacyconnector$whoAsks(CallbackInfoReturnable<CompoundTag> cir) {
        ChunkReadGuard.asked((ChunkDataEvent) (Object) this);
    }
}
