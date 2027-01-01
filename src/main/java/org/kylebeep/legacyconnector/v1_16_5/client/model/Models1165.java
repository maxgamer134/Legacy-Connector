package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Transformation;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery;
import legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe.UnsafeHacks;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelDataManager;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;

/** Forge 36 model helpers NeoForge removed or reshaped (forward stage A1, {@code forward/1.16.5/mc-calls.tsv}). */
public final class Models1165 {
    private Models1165() {}

    /**
     * {@code ItemLayerModel.getQuadsForSprite(tint, sprite, transform)}: the quads of a flat item layer (front, back and the pixel edges) with the layer's
     * tint index, as NeoForge's item layer model builds them.
     */
    public static ImmutableList<BakedQuad> getQuadsForSprite(int tint, TextureAtlasSprite sprite, Transformation transform) {
        List<BlockElement> elements = UnbakedGeometryHelper.createUnbakedItemElements(tint, sprite);
        List<BakedQuad> quads = UnbakedGeometryHelper.bakeElements(elements, material -> sprite,
                new SimpleModelState(transform == null ? Transformation.identity() : transform));
        return ImmutableList.copyOf(quads);
    }

    /** Forge 36's static {@code ModelDataManager.getModelData(level, pos)}: the client level's model data at the position (empty when none). */
    public static ModelData getModelData(Level level, BlockPos pos) {
        if (level == null) return ModelData.EMPTY;
        ModelDataManager manager = level.getModelDataManager();
        ModelData data = manager == null ? null : manager.getAt(pos);
        return data == null ? ModelData.EMPTY : data;
    }

    /**
     * Forge 36's {@code ForgeHooksClient.drawItemLayered}: each render pass of the model with each of its render types (an
     * {@link ItemMultiLayerBakedModel1165} answers one pass per layer).
     */
    public static void drawItemLayered(ItemRenderer renderer, BakedModel model, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
            boolean fabulous) {
        for (BakedModel pass : model.getRenderPasses(stack, fabulous)) {
            for (RenderType type : pass.getRenderTypes(stack, fabulous)) {
                VertexConsumer consumer = fabulous ? ItemRenderer.getFoilBufferDirect(buffers, type, true, stack.hasFoil())
                        : ItemRenderer.getFoilBuffer(buffers, type, true, stack.hasFoil());
                renderer.renderModelLists(pass, stack, light, overlay, pose, consumer);
            }
        }
    }

    /**
     * {@code ModelBakeEvent.getModelLoader()}: the game's bakery of this bake. Forge 36's {@code ModelLoader} is a {@code ModelBakery} and mods hand
     * it on as one (a model's constructor taking a {@code ModelBakery}), so stage A1 renames the class to the host {@link ModelBakery} and its
     * Forge members to the helpers below.
     */
    public static ModelBakery getModelLoader(ModelEvent.ModifyBakingResult event) {
        return event.getModelBakery();
    }

    /**
     * Forge 25 to 36 {@code ModelBakeEvent.getModelManager()} (the event is NeoForge's {@code ModifyBakingResult}, which has none): the manager with the
     * models of this bake, the event's own map. Forge set them before it posted the event. The game's manager gets them only after it: on a resource reload
     * it still answers the last bake's, and a mod that wrapped what it found there kept old models. ({@link BakeView1165} fills in what the game's own
     * manager cannot answer on the first load, for whoever asks it.)
     */
    public static ModelManager getModelManager(ModelEvent.ModifyBakingResult event) {
        return during(net.minecraft.client.Minecraft.getInstance().getModelManager(), event.getModels(), event.getModelBakery());
    }

    /** {@code game} with the models of a bake that is not done yet. A copy: the game may still be drawing with its own. */
    static ModelManager during(ModelManager game, Map<ModelResourceLocation, BakedModel> models, ModelBakery bakery) {
        if (game == null) return null;
        try {
            ModelManager baking = UnsafeHacks.newInstance(ModelManager.class);
            UnsafeHacks.copyFields(baking, game);
            UnsafeHacks.setField(ModelManager.class.getDeclaredField("bakedRegistry"), baking, models);
            UnsafeHacks.setField(ModelManager.class.getDeclaredField("missingModel"), baking, models.get(ModelBakery.MISSING_MODEL_VARIANT));
            UnsafeHacks.setField(ModelManager.class.getDeclaredField("modelBakery"), baking, bakery);
            return baking;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("The game's model manager has other fields than expected", e);
        }
    }

    /** Forge 36 {@code ModelLoader.instance()}: the bakery of the last model load (null before the first). */
    public static ModelBakery modelLoaderInstance() {
        return ForgeModelBakery.instance().bakery();
    }

    /** Forge 36 {@code ModelLoader.getModelOrMissing(location)}. */
    public static net.minecraft.client.resources.model.UnbakedModel getModelOrMissing(ModelBakery bakery, ResourceLocation location) {
        return ForgeModelBakery.of(bakery).getModelOrMissing(location);
    }

    /** Forge 36 {@code ModelLoader.getSpecialModels()}: the models mods asked for with {@code addSpecialModel}. */
    public static java.util.Set<ResourceLocation> getSpecialModels(ModelBakery bakery) {
        return ForgeModelBakery.specialModels();
    }

    /** Forge 36 {@code ModelLoader.addSpecialModel(location)}. */
    public static void addSpecialModel(ResourceLocation location) {
        ForgeModelBakery.addSpecialModel(location);
    }

    /** Forge 36 {@code ModelLoader.defaultTextureGetter()}. */
    public static Function<Material, TextureAtlasSprite> defaultTextureGetter() {
        return ForgeModelBakery.defaultTextureGetter();
    }

    /** Forge 36 {@code ModelLoader.defaultModelGetter()}. */
    public static Function<ResourceLocation, net.minecraft.client.resources.model.UnbakedModel> defaultModelGetter() {
        return ForgeModelBakery.defaultModelGetter();
    }

    /** Forge 36 {@code ModelLoader.getInventoryVariant(name)}. */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation getInventoryVariant(String name) {
        return ForgeModelBakery.getInventoryVariant(name);
    }

    /** {@code IModelTransform.getPartTransformation(part)} on any model state (Forge 36 default: identity). */
    public static Transformation getPartTransformation(ModelState state, Object part) {
        return PartTransforms1165.of(state, part);
    }

    /** Forge 36's {@code ModelBakery.getBakedModel(location, state, sprites)}: the bake of the model through the bakery (or the bake in progress). */
    public static BakedModel getBakedModel(ModelBakery bakery, ResourceLocation location, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
        return ForgeModelBakery.of(bakery).getBakedModel(location, state, sprites);
    }
    // ---- model loader members of Forge 36 and 1.16 (round 4)

    /**
     * Forge 36's {@code SimpleBakedModel.Builder(IModelConfiguration, overrides)}: a builder with the configuration's lighting, GUI shading and camera
     * transforms (a block model's {@code customData} too: {@link BlockModelConfiguration1165}).
     */
    public static net.minecraft.client.resources.model.SimpleBakedModel.Builder simpleBakedModelBuilder(
            org.kylebeep.legacyconnector.v1_18_2.client.model.IModelConfiguration1182 owner, net.minecraft.client.renderer.block.model.ItemOverrides overrides) {
        return new net.minecraft.client.resources.model.SimpleBakedModel.Builder(owner.useSmoothLighting(), owner.isSideLit(), owner.isShadedInGui(),
                owner.getCameraTransforms(), overrides);
    }

    /** Forge 36's {@code ModelLoaderRegistry.deserializeGeometry(context, json)}: the geometry of a model object's {@code loader}, null without one. */
    public static org.kylebeep.legacyconnector.v1_18_2.client.model.IModelGeometry1182<?> deserializeGeometry(
            com.google.gson.JsonDeserializationContext context, com.google.gson.JsonObject data) {
        if (!data.has("loader")) return null;
        ResourceLocation loader = ResourceLocation.parse(net.minecraft.util.GsonHelper.getAsString(data, "loader"));
        // Forge 36's own OBJ loader (an OBJ part of a mod's model file; the jar's "forge:" loader ids may already read "neoforge:")
        if (loader.getPath().equals("obj") && (loader.getNamespace().equals("forge") || loader.getNamespace().equals("neoforge"))) {
            return org.kylebeep.legacyconnector.v1_16_5.client.model.obj.OBJLoader1165.INSTANCE.read(context, data);
        }
        return org.kylebeep.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182.getModel(loader, context, data);
    }

    /**
     * 1.16's static {@code ModelBakery.predicate(definition, variant)} (1.21.1: private in {@code BlockStateModelLoader}): the states of a definition a
     * blockstate variant string ({@code "facing=north,lit=true"}) names; a property or value the block does not have matches nothing, as in 1.16.
     */
    public static java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> predicate(
            net.minecraft.world.level.block.state.StateDefinition<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState> definition,
            String variant) {
        java.util.Map<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> wanted = new java.util.HashMap<>();
        for (String pair : variant.split(",")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            if (eq < 0) return state -> false;
            net.minecraft.world.level.block.state.properties.Property<?> property = definition.getProperty(pair.substring(0, eq));
            if (property == null) return state -> false;
            java.util.Optional<? extends Comparable<?>> value = property.getValue(pair.substring(eq + 1));
            if (value.isEmpty()) return state -> false;
            wanted.put(property, value.get());
        }
        return state -> {
            if (state == null || !state.is(definition.getOwner())) return false;
            for (var e : wanted.entrySet()) {
                if (!java.util.Objects.equals(state.getValue(e.getKey()), e.getValue())) return false;
            }
            return true;
        };
    }
}
