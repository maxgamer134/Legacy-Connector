package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The model maps of the bakery, for 1.20.1 code that caches a model itself ({@code ModelBakeryCompat.cacheAndQueueDependencies}). */
@Mixin(ModelBakery.class)
public interface ModelBakeryModelsAccess {
    @Accessor("unbakedCache")
    Map<Identifier, UnbakedModel> legacyconnector$unbakedCache();

    @Accessor("topLevelModels")
    Map<ModelResourceLocation, UnbakedModel> legacyconnector$topLevelModels();

    @Invoker("getModel")
    UnbakedModel legacyconnector$getModel(Identifier location);
}
