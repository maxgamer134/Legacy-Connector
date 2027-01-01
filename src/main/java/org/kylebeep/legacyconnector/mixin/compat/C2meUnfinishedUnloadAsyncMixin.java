package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.UnfinishedChunks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PACK COMPAT (C2ME 0.3.0 and 0.4.0, whose lambdas have other numbers): like {@link C2meUnfinishedUnloadMixin} for its asynchronous saving. There a
 * chunk that is wanted again during the save stays, so C2ME posts the unload event of a finished one after the save; an unfinished one follows it.
 */
@Pseudo
@Mixin(targets = "com.ishland.c2me.rewrites.chunksystem.common.statuses.ReadFromDiskAsync", remap = false)
public abstract class C2meUnfinishedUnloadAsyncMixin {
    @Inject(method = "@legacyconnector:lambda(lambda$downgradeFromThis$0|(Lcom/ishland/c2me/rewrites/chunksystem/common/ChunkLoadingContext;Ljava/util/concurrent/atomic/AtomicBoolean;)Lio/reactivex/rxjava3/core/CompletableSource;|-|0|1)",
            require = 0, at = @At(value = "INVOKE", target = "Lcom/ishland/flowsched/scheduler/ItemHolder;getFlags()I"))
    private void legacyconnector$beforeSave(CallbackInfoReturnable<Object> cir, @Local ChunkAccess chunk) {
        UnfinishedChunks.beforeSave(chunk);
    }

    @Inject(method = "@legacyconnector:lambda(lambda$downgradeFromThis$1|(Lcom/ishland/c2me/rewrites/chunksystem/common/ChunkLoadingContext;Ljava/util/concurrent/atomic/AtomicBoolean;Lcom/ishland/flowsched/scheduler/Cancellable;)V|-|0|1)",
            require = 0, at = @At(value = "INVOKE",
            target = "Lcom/ishland/c2me/base/mixin/access/IThreadedAnvilChunkStorage;getLightingProvider()Lnet/minecraft/server/level/ThreadedLevelLightEngine;", ordinal = 0))
    private void legacyconnector$left(CallbackInfo ci, @Local ChunkAccess chunk) {
        UnfinishedChunks.left(chunk);
    }
}
