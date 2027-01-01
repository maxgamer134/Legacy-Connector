package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.kylebeep.legacyconnector.core.worldgen.LegacyFeatureGuard;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A biome's placed feature that throws, in a placement modifier or in a feature {@link LegacyFeatureGuardMixin} charges to nobody, ends there, and the
 * chunk's other features still come ({@link LegacyFeatureGuard#placeOne}).
 */
@Mixin(PlacedFeature.class)
public abstract class PlacedFeatureGuardMixin {
    @WrapMethod(method = "placeWithBiomeCheck")
    private boolean legacyconnector$placeOne(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin, Operation<Boolean> original) {
        boolean[] placed = {false};
        LegacyFeatureGuard.placeOne("feature", () -> LegacyFeatureGuard.id(level, Registries.PLACED_FEATURE, (PlacedFeature) (Object) this),
                new ChunkPos(origin), () -> placed[0] = original.call(level, generator, random, origin));
        return placed[0];
    }
}
