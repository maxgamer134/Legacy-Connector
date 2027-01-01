package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TickingChunks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Block entities and block events ask 1.16.5's {@code isTickingChunk} too (see {@link TickingChunks1165}). */
@Mixin(Level.class)
public abstract class LevelTickingBlocks1165Mixin {
    @ModifyReturnValue(method = "shouldTickBlocksAt(Lnet/minecraft/core/BlockPos;)Z", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$isTickingChunk(boolean ticks, BlockPos pos) {
        return ticks && (!((Object) this instanceof ServerLevel level) || TickingChunks1165.ticks(level, pos));
    }
}
