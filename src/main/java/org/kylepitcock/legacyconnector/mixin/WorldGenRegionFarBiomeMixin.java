package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkDependencies;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * A biome read through the world generation region for a chunk it does not serve. 1.20.1's feature step could read chunks up to 8 away, and features
 * that spread over several chunks (a cave style, a root system) ask the biome at their far sources; 1.21.1's feature step serves only the chunks next to
 * it, and the region throws "Requested chunk unavailable during world generation" for the rest, which fails the whole chunk. A biome there is the
 * generator's biome source's answer (the chunk's biomes are filled from it), so such a read asks the source instead of throwing. The test is the one
 * {@code getChunk} applies (the step's direct dependencies by chessboard distance; {@code hasChunk} covers the whole cache, which is wider); reads the
 * region serves are unchanged.
 */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionFarBiomeMixin implements LevelReader {
    @Shadow @Final private ChunkAccess center;

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        WorldGenRegion self = (WorldGenRegion) (Object) this;
        int chunkX = QuartPos.toSection(quartX), chunkZ = QuartPos.toSection(quartZ);
        int distance = center.getPos().getChessboardDistance(chunkX, chunkZ);
        ChunkDependencies served = self.generatingStep.directDependencies();
        if (distance >= served.size() || !ChunkStatus.BIOMES.isOrBefore(served.get(distance))) return self.getUncachedNoiseBiome(quartX, quartY, quartZ);
        // LevelReader's own body
        ChunkAccess chunk = self.getChunk(chunkX, chunkZ, ChunkStatus.BIOMES, false);
        return chunk != null ? chunk.getNoiseBiome(quartX, quartY, quartZ) : self.getUncachedNoiseBiome(quartX, quartY, quartZ);
    }
}
