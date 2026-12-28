package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Biomes a mod changed through {@code Chunk.getBiomeArray()}: written into the modern chunk at once, sent to the players once a tick. In 1.7.10 the
 * array was a plain field, so a brush that sets column after column cost nothing. A modern biome covers 4x4 columns, and the biomes of a chunk are
 * sent as a whole, after which the client builds 3x3 chunks again: once for every column was far more than the change needs.
 */
public final class ChunkBiomes1710 {
    private ChunkBiomes1710() {}

    private static final PerTick<ServerLevel, LevelChunk> CHANGED = new PerTick<>();
    private static boolean listening;

    /** Gives the cells (z * 4 + x, null = unchanged) their biome over the full height. Does nothing when the chunk has these biomes already. */
    public static void write(ServerLevel level, LevelChunk chunk, Holder<Biome>[] cells) {
        int baseX = QuartPos.fromBlock(chunk.getPos().getMinBlockX()), baseZ = QuartPos.fromBlock(chunk.getPos().getMinBlockZ());
        if (present(cells, QuartPos.fromBlock(chunk.getMinY()), QuartPos.fromBlock((chunk.getMaxY() + 1) - 1),
                (x, y, z) -> chunk.getNoiseBiome(baseX + x, y, baseZ + z))) return;
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            var replaced = cells[(z - baseZ) << 2 | (x - baseX)];
            return replaced != null ? replaced : chunk.getNoiseBiome(x, y, z);
        }, level.getChunkSource().randomState().sampler());
        org.kylebeep.legacyconnector.core.OldSaving.unsaved(chunk, true);
        synchronized (CHANGED) {
            if (!listening) {
                listening = true;
                NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> send());
                NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
                    if (event.getLevel() instanceof ServerLevel gone) CHANGED.drop(gone);
                });
            }
        }
        CHANGED.add(level, chunk);
    }

    private static void send() {
        CHANGED.take().forEach((level, chunks) -> {
            List<ChunkAccess> loaded = new ArrayList<>();
            for (LevelChunk chunk : chunks) {
                if (level.getChunkSource().getChunkNow(chunk.getPos().x(), chunk.getPos().z()) == chunk) loaded.add(chunk);
            }
            if (!loaded.isEmpty()) level.getChunkSource().chunkMap.resendBiomesForChunks(loaded);
        });
    }

    interface Cells<B> {
        B at(int x, int y, int z);
    }

    /** Whether every cell that is to change (z * 4 + x, null = unchanged) holds its value at every height already. */
    static <B> boolean present(B[] cells, int minY, int maxY, Cells<B> now) {
        for (int i = 0; i < 16; i++) {
            if (cells[i] == null) continue;
            for (int y = minY; y <= maxY; y++) {
                if (!cells[i].equals(now.at(i & 3, y, i >> 2))) return false;
            }
        }
        return true;
    }

    /** What changed since it was last taken, each thing once, in the order of its first change. */
    static final class PerTick<L, C> {
        private Map<L, Set<C>> waiting = new WeakHashMap<>();

        synchronized void add(L level, C chunk) {
            waiting.computeIfAbsent(level, k -> new LinkedHashSet<>()).add(chunk);
        }

        synchronized void drop(L level) {
            waiting.remove(level);
        }

        synchronized Map<L, Set<C>> take() {
            if (waiting.isEmpty()) return Map.of();
            Map<L, Set<C>> taken = waiting;
            waiting = new WeakHashMap<>();
            return taken;
        }
    }
}
