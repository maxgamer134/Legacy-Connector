package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PACK COMPAT (Sodium 0.8, read in 0.8.15; mod id "sodium"): the hook places of 1.12.2's {@code RenderChunk.rebuildChunk} and of its layers
 * ({@link CoremodSitesR8B1122}) in Sodium's own meshing task, which runs in place of the game's section compiler: each block entity the task asks its slice for,
 * whether anything draws it or not; the layers of the blocks it meshes; and the end of its blocks, right before it lets mods append geometry. What the hooks
 * give goes to the vertex sinks Sodium has for that ({@code runChunkMeshAppenders}), which sort translucent quads too. Free without such a hook; does nothing
 * without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
public abstract class SodiumMeshingHooks1122Mixin {
    /** A task that was cancelled left its section behind in this thread. */
    @Inject(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            at = @At("HEAD"), remap = false, require = 0)
    private void legacyconnector$meshingStarts(CallbackInfoReturnable<?> cir) {
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.compileEnds(false);
    }

    @WrapOperation(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockModelShaper;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/resources/model/BakedModel;", remap = false),
            remap = false, require = 0)
    private BakedModel legacyconnector$blockMeshed(BlockModelShaper models, BlockState state, Operation<BakedModel> original, @Local(ordinal = 0) int x,
            @Local(ordinal = 1) int y, @Local(ordinal = 2) int z) {
        BakedModel model = original.call(models, state);
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.sinkBlock(x, y, z, state, model);
        return model;
    }

    @ModifyExpressionValue(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;", remap = false),
            remap = false, require = 0)
    private FluidState legacyconnector$fluidMeshed(FluidState fluid, @Local(ordinal = 0) int x, @Local(ordinal = 1) int y, @Local(ordinal = 2) int z) {
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.sinkFluid(x, y, z, fluid);
        return fluid;
    }

    @ModifyExpressionValue(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;", remap = false),
            remap = false, require = 0)
    private BlockEntity legacyconnector$blockEntityMeshed(BlockEntity be, @Local(ordinal = 0) int x, @Local(ordinal = 1) int y, @Local(ordinal = 2) int z) {
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.sinkBlockEntity(x, y, z, be);
        return be;
    }

    /** The blocks are done; {@code sinks} is the vertex sink of each layer, positions counted from the section's corner. */
    @ModifyArg(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/services/PlatformLevelRenderHooks;runChunkMeshAppenders(Ljava/util/List;Ljava/util/function/Function;Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;)V", remap = false),
            index = 1, remap = false, require = 0)
    private Function<RenderType, VertexConsumer> legacyconnector$blocksMeshed(Function<RenderType, VertexConsumer> sinks, @Local(ordinal = 0) int x,
            @Local(ordinal = 1) int y, @Local(ordinal = 2) int z) {
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.sinksFilled(x, y, z, sinks);
        return sinks;
    }
}
