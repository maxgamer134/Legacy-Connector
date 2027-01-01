package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.compat.ChunkMeshRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium culls block faces in its own occlusion cache
 * ({@code BlockOcclusionCache.shouldDrawSide}), not through {@code Block.shouldRenderFace}. Its answer is passed through 1.7.10 coremods' hooks on
 * Block.shouldSideBeRendered here as {@code BlockFaceCoremodHookMixin} does for vanilla meshing. Not applied without such hooks ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}) or without Sodium.
 * Wraps the whole method, as there: a culling mod may add its own return to it.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache", remap = false)
public abstract class SodiumOcclusionSideMixin {
    @WrapMethod(method = "shouldDrawSide(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
            remap = false, require = 0)
    private boolean legacyconnector$coremodSideRenderedSodium(BlockState state, BlockGetter level, BlockPos pos, Direction face,
            Operation<Boolean> original) {
        return ChunkMeshRules.side(original.call(state, level, pos, face), state, level, pos, face);
    }
}
