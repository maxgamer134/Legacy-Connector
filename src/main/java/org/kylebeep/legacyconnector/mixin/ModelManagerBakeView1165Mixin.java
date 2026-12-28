package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import org.kylebeep.legacyconnector.v1_16_5.client.model.BakeView1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 36 posted {@code ModelBakeEvent} after the model manager took the new baked models and missing model, so a handler asking the manager (or the
 * block dispatcher, whose state cache falls back to the missing model) got a model; NeoForge posts {@code ModifyBakingResult} before, and on the first
 * load the manager answers null (a handler reading a block model's particle sprite there threw). While the event runs on the baking thread, the
 * answers that would be null come from the bake ({@link BakeView1165}); answers the manager has stay as they are.
 */
@Mixin(ModelManager.class)
public abstract class ModelManagerBakeView1165Mixin {
    @WrapOperation(method = "loadModels", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/ClientHooks;onModifyBakingResult(Ljava/util/Map;Ljava/util/Map;Lnet/minecraft/client/resources/model/ModelBakery;)V"), require = 0)
    private void legacyconnector$bakeView(Map<ModelResourceLocation, BakedModel> models, Map<?, ?> atlases, ModelBakery bakery, Operation<Void> original) {
        BakeView1165.during(models, () -> original.call(models, atlases, bakery));
    }

    @ModifyReturnValue(method = "getMissingModel", at = @At("RETURN"), require = 0)
    private BakedModel legacyconnector$bakingMissing(BakedModel missing) {
        return missing != null ? missing : BakeView1165.missing();
    }

    @ModifyReturnValue(method = "getModel", at = @At("RETURN"), require = 0)
    private BakedModel legacyconnector$bakingModel(BakedModel model, ModelResourceLocation location) {
        return model != null ? model : BakeView1165.model(location);
    }
}
