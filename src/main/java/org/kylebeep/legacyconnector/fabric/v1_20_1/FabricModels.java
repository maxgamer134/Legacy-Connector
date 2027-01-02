package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric API's model loading with 1.20.1's ids, where one {@code ResourceLocation} named a model file or, as its subclass, a block state or item.
 */
public final class FabricModels {
    private static final Logger LOGGER = LoggerFactory.getLogger("LegacyConnector/Forge1201");

    private FabricModels() {}

    private static ResourceLocation id(ResourceLocation resource, ModelResourceLocation topLevel) {
        return topLevel == null ? resource : ModelLocationCompat.legacy(topLevel);
    }

    public static ResourceLocation id(ModelModifier.OnLoad.Context context) {
        return id(context.resourceId(), context.topLevelId());
    }

    public static ResourceLocation id(ModelModifier.BeforeBake.Context context) {
        return id(context.resourceId(), context.topLevelId());
    }

    public static ResourceLocation id(ModelModifier.AfterBake.Context context) {
        return id(context.resourceId(), context.topLevelId());
    }

    /** The model file of an id: {@code ns:thing#inventory} was {@code ns:item/thing}. */
    static ResourceLocation file(ResourceLocation id) {
        return id instanceof LegacyModelResourceLocation l && l.getVariant().equals("inventory")
                ? ResourceLocation.fromNamespaceAndPath(l.getNamespace(), "item/" + l.getPath()) : id;
    }

    public static void addModels(ModelLoadingPlugin.Context context, ResourceLocation[] ids) {
        addModels(context, Arrays.asList(ids));
    }

    public static void addModels(ModelLoadingPlugin.Context context, Collection<? extends ResourceLocation> ids) {
        context.addModels(ids.stream().map(FabricModels::file).toList());
    }

    static void extraModels(LegacyExtraModelProvider provider) {
        ModelLoadingPlugin.register(context -> extraModels(provider, Minecraft.getInstance().getResourceManager(), context));
    }

    /** What a registered provider does each time models load. */
    static void extraModels(LegacyExtraModelProvider provider, ResourceManager manager, ModelLoadingPlugin.Context context) {
        provider.provideExtraModels(manager, id -> addModels(context, List.of(id)));
    }

    /** A provider by model file: asked for every model file the game wants, before the file. */
    static void resourceProvider(Function<ResourceManager, LegacyModelResourceProvider> factory) {
        ModelLoadingPlugin.register(context -> {
            LegacyModelResourceProvider provider = factory.apply(Minecraft.getInstance().getResourceManager());
            if (provider != null) context.resolveModel().register(c -> {
                try {
                    return provider.loadModelResource(c.id(), c::getOrLoadModel);
                } catch (LegacyModelProviderException e) {
                    LOGGER.error("A mod's model provider failed for {}", c.id(), e);
                    return null;
                }
            });
        });
    }

    /** A provider by block state or item. 1.21.1 only lets mods change what was loaded for one, so the provider's model takes its place. */
    static void variantProvider(Function<ResourceManager, LegacyModelVariantProvider> factory) {
        ModelLoadingPlugin.register(context -> {
            LegacyModelVariantProvider provider = factory.apply(Minecraft.getInstance().getResourceManager());
            if (provider != null) context.modifyModelOnLoad().register(ModelModifier.OVERRIDE_PHASE, (model, c) -> {
                if (c.topLevelId() == null) return model;
                try {
                    UnbakedModel own = ModelLocationCompat.legacy(c.topLevelId()) instanceof LegacyModelResourceLocation id
                            ? provider.loadModelVariant(id, c::getOrLoadModel) : null;
                    return own != null ? own : model;
                } catch (LegacyModelProviderException e) {
                    LOGGER.error("A mod's model provider failed for {}", c.topLevelId(), e);
                    return model;
                }
            });
        });
    }

    /** {@code ModelManager.getModel(id)} and {@code BakedModelManagerHelper.getModel(manager, id)}: an extra model of a mod, else what the game has by that id. */
    public static BakedModel getModel(ModelManager manager, LegacyModelResourceLocation id) {
        return getModel(manager, (ResourceLocation) id);
    }

    public static BakedModel getModel(ModelManager manager, ResourceLocation id) {
        BakedModel own = null;
        if (id instanceof LegacyModelResourceLocation l) {
            own = ModelLocationCompat.getModel(manager, l);
            if (own != null && own != manager.getMissingModel()) return own;
        }
        BakedModel extra = ((FabricBakedModelManager) manager).getModel(file(id));
        if (extra != null && extra != manager.getMissingModel()) return extra;
        return own != null ? own : ModelLocationCompat.getModel(manager, id);
    }
}
