package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.kylebeep.legacyconnector.v1_16_5.world.GeneratorBridge1165;
import org.kylebeep.legacyconnector.v1_16_5.world.TerrainFunction1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The caves of a 1.16 or 1.17 dimension made from its file (converted noise settings, {@link TerrainFunction1165}) are carved by 1.16's loop and carvers.
 * 1.21.1's noise generator asks its fluid picker what a carved cell holds, so every cave below the dimension's sea level was full of the dimension's
 * fluid; 1.16's caves were dry, with lava below y 11. Every other generator carves as it did.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseCarvers1165Mixin {
    @Shadow
    @Final
    private Holder<NoiseGeneratorSettings> settings;

    @Inject(method = "applyCarvers", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$carversOf1165(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures,
            ChunkAccess chunk, GenerationStep.Carving step, CallbackInfo ci) {
        if (!TerrainFunction1165.isLandOf(settings.value())) return;
        GeneratorBridge1165.defaultCarvers(this, region, seed, random, biomes, structures, chunk, step);
        ci.cancel();
    }
}
