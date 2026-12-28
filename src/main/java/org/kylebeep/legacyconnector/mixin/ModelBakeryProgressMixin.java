package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.client.ModelLoaderProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The "ModelLoader: items" and "ModelLoader: baking" bars of the legacy loading screen ({@link ModelLoaderProgress}). */
@Mixin(ModelBakery.class)
public abstract class ModelBakeryProgressMixin {
    @WrapOperation(method = "<init>", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/model/ModelBakery;loadItemModelAndDependencies(Lnet/minecraft/resources/Identifier;)V"))
    private void legacyconnector$itemStep(ModelBakery self, Identifier id, Operation<Void> original) {
        // the first item starts the bar (the block states' bar has ended by then)
        if (legacyconnector$items++ == 0) ModelLoaderProgress.begin("items", BuiltInRegistries.ITEM.size());
        ModelLoaderProgress.step(id);
        original.call(self, id);
    }

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void legacyconnector$itemsEnd(CallbackInfo ci) {
        ModelLoaderProgress.end();
    }

    @WrapOperation(method = "bakeModels", require = 0, at = @At(value = "INVOKE", target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"))
    private <K, V> void legacyconnector$baking(Map<K, V> models, BiConsumer<? super K, ? super V> bake, Operation<Void> original) {
        ModelLoaderProgress.begin("baking", models.size());
        try {
            original.call(models, (BiConsumer<K, V>) (k, v) -> {
                ModelLoaderProgress.step(k);
                bake.accept(k, v);
            });
        } finally {
            ModelLoaderProgress.end();
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private int legacyconnector$items;
}
