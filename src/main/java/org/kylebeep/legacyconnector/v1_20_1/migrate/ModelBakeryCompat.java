package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;

/**
 * Bridges the old sprite-getter function used by AlienEvo's static block model baker, and 1.20.1's {@code ModelBakery.cacheAndQueueDependencies} for
 * mixins that cache a model themselves.
 */
public final class ModelBakeryCompat {
    private ModelBakeryCompat() {}

    public static BiFunction<Identifier, SpriteId, TextureAtlasSprite> asBiFunction(
            ModelBakery.TextureGetter textureGetter) {
        return (location, material) ->
                textureGetter.get(ModelResourceLocation.standalone(location), material);
    }

    /** 1.20.1's {@code ModelBakery.blockStateResources} (the block state files by their path), which 1.21.1 only hands to the bakery's constructor. */
    public static Map<Identifier, java.util.List<net.minecraft.client.resources.model.BlockStateModelLoader.LoadedJson>> blockStateResources(ModelBakery bakery) {
        return ((BlockStateFiles) bakery).legacyconnector$blockStateResources();
    }

    /** The bakery with the block state files it was made with (its mixin). */
    public interface BlockStateFiles {
        Map<Identifier, java.util.List<net.minecraft.client.resources.model.BlockStateModelLoader.LoadedJson>> legacyconnector$blockStateResources();

        /** The models are in use: the files (tens of megabytes in a large pack) need not stay. */
        void legacyconnector$letGoOfBlockStateFiles();
    }

    /** The block state files of the current resources, read as the model manager reads them. */
    public static Map<Identifier, java.util.List<net.minecraft.client.resources.model.BlockStateModelLoader.LoadedJson>> readBlockStateFiles() {
        return org.kylebeep.legacyconnector.mixin.ModelManagerBlockStatesAccess.legacyconnector$loadBlockStates(
                net.minecraft.client.Minecraft.getInstance().getResourceManager(), Runnable::run).join();
    }

    /**
     * 1.20.1's {@code cacheAndQueueDependencies(location, model)}: the model is the one for that location, and its dependencies load. A mixin that
     * replaced a block's or item's model at the old {@code loadModel} (a library rendering those blocks itself: the hook moved to {@code registerModel},
     * mixin-targets.tsv) hands a model location: then the model is the top-level model of that block state or item, as 1.20.1's {@code loadTopLevel} made
     * it from the cache. Any other location is a plain cached model.
     */
    public static void cacheAndQueueDependencies(ModelBakery bakery, Identifier location, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel model) {
        var access = (org.kylebeep.legacyconnector.mixin.ModelBakeryModelsAccess) bakery;
        access.legacyconnector$unbakedCache().put(location, model);
        if (location instanceof LegacyModelResourceLocation) access.legacyconnector$topLevelModels().put(ModelLocationCompat.modern(location), model);
        for (Identifier dependency : model.getDependencies()) {
            try {
                access.legacyconnector$getModel(dependency);
            } catch (RuntimeException e) {
                // a missing dependency bakes as the missing model, as on 1.20.1
            }
        }
    }

    /**
     * 1.20.1's {@code loadTopLevel(modelLocation)}: the model of that location becomes a top-level (baked) model, and is cached under the location. An
     * {@code inventory} location is the item model {@code <namespace>:item/<path>} (a mod that keeps its item models in sub-folders loads them so); any
     * other variant is a block state variant, which 1.21.1 has loaded already when the block's state definition exists (then it is only cached).
     */
    public static void loadTopLevel(ModelBakery bakery, LegacyModelResourceLocation location) {
        var access = (org.kylebeep.legacyconnector.mixin.ModelBakeryModelsAccess) bakery;
        ModelResourceLocation modern = ModelLocationCompat.modern(location);
        if (modern == null) return;
        legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel model = "inventory".equals(modern.variant())
                ? access.legacyconnector$getModel(modern.id().withPrefix("item/"))
                : access.legacyconnector$topLevelModels().get(modern);
        if (model == null && !"inventory".equals(modern.variant())) model = blockState(bakery, modern);
        if (model == null) return;
        cacheAndQueueDependencies(bakery, location, model);
    }

    /** Block state variants mods asked for (Forge's {@code RegisterAdditional}) whose block does not exist, until the bakery being made has loaded its models. */
    private static final java.util.Set<ModelResourceLocation> ASKED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A mod asks for the model of a block state variant. Those of registered blocks are loaded with the block's states. */
    static void askForBlockState(ModelResourceLocation location) {
        if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(location.id())) ASKED.add(location);
    }

    /** Loads the block state variants mods asked for that belong to no block, as top-level models. */
    public static void loadAskedBlockStates(ModelBakery bakery) {
        var access = (org.kylebeep.legacyconnector.mixin.ModelBakeryModelsAccess) bakery;
        for (ModelResourceLocation location : java.util.List.copyOf(ASKED)) {
            ASKED.remove(location);
            if (access.legacyconnector$topLevelModels().containsKey(location)) continue; // a static definition (the item frame's)
            legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel model = blockState(bakery, location);
            if (model == null) continue;
            for (Identifier dependency : model.getDependencies()) access.legacyconnector$getModel(dependency);
            model.resolveParents(access::legacyconnector$getModel);
            access.legacyconnector$topLevelModels().put(location, model);
        }
    }

    private static legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel blockState(ModelBakery bakery, ModelResourceLocation location) {
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(location.id())) return null;
        var missing = ((org.kylebeep.legacyconnector.mixin.ModelBakeryModelsAccess) bakery).legacyconnector$topLevelModels().get(ModelBakery.MISSING_MODEL_VARIANT);
        return missing == null ? null : blockState(blockStateResources(bakery), missing, location);
    }

    /**
     * The model of a block state file whose block does not exist. Up to 1.20.1 {@code ModelBakery.loadModel} read the file for any location, with the state
     * definition of {@code BLOCK.get(id)}: air's for an unknown block, whose only state is the variant {@code ""}. A file that is not there, or that has no
     * such variant, gives the missing model; a location with another variant names no state of air (null).
     */
    static legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel blockState(Map<Identifier, java.util.List<net.minecraft.client.resources.model.BlockStateModelLoader.LoadedJson>> files,
            legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel missing, ModelResourceLocation location) {
        Map<ModelResourceLocation, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> found = new java.util.HashMap<>();
        // a loader of its own: the game's keeps the model groups of real blocks
        new net.minecraft.client.resources.model.BlockStateModelLoader(files, net.minecraft.util.profiling.InactiveProfiler.INSTANCE, missing,
                new net.minecraft.client.color.block.BlockColors(), found::put)
                .loadBlockStateDefinitions(location.id(), net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(location.id()).getStateDefinition());
        return found.get(location);
    }

    /**
     * After the bakery has loaded its models: a model a 1.20.1 mod put into {@code unbakedCache} under a model location (a block state or item
     * location) is the model that location bakes. 1.20.1's {@code topLevelModels} only listed the locations and baking read their models from
     * {@code unbakedCache}, so such a put replaced the item's or block state's model (a mod that points its items at models in sub-folders);
     * 1.21.1 bakes the models kept in {@code topLevelModels}, so they are moved there. Locations that are not top-level stay unbaked, as in 1.20.1.
     * A bakery that loads models only when they are asked for lists no item and no block state here: those of the registries count too ({@link #bakes}).
     */
    public static void promoteLegacyLocations(ModelBakery bakery) {
        var access = (org.kylebeep.legacyconnector.mixin.ModelBakeryModelsAccess) bakery;
        Map<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> cache = access.legacyconnector$unbakedCache();
        Map<ModelResourceLocation, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> top = access.legacyconnector$topLevelModels();
        java.util.List<Map.Entry<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel>> legacy = new java.util.ArrayList<>();
        for (Map.Entry<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> e : cache.entrySet()) {
            if (e.getKey() instanceof LegacyModelResourceLocation && e.getValue() != null) legacy.add(Map.entry(e.getKey(), e.getValue()));
        }
        for (Map.Entry<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> e : legacy) {
            ModelResourceLocation modern = ModelLocationCompat.modern(e.getKey());
            if (modern == null) continue;
            boolean listed = top.containsKey(modern);
            if (listed ? top.get(modern) == e.getValue() : !bakes(modern)) continue;
            e.getValue().resolveParents(access::legacyconnector$getModel);
            top.put(modern, e.getValue());
        }
    }

    /** Whether the game bakes a model for this location: a registered item's inventory model or an existing state of a registered block. */
    static boolean bakes(ModelResourceLocation location) {
        if ("inventory".equals(location.variant())) return net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(location.id());
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(location.id()).orElse(null);
        if (block == null) return false;
        for (var state : block.getStateDefinition().getPossibleStates()) {
            if (net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(location.id(), state).equals(location)) return true;
        }
        return false;
    }
}
