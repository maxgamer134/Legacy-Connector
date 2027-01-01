package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.LateWrites;
import org.kylebeep.legacyconnector.mixin.ChunkMapSaveInvoker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PACK COMPAT (C2ME 0.4.0): its chunk system (on by default) lets go of a chunk by itself, on the server thread, and never saves a finished one that did not
 * come into the world. One that an old mod's tick wrote to ({@link LateWrites#toSave}) is saved here, with and without its asynchronous saving.
 */
@Pseudo
@Mixin(targets = {"com.ishland.c2me.rewrites.chunksystem.common.statuses.ReadFromDisk", "com.ishland.c2me.rewrites.chunksystem.common.statuses.ReadFromDiskAsync"}, remap = false)
public abstract class C2meLateWritesMixin {
    @Inject(method = "lambda$downgradeFromThis$0", require = 0, at = @At(value = "INVOKE", target = "Lcom/ishland/flowsched/scheduler/ItemHolder;getFlags()I"))
    private void legacyconnector$withWhatWasWritten(CallbackInfoReturnable<Object> cir, @Local ChunkAccess chunk) {
        if (chunk instanceof LevelChunk whole && LateWrites.unsaved(whole) && whole.getLevel() instanceof ServerLevel level)
            ((ChunkMapSaveInvoker) level.getChunkSource().chunkMap).legacyconnector$save(LateWrites.toSave(whole));
    }
}
