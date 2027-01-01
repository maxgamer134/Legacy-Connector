package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import org.kylebeep.legacyconnector.v1_16_5.world.CarvingSeaLevel1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A carving context remembers the sea level of its generator, which 1.16 handed to every carver ({@link CarvingSeaLevel1165}). */
@Mixin(CarvingContext.class)
public abstract class CarvingContextSeaLevel1165Mixin implements CarvingSeaLevel1165 {
    @Unique
    private int legacyconnector$seaLevel;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void legacyconnector$keepSeaLevel(NoiseBasedChunkGenerator generator, RegistryAccess registries, LevelHeightAccessor level, NoiseChunk noise,
            RandomState random, SurfaceRules.RuleSource surface, CallbackInfo ci) {
        legacyconnector$seaLevel = generator == null ? 63 : generator.getSeaLevel();
    }

    @Override
    public int legacyconnector$seaLevel() {
        return legacyconnector$seaLevel;
    }
}
