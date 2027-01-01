package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.kylebeep.legacyconnector.core.original.OriginalKept;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An entity given back to a converted world counts as given when a save with it has been written ({@link OriginalKept}). */
@Mixin(EntityStorage.class)
public abstract class EntityStorageSavedMixin {
    @WrapOperation(method = "storeEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> legacyconnector$givenBack(SimpleRegionStorage storage, ChunkPos pos, CompoundTag saved, Operation<CompletableFuture<Void>> write) {
        return OriginalKept.saving(saved, write.call(storage, pos, saved));
    }
}
