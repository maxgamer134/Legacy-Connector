package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.lang.ref.SoftReference;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModelBakeryCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.20.1's bakery kept the block state files in a field ({@code blockStateResources}), which hooks at its first model read (a connected-textures library
 * finds its own entries in them). 1.21.1 only passes them through the constructor: they are kept before the first model, the missing one, is registered,
 * and let go when the models are in use (the manager keeps its bakery). Who asks after that gets them read again.
 */
@Mixin(ModelBakery.class)
public abstract class ModelBakeryBlockStateFiles1201Mixin implements ModelBakeryCompat.BlockStateFiles {
    @Unique
    private Map<Identifier, List<BlockStateModelLoader.LoadedJson>> legacyconnector$blockStateFiles;
    @Unique
    private boolean legacyconnector$blockStateFilesGone;
    @Unique
    private SoftReference<Map<Identifier, List<BlockStateModelLoader.LoadedJson>>> legacyconnector$readAgain;

    @WrapOperation(method = "<init>", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/model/ModelBakery;registerModel(Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/ModelResourceLocation;Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/UnbakedModel;)V"))
    private void legacyconnector$keepBlockStateFiles(ModelBakery bakery, ModelResourceLocation location, UnbakedModel model, Operation<Void> original,
            @Local(argsOnly = true, ordinal = 1) Map<Identifier, List<BlockStateModelLoader.LoadedJson>> files) {
        this.legacyconnector$blockStateFiles = files;
        original.call(bakery, location, model);
    }

    @Override
    public Map<Identifier, List<BlockStateModelLoader.LoadedJson>> legacyconnector$blockStateResources() {
        var files = this.legacyconnector$blockStateFiles;
        if (files != null) return files;
        if (!this.legacyconnector$blockStateFilesGone) return Map.of();
        files = this.legacyconnector$readAgain == null ? null : this.legacyconnector$readAgain.get();
        if (files == null) this.legacyconnector$readAgain = new SoftReference<>(files = ModelBakeryCompat.readBlockStateFiles());
        return files;
    }

    @Override
    public void legacyconnector$letGoOfBlockStateFiles() {
        this.legacyconnector$blockStateFilesGone = this.legacyconnector$blockStateFiles != null;
        this.legacyconnector$blockStateFiles = null;
    }
}
