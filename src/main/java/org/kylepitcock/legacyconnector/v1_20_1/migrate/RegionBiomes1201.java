package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

/**
 * Biome reads of legacy code on a world generation region. Up to 1.20.1 the region a chunk's features were placed in reached 8 chunks out (blocks were written
 * only near the centre, but anything in that square could be read); 1.21.1's feature step holds only the neighbours, and a read further out throws
 * "Requested chunk unavailable during world generation". Features that look at the biome of a source point in another chunk (Quark's stone clusters) failed
 * the whole chunk's decoration. A legacy {@code getBiomeManager()} / {@code getBiome(pos)} on a region answers inside the region as before, and outside it
 * from the generator's biome source, which is what that chunk gets (the biome, not anything placed later).
 */
public final class RegionBiomes1201 {
    private RegionBiomes1201() {}

    /** {@code LevelReader.getBiomeManager()} (rows in {@code mc-calls.tsv}). */
    public static BiomeManager biomeManager(LevelReader level) {
        BiomeManager manager = level.getBiomeManager();
        if (!(level instanceof WorldGenRegion region)) return manager;
        return manager.withDifferentSource((x, y, z) -> {
            // a chunk the region holds at the biomes status or later answers itself; one held earlier (getChunk would refuse it with a crash report, not
            // something to build per read) or outside the region comes from the biome source
            int cx = QuartPos.toSection(x), cz = QuartPos.toSection(z);
            if (org.kylepitcock.legacyconnector.core.worldgen.RegionChunks.readable(region, cx, cz)) {
                net.minecraft.world.level.chunk.ChunkAccess chunk;
                try {
                    chunk = region.getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.EMPTY, false);
                } catch (RuntimeException refused) {
                    chunk = null;
                }
                if (chunk != null && chunk.getPersistedStatus().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES)) return chunk.getNoiseBiome(x, y, z);
            }
            ServerChunkCache chunks = region.getLevel().getChunkSource();
            return chunks.getGenerator().getBiomeSource().getNoiseBiome(x, y, z, chunks.randomState().sampler());
        });
    }

    /** {@code LevelReader.getBiome(pos)}. */
    public static Holder<Biome> biome(LevelReader level, BlockPos pos) {
        return level instanceof WorldGenRegion ? biomeManager(level).getBiome(pos) : level.getBiome(pos);
    }
}
