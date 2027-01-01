package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.SidesAsked1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumSidesAskedMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.pipeline.BlockOcclusionCache", remap = false)
public abstract class EmbeddiumSidesAskedMixin {
    @WrapMethod(method = "shouldDrawSide(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
            remap = false, require = 0)
    private boolean legacyconnector$neighbourAsked(BlockState state, BlockGetter level, BlockPos pos, Direction face, Operation<Boolean> original) {
        Boolean drawn = SidesAsked1122.drawn(state, level, pos, face, pos.relative(face));
        return drawn != null ? drawn : original.call(state, level, pos, face);
    }
}
