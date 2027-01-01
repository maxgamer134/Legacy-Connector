package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.UnfinishedChunks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PACK COMPAT (C2ME 0.3.0 and 0.4.0, whose lambdas have other numbers): its chunk system (on by default) lets go of a chunk by itself, past the step
 * {@code ChunkMapUnfinishedUnloadMixin} listens in. This is the way without its asynchronous saving, behind its unload event and before the save.
 */
@Pseudo
@Mixin(targets = "com.ishland.c2me.rewrites.chunksystem.common.statuses.ReadFromDisk", remap = false)
public abstract class C2meUnfinishedUnloadMixin {
    @Inject(method = "@legacyconnector:lambda(lambda$downgradeFromThis$0|(Lcom/ishland/c2me/rewrites/chunksystem/common/ChunkLoadingContext;)Lio/reactivex/rxjava3/core/CompletableSource;|-|0|1)",
            require = 0, at = @At(value = "INVOKE", target = "Lcom/ishland/flowsched/scheduler/ItemHolder;getFlags()I"))
    private void legacyconnector$left(CallbackInfoReturnable<Object> cir, @Local ChunkAccess chunk) {
        UnfinishedChunks.left(chunk);
    }
}
