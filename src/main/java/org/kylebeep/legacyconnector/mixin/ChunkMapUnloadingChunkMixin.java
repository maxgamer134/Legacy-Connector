package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.UnloadingChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A chunk that is written after it was marked as unloaded says so while its data is made: see {@link UnloadingChunk}. */
@Mixin(ChunkMap.class)
public abstract class ChunkMapUnloadingChunkMixin {
    @WrapOperation(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;write(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag legacyconnector$unloading(ServerLevel level, ChunkAccess chunk, Operation<CompoundTag> original) {
        if (!(chunk instanceof LevelChunk going) || going.loaded || going.getBlockEntities().isEmpty()) return original.call(level, chunk);
        return UnloadingChunk.write(level, chunk.getPos().pack(), chunk, new UnloadingChunk.Marks() {
            @Override
            public boolean unsaved() {
                return going.isUnsaved();
            }

            @Override
            public void unsaved(boolean unsaved) {
                org.kylebeep.legacyconnector.core.OldSaving.unsaved(going, unsaved);
            }

            @Override
            public Object tiles() {
                return Map.copyOf(going.getBlockEntities());
            }
        }, () -> original.call(level, chunk));
    }
}
