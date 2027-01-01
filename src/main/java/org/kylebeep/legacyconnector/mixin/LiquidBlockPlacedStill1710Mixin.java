package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_7_10.bridge.StillLiquids1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Still water or lava a 1.7.10 mod places waits for a neighbour to change before it flows ({@link StillLiquids1710#settled}). */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockPlacedStill1710Mixin {
    @WrapWithCondition(method = "onPlace", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/Fluid;I)V"), require = 0)
    private boolean legacyconnector$staysStill1710(Level level, BlockPos pos, Fluid fluid, int delay) {
        return !StillLiquids1710.settled(pos);
    }
}
