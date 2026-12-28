package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.kylebeep.legacyconnector.core.original.OriginalChunks;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.spongepowered.asm.mixin.Mixin;

/** Chunks of a world the original game wrote keep their mods' blocks ({@link OriginalChunks}); every other world passes straight through. */
@Mixin(ChunkStorage.class)
public abstract class ChunkStorageOriginalWorldMixin {
    @WrapMethod(method = "upgradeChunkTag")
    private CompoundTag legacyconnector$originalChunk(ResourceKey<Level> dimension, Supplier<SavedDataStorage> storage, CompoundTag chunk,
            Optional<?> generator, Operation<CompoundTag> game) {
        if (OriginalIds.current() == null) return game.call(dimension, storage, chunk, generator);
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        // "Optimize world" upgrades without a server: stacks cannot be hosted there, so such a world is not converted
        if (server == null) throw new IllegalStateException("A world of the original game has to be opened once before it is optimized");
        return OriginalChunks.upgrade(chunk, tag -> game.call(dimension, storage, tag, generator), OriginalChunks.keptDir(dimension), server.registryAccess());
    }
}
