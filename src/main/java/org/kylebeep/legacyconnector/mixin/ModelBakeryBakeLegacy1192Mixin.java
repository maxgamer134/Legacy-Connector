package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.apache.commons.lang3.tuple.Triple;
import org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192;
import org.kylebeep.legacyconnector.v1_19_2.client.model.LegacyBake1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code ModelBakery.bake(location, state, sprites)} of 1.18.2 and 1.19.2, through which every model was baked: 1.21.1 bakes a top-level model without its
 * location, and a nested one in the baker. The old method is back and runs only when a legacy mixin hooks it; a hook of 1.20.1's baker gets the top-level
 * models again as well. The body is 1.19.2's; "bake called too early" is said by {@link Bakery1192#baker()}.
 * The old body's calls of {@code generateBlockModel} and {@code UnbakedModel.bake} are made inside {@code bakeUncached}: hooks at them do not come here.
 */
@Mixin(value = ModelBakery.class, priority = 100)
public abstract class ModelBakeryBakeLegacy1192Mixin implements LegacyBake1192 {
    /** Raw: the old key is a Triple, and a legacy hook puts its own models under one. */
    @SuppressWarnings("rawtypes")
    @Shadow
    @Final
    Map bakedCache;

    @Shadow
    abstract UnbakedModel getModel(Identifier location);

    @SuppressWarnings("unchecked")
    @Override
    public BakedModel bake(Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
        Triple<?, ?, ?> key = Triple.of(location, state.getRotation(), state.isUvLocked());
        if (this.bakedCache.containsKey(key)) return (BakedModel) this.bakedCache.get(key);
        ModelBaker baker = Bakery1192.baker((ModelBakery) (Object) this);
        UnbakedModel model = this.getModel(location);
        // a generated item model was never cached
        if (model instanceof BlockModel block && block.getRootModel() == ModelBakery.GENERATION_MARKER) return baker.bakeUncached(model, state, sprites);
        BakedModel baked = baker.bakeUncached(model, state, sprites);
        this.bakedCache.put(key, baked);
        return baked;
    }

    /** Up to 1.20.1 the bakery's one cache answered a model location with its top-level model. */
    @Inject(method = "getModel", at = @At("HEAD"), cancellable = true, require = 0)
    private void lc$topLevel(Identifier location, CallbackInfoReturnable<UnbakedModel> cir) {
        if (!(location instanceof LegacyModelResourceLocation legacy)) return;
        UnbakedModel top = ModelLocationCompat.topLevelModel((ModelBakery) (Object) this, legacy);
        if (top != null) cir.setReturnValue(top);
    }

    /** Up to 1.20.1 top-level models were baked by {@code bake(location, X0_Y0)} too. */
    @WrapOperation(method = "lambda$bakeModels$6", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/model/ModelBakery$ModelBakerImpl;bakeUncached(Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/UnbakedModel;Lnet/minecraft/client/renderer/block/dispatch/ModelState;)Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;"),
            require = 0)
    private BakedModel lc$bakeTopLevel(ModelBakery.ModelBakerImpl baker, UnbakedModel model, ModelState state, Operation<BakedModel> original,
            ModelBakery.TextureGetter getter, ModelResourceLocation top, UnbakedModel same) {
        if (!LegacyBake1192.hooked()) return original.call(baker, model, state);
        Identifier location = ModelLocationCompat.legacy(top);
        // a model only the top-level map holds (put there by a mod) has no location to be baked by
        if (this.getModel(location) != model) return original.call(baker, model, state);
        return baker.bake(location, state, baker.getModelTextureGetter());
    }
}
