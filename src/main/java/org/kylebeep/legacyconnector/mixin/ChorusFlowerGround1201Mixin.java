package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ChorusGround1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The chorus flower grows on the blocks a 1.20.1 mod named for it, too ({@link ChorusGround1201}). */
@Mixin(ChorusFlowerBlock.class)
public abstract class ChorusFlowerGround1201Mixin {
    @WrapOperation(method = {"randomTick", "canSurvive"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean legacyconnector$ownGround(BlockState state, Block asked, Operation<Boolean> is) {
        return is.call(state, asked) || ChorusGround1201.passes(state, asked);
    }
}
