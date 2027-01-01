package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.LateWrites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A chunk that was only read and that an old mod's tick wrote to is saved when the game lets go of it ({@link LateWrites#toSave}). */
@Mixin(ChunkMap.class)
public abstract class ChunkMapLateWritesMixin {
    @ModifyVariable(method = "save", at = @At("HEAD"), argsOnly = true, require = 0)
    private ChunkAccess legacyconnector$withWhatWasWritten(ChunkAccess chunk) {
        return LateWrites.toSave(chunk);
    }
}
