package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import org.kylepitcock.legacyconnector.core.worldgen.LegacyFeatureGuard;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * A feature of a hosted legacy mod (its class in that mod's jar) that throws while a chunk generates places nothing there, logged (throttled) and
 * recorded for the mod, instead of crashing the server ("Feature placement"): legacy world generation must never throw. Any other feature is untouched.
 */
@Mixin(ConfiguredFeature.class)
public abstract class LegacyFeatureGuardMixin {
    @Shadow @Final private Feature<?> feature;

    @WrapMethod(method = "place")
    private boolean legacyconnector$guardLegacyFeature(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin,
            Operation<Boolean> original) {
        if (!LegacyFeatureGuard.isLegacy(feature)) return original.call(level, generator, random, origin);
        try {
            return original.call(level, generator, random, origin);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            LegacyFeatureGuard.failed(feature, origin, e);
            return false;
        }
    }
}
