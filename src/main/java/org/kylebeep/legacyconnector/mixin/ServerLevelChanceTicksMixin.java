package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ChanceTicks1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With a chunk's random ticks come those the game's buttons, plates and torches had up to 1.7.10, where an old mod put one down ({@link ChanceTicks1710}). */
@Mixin(ServerLevel.class)
public abstract class ServerLevelChanceTicksMixin {
    @Inject(method = "tickChunk", at = @At("TAIL"))
    private void legacyconnector$chanceTicks(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        ChanceTicks1710.chunk((ServerLevel) (Object) this, chunk, randomTickSpeed);
    }
}
