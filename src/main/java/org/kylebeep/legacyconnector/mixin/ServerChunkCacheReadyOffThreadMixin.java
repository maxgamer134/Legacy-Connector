package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.ServerWork;
import org.kylebeep.legacyconnector.core.StoppedWorldLand;
import org.kylebeep.legacyconnector.core.worldgen.GenerationChunkWait;
import org.kylebeep.legacyconnector.core.worldgen.WaitingBlockReach;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A block, height or shape read of a server level from another thread asks the server thread for the chunk and waits for the answer, even when the chunk is
 * loaded. Legacy mods read their world from threads of their own (nothing waited in 1.7.10 or 1.12.2) and wait for those threads on the server thread:
 * Mystcraft's save waits until its chunk profiler thread has emptied its queue, so both waited for each other for good (#308). A chunk that is fully loaded
 * is handed out at once, the same chunk the server thread would answer with; any other request goes on as before, only that a legacy generator does not
 * wait for ever ({@link GenerationChunkWait}). Of a world whose server has stopped nobody answers, and its land is empty ({@link StoppedWorldLand}). On the
 * server thread itself only a block that is being placed and asks for a missing chunk is noted ({@link WaitingBlockReach}).
 */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheReadyOffThreadMixin {
    @Shadow
    @Final
    public ServerLevel level;

    @Shadow
    @Final
    Thread mainThread;

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"),
            cancellable = true, require = 0)
    private void legacyconnector$readyWithoutWaiting(int x, int z, ChunkStatus status, boolean load, CallbackInfoReturnable<ChunkAccess> cir) {
        if (status != ChunkStatus.FULL) {
            if (StoppedWorldLand.nobodyAnswers(this.mainThread)) cir.setReturnValue(StoppedWorldLand.at(level, x, z, load));
            return;
        }
        var cache = (ServerChunkCache) (Object) this;
        if (Thread.currentThread() == this.mainThread) {
            var land = load ? org.kylebeep.legacyconnector.core.ArrivingChunks.instead(level, x, z) : null;
            if (land != null) {
                cir.setReturnValue(land);
                return;
            }
            if (load && WaitingBlockReach.active(level) && cache.getChunkNow(x, z) == null) WaitingBlockReach.missing(level, x, z);
            return;
        }
        var holder = cache.getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
        if (holder != null && holder.getChunkIfPresent(ChunkStatus.FULL) instanceof LevelChunk chunk) cir.setReturnValue(chunk);
        else if (StoppedWorldLand.nobodyAnswers(this.mainThread)) cir.setReturnValue(StoppedWorldLand.at(level, x, z, load));
        else if (ServerWork.active() || LegacyModLocks.holdsAny()) {
            cir.setReturnValue(GenerationChunkWait.await(cache.getChunkFuture(x, z, status, load), x, z, load));
        }
    }
}
