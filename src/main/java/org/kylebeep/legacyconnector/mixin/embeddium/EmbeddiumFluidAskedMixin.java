package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.kylebeep.legacyconnector.v1_12_2.adapter.SidesAsked1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code LiquidFaceAsked1122Mixin} in Embeddium's fluid renderer, which looks at the neighbour here. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.pipeline.FluidRenderer", remap = false)
public abstract class EmbeddiumFluidAskedMixin {
    @WrapMethod(method = "isSideExposed", remap = false, require = 0)
    private boolean legacyconnector$neighbourOfFluidAsked(BlockAndTintGetter level, int x, int y, int z, Direction face, float height, Operation<Boolean> original) {
        BlockPos pos = new BlockPos(x, y, z);
        Boolean hides = SidesAsked1122.hidesFluid(level, pos, face, level.getBlockState(pos.relative(face)));
        return hides != null ? !hides : original.call(level, x, y, z, face, height);
    }
}
