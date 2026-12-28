package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_16_5.client.DispatcherFluids1165;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Marks Minecraft's own {@code renderLiquid} body on this thread: the client fluid hook it asks first ({@code IClientFluidTypeExtensions.renderFluid})
 * is then the game's draw, not another mesher's ({@link DispatcherFluids1165}).
 */
@Mixin(BlockRenderDispatcher.class)
public abstract class BlockRenderDispatcherLiquidMixin {
    @WrapMethod(method = "renderLiquid", require = 0)
    private void legacyconnector$minecraftsLiquid(BlockPos pos, BlockAndTintGetter level, VertexConsumer consumer, BlockState state, FluidState fluid,
            Operation<Void> original) {
        DispatcherFluids1165.enterMinecrafts();
        try {
            original.call(pos, level, consumer, state, fluid);
        } finally {
            DispatcherFluids1165.exitMinecrafts();
        }
    }
}
