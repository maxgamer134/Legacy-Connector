package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.mixin.NoiseGeneratorFillAccess;

/** The bare land of a level's own noise, in chunks nobody else sees, and the old code of every version over it. */
public record OldLandMaker(ServerLevel level, NoiseBasedChunkGenerator generator, RandomState random) implements OldLand.Maker {
    /** No buildings yet: the ground is asked for to place them. */
    private static final class Nothing extends StructureManager {
        static final Nothing HERE = new Nothing();

        private Nothing() {
            super(null, null, null);
        }

        @Override
        public List<StructureStart> startsForStructure(ChunkPos pos, Predicate<Structure> which) {
            return List.of();
        }
    }

    /** Gives a new level's random state its old land, where a mod shapes some. */
    public static void attach(ServerLevel level, ChunkGenerator generator, RandomState random) {
        if (!(generator instanceof NoiseBasedChunkGenerator noise) || !LegacyConfig.oldLandAhead() || OldLand.of(level).isEmpty()) return;
        ((OldLand.Keeper) (Object) random).legacyconnector$oldLand(new OldLand.Land(new OldLandMaker(level, noise, random)));
    }

    @Override
    public ChunkAccess bare(int cx, int cz) {
        var chunk = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, level, level.registryAccess().lookupOrThrow(Registries.BIOME), null);
        var noise = generator.generatorSettings().value().noiseSettings().clampToHeightAccessor(chunk.getHeightAccessorForGeneration());
        int cell = noise.getCellHeight(), cells = Math.floorDiv(noise.height(), cell);
        // on this thread: fillFromNoise would hand the work to the generation threads and wait for them, which may all be waiting here
        if (cells > 0) ((NoiseGeneratorFillAccess) (Object) generator).legacyconnector$fill(Blender.empty(), Nothing.HERE, random, chunk, Math.floorDiv(noise.minY(), cell), cells);
        return chunk;
    }

    @Override
    public void shape(ChunkAccess chunk) {
        for (var shaper : OldLand.of(level)) shaper.shape(level, chunk);
    }
}
