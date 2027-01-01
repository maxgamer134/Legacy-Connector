package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.worldgen.KnownStarts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game calls this for the structure starts it lays out and for those it reads from disk: {@link KnownStarts}. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelKnownStartsMixin {
    @Inject(method = "onStructureStartsAvailable", at = @At("HEAD"))
    private void legacyconnector$knownStarts(ChunkAccess chunk, CallbackInfo ci) {
        KnownStarts.available((ServerLevel) (Object) this, chunk);
    }
}
