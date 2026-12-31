package org.kylebeep.legacyconnector.mixin.compat;

import java.util.concurrent.locks.LockSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PACK COMPAT (Distant Horizons): the thread that hands changed chunks to the builders of the far land only waits while nothing is queued. While chunks are
 * queued and the builders are busy, or the chunks are too fresh, it asks again at once and keeps a processor core busy, for as long as new land is made.
 * After a round in which it handed over nothing it now rests for {@link #legacyconnector$REST}. The order and number of chunks stay the same.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.chunkUpdating.ChunkUpdateQueueManager", remap = false)
public abstract class DistantHorizonsIdleQueueMixin {
    /** Two milliseconds, in nanoseconds: short beside the time a builder needs for the eight chunks each has waiting. */
    @Unique
    private static final long legacyconnector$REST = 2_000_000L;
    /** Whether this round of the queueing thread took a chunk from a queue (that thread only). */
    @Unique
    private boolean legacyconnector$worked;

    @Inject(method = "processQueuedChunkPreUpdate", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/chunk/IChunkWrapper;createDhHeightMaps()V"))
    private void legacyconnector$looksAtOne(CallbackInfo ci) {
        legacyconnector$worked = true;
    }

    @Inject(method = "tryDispatchReadyChunkUpdate", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/util/threading/PriorityTaskPicker$Executor;execute(Ljava/lang/Runnable;)V"))
    private void legacyconnector$handsOverOne(CallbackInfo ci) {
        legacyconnector$worked = true;
    }

    @Inject(method = "runQueueingLoop", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/seibel/distanthorizons/core/api/internal/chunkUpdating/ChunkUpdateQueueManager;processQueue()V"))
    private void legacyconnector$rest(CallbackInfo ci) {
        if (!legacyconnector$worked) LockSupport.parkNanos(legacyconnector$REST);
        legacyconnector$worked = false;
    }
}
