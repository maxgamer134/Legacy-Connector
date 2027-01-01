package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No mob spawned in a block of a liquid material ({@code SpawnerAnimals.canCreatureTypeSpawnAtLocation}); a 1.7.10 mod's holds no fluid of the game, which
 * today's rule asks for.
 */
@Mixin(NaturalSpawner.class)
public abstract class SpawnInOldLiquidMixin {
    @ModifyReturnValue(method = "isValidEmptySpawnBlock", at = @At("RETURN"))
    private static boolean legacyconnector$noLiquid(boolean ok, BlockGetter level, BlockPos pos, BlockState state, FluidState fluid, EntityType<?> type) {
        return ok && !LegacyBlockAdapter.liquid(state);
    }
}
