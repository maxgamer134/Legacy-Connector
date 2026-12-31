package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FireBlock;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAnswers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Fire stays on a 1.20.1 mod's block that lava can light ({@link OldAnswers1201#burnsLikeLava}). */
@Mixin(FireBlock.class)
public abstract class FireCatches1201Mixin {
    @ModifyReturnValue(method = "canCatchFire", at = @At("RETURN"))
    private boolean legacyconnector$litByLava(boolean flammable, BlockGetter level, BlockPos pos, Direction face) {
        return flammable || OldAnswers1201.burnsLikeLava(level.getBlockState(pos));
    }
}
