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

/** In the place of the game's own stage, which needs a level: behind all other heads. */
@Mixin(ChunkStatusTasks.class)
public abstract class GameStageMixin {
    @Inject(order = 100000, method = {"generateStructureReferences", "generateFeatures", "initializeLight"}, at = @At("HEAD"), cancellable = true)
    private static void game$stage(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        Stages.ran();
        cir.setReturnValue(CompletableFuture.completedFuture(chunk));
    }
}
