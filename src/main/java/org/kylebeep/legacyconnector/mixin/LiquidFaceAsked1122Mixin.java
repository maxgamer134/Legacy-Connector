package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.SidesAsked1122;
import org.spongepowered.asm.mixin.Mixin;

/** A 1.12.2 block that decides which faces of its neighbours are hidden is asked for the sides and the bottom of a fluid too ({@link SidesAsked1122}). */
@Mixin(LiquidBlockRenderer.class)
public abstract class LiquidFaceAsked1122Mixin {
    @WrapMethod(method = "isFaceOccludedByNeighbor", require = 0)
    private static boolean legacyconnector$neighbourOfFluidAsked(BlockGetter level, BlockPos pos, Direction face, float height, BlockState neighbour,
            Operation<Boolean> original) {
        Boolean hides = SidesAsked1122.hidesFluid(level, pos, face, neighbour);
        return hides != null ? hides : original.call(level, pos, face, height, neighbour);
    }
}
