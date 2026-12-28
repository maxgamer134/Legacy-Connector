package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_14_4.client.model.ModelLoaderRegistry1144;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Models that a 1.14.4 mod's {@code ICustomModelLoader} makes: asked before the model's file is read, as Forge 28 did ({@link ModelLoaderRegistry1144}).
 * The first model asked for also tells {@code ModelLoader.instance()} of the new bakery. */
@Mixin(ModelBakery.class)
public abstract class ModelBakeryLoaders1144Mixin {
    @Inject(method = "getModel", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$customLoaders(Identifier location, CallbackInfoReturnable<UnbakedModel> cir) {
        ModelBakery bakery = (ModelBakery) (Object) this;
        ForgeModelBakery.loading(bakery);
        if (bakery.unbakedCache.containsKey(location)) return;
        UnbakedModel model = ModelLoaderRegistry1144.load(bakery, location);
        if (model == null) return;
        bakery.unbakedCache.put(location, model);
        cir.setReturnValue(model);
    }
}
