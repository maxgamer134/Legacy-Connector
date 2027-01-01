package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.core.ServerWork;
import org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorSteps;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyChunkStatus1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Each generator call of chunk generation through {@link LegacyGeneratorSteps}: a hosted legacy mod's generator, or its code, that throws in a step
 * ends that step with what it produced, instead of leaving the chunk unfinished (the server would wait for it for ever).
 * No handler here takes a {@code @Local}: a mod that runs a step on another thread carries the call there with its handlers, and by then MixinExtras has
 * closed the variables of the method ("Use of a disposed LocalRef").
 */
@Mixin(ChunkStatusTasks.class)
public abstract class ChunkStatusTasksLegacyGuardMixin {
    @WrapOperation(method = "generateStructureStarts", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;createStructures(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;)V"))
    private static void legacyconnector$structureStarts(ChunkGenerator generator, RegistryAccess registries, ChunkGeneratorStructureState state,
            StructureManager structures, ChunkAccess chunk, StructureTemplateManager templates, Operation<Void> original) {
        LegacyGeneratorSteps.run(generator, "createStructures", () -> original.call(generator, registries, state, structures, chunk, templates));
    }

    @WrapOperation(method = "generateStructureReferences", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;createReferences(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;)V"))
    private static void legacyconnector$structureReferences(ChunkGenerator generator, WorldGenLevel level, StructureManager structures, ChunkAccess chunk,
            Operation<Void> original) {
        LegacyGeneratorSteps.run(generator, "createReferences", () -> original.call(generator, level, structures, chunk));
    }

    @WrapOperation(method = "generateBiomes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;createBiomes(Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<ChunkAccess> legacyconnector$biomes(ChunkGenerator generator, RandomState random, Blender blender,
            StructureManager structures, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        return LegacyGeneratorSteps.future(generator, "createBiomes", chunk, () -> original.call(generator, random, blender, structures, chunk));
    }

    @WrapOperation(method = "generateNoise", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;fillFromNoise(Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<ChunkAccess> legacyconnector$noise(ChunkGenerator generator, Blender blender, RandomState random,
            StructureManager structures, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        // a 1.16 mod's writes into this chunk before its terrain was there go in now, where the terrain left air (ChunkWrites1165)
        return LegacyGeneratorSteps.future(generator, "fillFromNoise", chunk, () -> original.call(generator, blender, random, structures, chunk))
                .thenApply(filled -> {
                    org.kylebeep.legacyconnector.v1_16_5.migrate.ChunkWrites1165.terrainFilled(filled);
                    return filled;
                });
    }

    @WrapOperation(method = "generateSurface", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;buildSurface(Lnet/minecraft/server/level/WorldGenRegion;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;)V"))
    private static void legacyconnector$surface(ChunkGenerator generator, WorldGenRegion region, StructureManager structures, RandomState random,
            ChunkAccess chunk, Operation<Void> original) {
        LegacyChunkStatus1201.during(region, chunk,
                () -> LegacyGeneratorSteps.run(generator, "buildSurface", () -> original.call(generator, region, structures, random, chunk)));
    }

    @WrapOperation(method = "generateCarvers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;applyCarvers(Lnet/minecraft/server/level/WorldGenRegion;JLnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/biome/BiomeManager;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/GenerationStep$Carving;)V"))
    private static void legacyconnector$carvers(ChunkGenerator generator, WorldGenRegion region, long seed, RandomState random, BiomeManager biomes,
            StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step, Operation<Void> original) {
        // 1.13.2's carvers work on the world: the step's region
        LegacyChunkStatus1201.during(region, chunk,
                () -> LegacyGeneratorSteps.run(generator, "applyCarvers", () -> org.kylebeep.legacyconnector.v1_13_2.world.Carvers1132.during(region,
                        () -> original.call(generator, region, seed, random, biomes, structures, chunk, step))));
    }

    @WrapOperation(method = "generateFeatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V"))
    private static void legacyconnector$features(ChunkGenerator generator, WorldGenLevel level, ChunkAccess chunk, StructureManager structures,
            Operation<Void> original) {
        // the legacy generators of a chunk come once the features of all chunks they build in are placed (LatePopulation)
        ServerWork.step(() -> {
            org.kylebeep.legacyconnector.core.worldgen.LatePopulation.step(generator, level, chunk,
                    () -> LegacyGeneratorSteps.run(generator, "applyBiomeDecoration", () -> original.call(generator, level, chunk, structures)));
            return null;
        });
    }

    @WrapOperation(method = "generateSpawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;spawnOriginalMobs(Lnet/minecraft/server/level/WorldGenRegion;)V"))
    private static void legacyconnector$spawn(ChunkGenerator generator, WorldGenRegion region, Operation<Void> original) {
        if (org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.take(region.getChunk(region.getCenter().x, region.getCenter().z))) return;
        LegacyGeneratorSteps.run(generator, "spawnOriginalMobs", () -> original.call(generator, region));
    }
}
