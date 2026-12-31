package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.SidesAsked1122;
import org.spongepowered.asm.mixin.Mixin;

/** A 1.12.2 block that decides which faces of its neighbours are hidden is asked for them ({@link SidesAsked1122}). */
@Mixin(Block.class)
public abstract class BlockFaceAsked1122Mixin {
    @WrapMethod(method = "shouldRenderFace", require = 0)
    private static boolean legacyconnector$neighbourAsked(BlockState state, BlockGetter level, BlockPos pos, Direction face, BlockPos neighbour,
            Operation<Boolean> original) {
        Boolean drawn = SidesAsked1122.drawn(state, level, pos, face, neighbour);
        return drawn != null ? drawn : original.call(state, level, pos, face, neighbour);
    }
}
