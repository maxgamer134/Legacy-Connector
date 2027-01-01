package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.kylebeep.legacyconnector.v1_16_5.world.StructureSpacing1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A level's structure state gets the grids its dimension's 1.16 settings gave vanilla structures ({@link StructureSpacing1165}). */
@Mixin(ChunkMap.class)
public abstract class ChunkMapStructureSpacing1165Mixin {
    @Shadow
    @Final
    ServerLevel level;

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;createState(Lnet/minecraft/core/HolderLookup;Lnet/minecraft/world/level/levelgen/RandomState;J)Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;"))
    private ChunkGeneratorStructureState legacyconnector$structureGrids(ChunkGenerator generator, HolderLookup<StructureSet> sets, RandomState random,
            long seed, Operation<ChunkGeneratorStructureState> original) {
        ChunkGeneratorStructureState state = original.call(generator, sets, random, seed);
        StructureSpacing1165.apply(level, generator, state);
        return state;
    }
}
