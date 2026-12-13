package org.kylepitcock.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ryanhcode.sable.sublevel.storage.holding.GlobalSavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunk;
import dev.ryanhcode.sable.sublevel.storage.region.SubLevelRegionFile;
import dev.ryanhcode.sable.sublevel.storage.region.SubLevelStorageFile;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * MOD-SPECIFIC (pack fix, Sable with fuck-sable): fuck-sable runs Sable's sub-level saves on its own I/O thread, but it synchronizes
 * only three map calls in {@code getRegionStorageFile}. {@code getRegionFile} reorders the region cache (a linked map) on every lookup
 * with no lock, so saves on the I/O thread and loads, flushes and prunes on the server thread changed it at the same time. Its links
 * broke and {@code pruneCache} looped forever in the next save (the game hung after assembling a ship: "A single server tick has taken
 * 40001 ms", server thread in SubLevelStorage.pruneCache). Locking only pruneCache and flush on the map (the first version of this fix)
 * could not help: nothing else took that lock.
 *
 * <p>Every entry point of the storage now holds the storage object's own lock, so one thread at a time is inside it: the I/O thread's
 * saves still run off the server thread, and the server waits at most for the save in progress. The lock is reentrant (the public
 * methods call the private cache lookups) and is always taken before fuck-sable's map locks, so the order cannot deadlock. Without
 * fuck-sable everything runs on the server thread and the lock is uncontended.
 */
@Pseudo
@Mixin(targets = "dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelStorage", remap = false)
public abstract class SableRegionCacheLockMixin {
    @WrapMethod(method = {"pruneCache()V", "flush()V", "close()V"}, require = 0)
    private void legacyconnector$lockStorage(Operation<Void> original) {
        synchronized (this) {
            original.call();
        }
    }

    @WrapMethod(method = "getRegionFile(Lnet/minecraft/world/level/ChunkPos;)Ldev/ryanhcode/sable/sublevel/storage/region/SubLevelRegionFile;", require = 0)
    private SubLevelRegionFile legacyconnector$lockRegionFile(ChunkPos pos, Operation<SubLevelRegionFile> original) {
        synchronized (this) {
            return original.call(pos);
        }
    }

    @WrapMethod(method = "getRegionStorageFile(Lnet/minecraft/world/level/ChunkPos;I)Ldev/ryanhcode/sable/sublevel/storage/region/SubLevelStorageFile;", require = 0)
    private SubLevelStorageFile legacyconnector$lockStorageFile(ChunkPos pos, int index, Operation<SubLevelStorageFile> original) {
        synchronized (this) {
            return original.call(pos, index);
        }
    }

    @WrapMethod(method = "attemptLoadHoldingChunk(Lnet/minecraft/world/level/ChunkPos;)Ldev/ryanhcode/sable/sublevel/storage/holding/SubLevelHoldingChunk;", require = 0)
    private SubLevelHoldingChunk legacyconnector$lockLoadHolding(ChunkPos pos, Operation<SubLevelHoldingChunk> original) {
        synchronized (this) {
            return original.call(pos);
        }
    }

    @WrapMethod(method = "attemptSaveHoldingChunk(Lnet/minecraft/world/level/ChunkPos;Ldev/ryanhcode/sable/sublevel/storage/holding/SubLevelHoldingChunk;)V", require = 0)
    private void legacyconnector$lockSaveHolding(ChunkPos pos, SubLevelHoldingChunk chunk, Operation<Void> original) {
        synchronized (this) {
            original.call(pos, chunk);
        }
    }

    @WrapMethod(method = "attemptRemoveHoldingChunk(Lnet/minecraft/world/level/ChunkPos;)V", require = 0)
    private void legacyconnector$lockRemoveHolding(ChunkPos pos, Operation<Void> original) {
        synchronized (this) {
            original.call(pos);
        }
    }

    @WrapMethod(method = "attemptLoadSubLevel(Lnet/minecraft/world/level/ChunkPos;Ldev/ryanhcode/sable/sublevel/storage/holding/SavedSubLevelPointer;)Ldev/ryanhcode/sable/sublevel/storage/serialization/SubLevelData;", require = 0)
    private SubLevelData legacyconnector$lockLoadSubLevel(ChunkPos pos, SavedSubLevelPointer pointer, Operation<SubLevelData> original) {
        synchronized (this) {
            return original.call(pos, pointer);
        }
    }

    @WrapMethod(method = "attemptSaveSubLevel(Lnet/minecraft/world/level/ChunkPos;Ldev/ryanhcode/sable/sublevel/storage/serialization/SubLevelData;)Ldev/ryanhcode/sable/sublevel/storage/holding/GlobalSavedSubLevelPointer;", require = 0)
    private GlobalSavedSubLevelPointer legacyconnector$lockSaveSubLevelAt(ChunkPos pos, SubLevelData data, Operation<GlobalSavedSubLevelPointer> original) {
        synchronized (this) {
            return original.call(pos, data);
        }
    }

    @WrapMethod(method = "attemptSaveSubLevel(Ldev/ryanhcode/sable/sublevel/storage/holding/GlobalSavedSubLevelPointer;Ldev/ryanhcode/sable/sublevel/storage/serialization/SubLevelData;)V", require = 0)
    private void legacyconnector$lockSaveSubLevel(GlobalSavedSubLevelPointer pointer, SubLevelData data, Operation<Void> original) {
        synchronized (this) {
            original.call(pointer, data);
        }
    }
}
