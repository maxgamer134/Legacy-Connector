package org.kylebeep.legacyconnector.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.ChunkBeingRead;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The mods hear of a chunk's saved data before its block entities are in the world, and on the server's thread ({@link ChunkBeingRead}). */
@Mixin(LevelChunk.class)
public abstract class ChunkBeingReadMixin implements ChunkBeingRead.Untold {
    @Unique
    private volatile List<Runnable> legacyconnector$untold;

    @Override
    public void legacyconnector$tellLater(Runnable mods) {
        synchronized (this) {
            List<Runnable> all = legacyconnector$untold == null ? new ArrayList<>() : legacyconnector$untold;
            all.add(mods);
            legacyconnector$untold = all;
        }
    }

    @Inject(method = "runPostLoad", at = @At("HEAD"))
    private void legacyconnector$tellFirst(CallbackInfo ci) {
        if (legacyconnector$untold == null) return;
        List<Runnable> all;
        synchronized (this) {
            all = legacyconnector$untold;
            legacyconnector$untold = null; // a mod that looks at the tile entities comes here again
        }
        if (all != null) for (Runnable mods : all) ChunkBeingRead.during((LevelChunk) (Object) this, mods);
    }
}
