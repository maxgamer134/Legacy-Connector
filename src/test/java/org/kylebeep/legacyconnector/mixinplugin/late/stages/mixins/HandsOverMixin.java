package org.kylebeep.legacyconnector.mixinplugin.late.stages.mixins;

import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.kylebeep.legacyconnector.mixinplugin.late.stages.Stages;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mod that hands stages to other threads from their heads and calls the method again there. */
@Mixin(value = ChunkStatusTasks.class, priority = 5000)
public abstract class HandsOverMixin {
    @Inject(method = {"generateStructureReferences", "generateFeatures", "initializeLight"}, at = @At("HEAD"), cancellable = true)
    private static void other$hand(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        CompletableFuture<ChunkAccess> taken = Stages.hand(() -> step.task().doWork(context, step, cache, chunk));
        if (taken != null) cir.setReturnValue(taken);
    }
}
