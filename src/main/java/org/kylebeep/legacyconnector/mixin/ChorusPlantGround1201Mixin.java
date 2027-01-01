package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ChorusGround1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The chorus plant grows on the blocks a 1.20.1 mod named for it, too ({@link ChorusGround1201}). */
@Mixin(ChorusPlantBlock.class)
public abstract class ChorusPlantGround1201Mixin {
    @WrapOperation(method = {"updateShape", "canSurvive"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean legacyconnector$ownGround(BlockState state, Block asked, Operation<Boolean> is) {
        return is.call(state, asked) || ChorusGround1201.passes(state, asked);
    }

    @WrapOperation(method = "getStateWithConnections", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private static boolean legacyconnector$ownGroundPlaced(BlockState state, Block asked, Operation<Boolean> is) {
        return is.call(state, asked) || ChorusGround1201.passes(state, asked);
    }
}
