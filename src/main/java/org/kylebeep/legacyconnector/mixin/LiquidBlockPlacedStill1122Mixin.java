package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_12_2.bridge.MovingLiquids1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Still water or lava a 1.12.2 mod places waits for a neighbour to change before it flows ({@link MovingLiquids1122#settled}). */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockPlacedStill1122Mixin {
    @WrapWithCondition(method = "onPlace", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/Fluid;I)V"), require = 0)
    private boolean legacyconnector$staysStill(Level level, BlockPos pos, Fluid fluid, int delay) {
        return !MovingLiquids1122.settled(pos);
    }
}
