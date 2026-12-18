package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkSource;

/** 1.16.5 chunk-source, block, entity and packet calls 1.17+ changed shape (forward stage A1, rows in forward/1.16.5/mc-calls.tsv). */
public final class LevelCalls1165 {
    private LevelCalls1165() {}

    /**
     * 1.16's {@code ChunkSource.isEntityTickingChunk(Entity)}: whether the entity's chunk ticks entities. The server cache asked its chunk holder;
     * 1.17 moved the question to the level ({@link ServerLevel#isPositionEntityTicking}). Any other source (the client's) answered true.
     */
    public static boolean isEntityTickingChunk(ChunkSource source, Entity entity) {
        if (source instanceof ServerChunkCache cache) {
            if (entity.level() instanceof ServerLevel level && level.getChunkSource() == cache) return level.isPositionEntityTicking(entity.blockPosition());
            return cache.isPositionTicking(ChunkPos.asLong(entity.blockPosition()));
        }
        return true;
    }


    /** 1.16's spawn packet answered its yaw as the packed byte angle (0-255 per turn); 1.19 answers degrees. */
    public static int packedYRot(ClientboundAddEntityPacket packet) {
        return Mth.floor(packet.getYRot() * 256.0F / 360.0F);
    }

    /** 1.16's spawn packet answered its pitch as the packed byte angle; 1.19 answers degrees. */
    public static int packedXRot(ClientboundAddEntityPacket packet) {
        return Mth.floor(packet.getXRot() * 256.0F / 360.0F);
    }
}
