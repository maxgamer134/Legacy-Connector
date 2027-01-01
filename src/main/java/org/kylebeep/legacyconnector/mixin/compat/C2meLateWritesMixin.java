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
 * PACK COMPAT (C2ME 0.3.0 and 0.4.0, whose lambdas have other numbers): its chunk system (on by default) lets go of a chunk by itself, on the server
 * thread, and never saves a finished one that did not come into the world. One that an old mod's tick wrote to ({@link LateWrites#toSave}) is saved
 * here: the way without its asynchronous saving ({@link C2meLateWritesAsyncMixin} is the other).
 */
@Pseudo
@Mixin(targets = "com.ishland.c2me.rewrites.chunksystem.common.statuses.ReadFromDisk", remap = false)
public abstract class C2meLateWritesMixin {
    @Inject(method = "@legacyconnector:lambda(lambda$downgradeFromThis$0|(Lcom/ishland/c2me/rewrites/chunksystem/common/ChunkLoadingContext;)Lio/reactivex/rxjava3/core/CompletableSource;|-|0|1)",
            require = 0, at = @At(value = "INVOKE", target = "Lcom/ishland/flowsched/scheduler/ItemHolder;getFlags()I"))
    private void legacyconnector$withWhatWasWritten(CallbackInfoReturnable<Object> cir, @Local ChunkAccess chunk) {
        if (chunk instanceof LevelChunk whole && LateWrites.unsaved(whole) && whole.getLevel() instanceof ServerLevel level)
            ((ChunkMapSaveInvoker) level.getChunkSource().chunkMap).legacyconnector$save(LateWrites.toSave(whole));
    }
}
