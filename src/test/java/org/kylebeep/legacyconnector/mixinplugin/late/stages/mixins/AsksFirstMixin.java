package org.kylebeep.legacyconnector.mixinplugin.late.stages.mixins;

import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyChunkStatus1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The layer's question as it was: with the usual order. */
@Mixin(ChunkStatusTasks.class)
public abstract class AsksFirstMixin {
    @Inject(method = {"generateStructureReferences", "generateFeatures", "initializeLight"}, at = @At("HEAD"), cancellable = true)
    private static void before$stage(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        CompletableFuture<ChunkAccess> done = LegacyChunkStatus1201.begin(step, context, cache, chunk);
        if (done != null) cir.setReturnValue(done);
    }
}
