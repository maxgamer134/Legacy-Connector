package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.UnfinishedChunks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game lets go of an unfinished chunk and tells nobody; where it posts the unload event of a finished one, before the save, this says so ({@link UnfinishedChunks#left}). */
@Mixin(ChunkMap.class)
public abstract class ChunkMapUnfinishedUnloadMixin {
    @WrapOperation(method = "lambda$scheduleUnload$12", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z"))
    private boolean legacyconnector$leftUnfinished(ChunkMap map, ChunkAccess chunk, Operation<Boolean> original) {
        UnfinishedChunks.left(chunk);
        return original.call(map, chunk);
    }
}
