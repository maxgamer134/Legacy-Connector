package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumReplacedMesherMixin} for Embeddium. It asks the model for its layers before the
 * block renderer gets it, so the model is replaced ahead of that: where the chunk task asks for the model's data the block and its place are known, and the
 * next step, which takes a model out of its wrapper, gets the new one.
 */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
public abstract class EmbeddiumReplacedMesherMixin {
    private static final String EXECUTE = "execute(Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildContext;Lorg/embeddedt/embeddium/impl/util/task/CancellationToken;)"
            + "Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildOutput;";

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/client/resources/model/BakedModel;getModelData(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/neoforged/neoforge/client/model/data/ModelData;)Lnet/neoforged/neoforge/client/model/data/ModelData;"),
            remap = false, require = 0)
    private ModelData legacyconnector$askReplaced(BakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data, Operation<ModelData> original,
            @Share("legacyconnector$drawn") LocalRef<BakedModel> drawn) {
        drawn.set(MeshReplaced1122.active() ? MeshReplaced1122.of(model, level, pos, state) : model);
        return original.call(model, level, pos, state, data);
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/embeddedt/embeddium/impl/model/UnwrappableBakedModel;unwrapIfPossible(Lnet/minecraft/client/resources/model/BakedModel;"
                    + "Lnet/minecraft/util/RandomSource;)Lnet/minecraft/client/resources/model/BakedModel;"), remap = false, require = 0)
    private BakedModel legacyconnector$replacedMesher(BakedModel model, RandomSource random, Operation<BakedModel> original,
            @Share("legacyconnector$drawn") LocalRef<BakedModel> drawn) {
        BakedModel now = drawn.get();
        return original.call(now != null ? now : model, random);
    }
}
