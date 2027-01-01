package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BooleanSupplier;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.UnloadingChunk;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The server thread waits here for a chunk that workers generate. When a legacy mod's code asked for the chunk, the thread holds that mod's lock, and the
 * workers need the lock for the mod's own generation handlers: the wait lends it to them ({@link LegacyModLocks#lending})
 * and ends when the chunk is there and none of them is in the middle of the mod's code.
 */
@Mixin(targets = "net.minecraft.server.level.ServerChunkCache$MainThreadExecutor")
public abstract class ChunkWaitLendsModLocksMixin {
    @WrapMethod(method = "managedBlock")
    private void legacyconnector$lendModLocks(BooleanSupplier done, Operation<Void> original) {
        if (done.getAsBoolean()) original.call(done);
        else if (UnloadingChunk.writing()) UnloadingChunk.asking(false, () -> {
            // others get their turn meanwhile, who did not ask as the tile entity that is being written
            LegacyModLocks.lending(done, original::call);
            return null;
        });
        else LegacyModLocks.lending(done, original::call);
    }
}
