package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.NeighbourUpdates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A plant that an old mod's write left without ground looks for it at its scheduled tick ({@link NeighbourUpdates#checkLater}). */
@Mixin(BlockBehaviour.class)
public abstract class PlantCheckTickMixin {
    @Inject(method = "tick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V", at = @At("HEAD"))
    private void legacyconnector$looksForGround(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        NeighbourUpdates.ticked(state, level, pos);
    }
}
