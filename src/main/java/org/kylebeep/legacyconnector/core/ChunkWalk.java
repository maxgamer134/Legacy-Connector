package org.kylebeep.legacyconnector.core;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/** The chunks a level holds in full, for the old games' lists over all of them. On the level's own thread: another one would race their loading. */
public final class ChunkWalk {
    private ChunkWalk() {}

    /** How far around its players the chunks of a client are looked for whose store a mod made. */
    private static final int AROUND = 12;

    public static void forEach(Level level, Consumer<LevelChunk> out) {
        if (level instanceof ServerLevel server) {
            for (ChunkHolder holder : server.getChunkSource().chunkMap.getChunks()) {
                LevelChunk chunk = holder.getTickingChunk();
                if (chunk != null) out.accept(chunk);
            }
            ExtraChunks.forEach(server, out); // chunks kept outside the chunk map (ship plots)
            return;
        }
        if (level.getChunkSource() instanceof FarChunks.Keeper client && client.legacyconnector$forEachChunk(out)) return;
        Set<LevelChunk> around = new LinkedHashSet<>();
        for (Player player : level.players()) {
            ChunkPos center = player.chunkPosition();
            for (int x = center.x - AROUND; x <= center.x + AROUND; x++) {
                for (int z = center.z - AROUND; z <= center.z + AROUND; z++) {
                    LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
                    if (chunk != null) around.add(chunk);
                }
            }
        }
        around.forEach(out);
    }
}
