package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_19_2.client.model.UnlistedAssets1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModelBakeryCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blockstates and models a 1.18.2/1.19.2 pack answers by id but does not list are loaded by id, as then ({@link UnlistedAssets1192}). */
@Mixin(ModelManager.class)
public abstract class ModelManagerUnlistedAssetsMixin {
    @ModifyReturnValue(method = "loadBlockModels", at = @At("RETURN"), require = 0)
    private static CompletableFuture<Map<Identifier, BlockModel>> legacyconnector$unlistedModels(
            CompletableFuture<Map<Identifier, BlockModel>> models, ResourceManager resources, Executor executor) {
        return models.thenApply(listed -> UnlistedAssets1192.models(listed, resources));
    }

    @ModifyReturnValue(method = "loadBlockStates", at = @At("RETURN"), require = 0)
    private static CompletableFuture<Map<Identifier, List<BlockStateModelLoader.LoadedJson>>> legacyconnector$unlistedBlockStates(
            CompletableFuture<Map<Identifier, List<BlockStateModelLoader.LoadedJson>>> states, ResourceManager resources, Executor executor) {
        return states.thenApply(listed -> UnlistedAssets1192.blockStates(listed, resources));
    }

    /** The models are in use and the mods told: the block state files the bakery kept for 1.20.1 hooks go. */
    @Inject(method = "apply(Lnet/minecraft/client/resources/model/ModelManager$ReloadState;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$letGoOfBlockStateFiles(CallbackInfo ci) {
        if (((ModelManager) (Object) this).getModelBakery() instanceof ModelBakeryCompat.BlockStateFiles kept) kept.legacyconnector$letGoOfBlockStateFiles();
    }
}
