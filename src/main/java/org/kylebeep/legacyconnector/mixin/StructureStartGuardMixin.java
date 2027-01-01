package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.kylebeep.legacyconnector.core.worldgen.LegacyFeatureGuard;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * A structure start that throws while a chunk is made ends there, and the chunk's other structures, ores and plants still come
 * ({@link LegacyFeatureGuard#placeOne}). {@code /place structure}, which builds in the level itself, tells its failure as before.
 */
@Mixin(StructureStart.class)
public abstract class StructureStartGuardMixin {
    @Shadow @Final private Structure structure;

    @WrapMethod(method = "placeInChunk")
    private void legacyconnector$placeOne(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box,
            ChunkPos chunk, Operation<Void> original) {
        if (level instanceof ServerLevel) {
            original.call(level, structures, generator, random, box, chunk);
            return;
        }
        LegacyFeatureGuard.placeOne("structure", () -> LegacyFeatureGuard.id(level, Registries.STRUCTURE, structure), chunk,
                () -> original.call(level, structures, generator, random, box, chunk));
    }
}
