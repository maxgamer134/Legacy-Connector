package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.kylebeep.legacyconnector.core.original.PreparedChunks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A chunk the game has nothing of may lie ready in the old folder of its dimension ({@link PreparedChunks}). */
@Mixin(value = ChunkMap.class, priority = 1100)
public abstract class ChunkMapPreparedChunksMixin {
    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    private CompoundTag upgradeChunkTag(CompoundTag tag) {
        throw new AssertionError();
    }

    @ModifyReturnValue(method = "readChunk", at = @At("RETURN"))
    private CompletableFuture<Optional<CompoundTag>> legacyconnector$prepared(CompletableFuture<Optional<CompoundTag>> read, ChunkPos pos) {
        if (!PreparedChunks.has(level.dimension())) return read;
        return read.thenApplyAsync(saved -> PreparedChunks.read(level.dimension(), pos, saved, this::upgradeChunkTag), Util.backgroundExecutor());
    }
}
