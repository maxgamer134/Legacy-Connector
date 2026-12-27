package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TickingChunks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Block entities ask 1.16.5's {@code isTickingChunk} too (see {@link TickingChunks1165}; block events: {@link ServerLevelScheduledTicks1165Mixin}). Asked where the
 * game asks, for each position: a mod may answer the game's question per chunk without calling {@code shouldTickBlocksAt(BlockPos)}.
 */
@Mixin(Level.class)
public abstract class LevelTickingBlocks1165Mixin {
    @WrapOperation(method = "tickBlockEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;shouldTickBlocksAt(Lnet/minecraft/core/BlockPos;)Z"),
            require = 0)
    private boolean legacyconnector$isTickingChunk(Level level, BlockPos pos, Operation<Boolean> original) {
        return original.call(level, pos) && (!(level instanceof ServerLevel server) || TickingChunks1165.ticks(server, pos));
    }
}
