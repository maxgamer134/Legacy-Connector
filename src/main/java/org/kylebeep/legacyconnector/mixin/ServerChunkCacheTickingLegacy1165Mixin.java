package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TickingChunks1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** {@code ServerChunkCache.isTickingChunk} up to 1.16.5, put back for mods' injections (priority: before their mixins); see {@link TickingChunks1165}. */
@Mixin(value = ServerChunkCache.class, priority = 100)
public abstract class ServerChunkCacheTickingLegacy1165Mixin implements TickingChunks1165.Source {
    @Shadow
    @Final
    public ServerLevel level;

    @Override
    public boolean isTickingChunk(BlockPos pos) {
        return this.level.shouldTickBlocksAt(ChunkPos.pack(pos));
    }
}
