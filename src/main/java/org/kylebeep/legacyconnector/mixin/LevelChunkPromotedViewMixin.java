package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.kylebeep.legacyconnector.core.ChunkViewAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The legacy chunk of a generated chunk goes over to the loaded chunk made out of it: see {@link ChunkViewAnchor}. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkPromotedViewMixin {
    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V",
            at = @At("TAIL"))
    private void legacyconnector$promoted(ServerLevel level, ProtoChunk generated, LevelChunk.PostLoadProcessor postLoad, CallbackInfo ci) {
        ChunkViewAnchor.promoted(generated, (LevelChunk) (Object) this);
    }
}
