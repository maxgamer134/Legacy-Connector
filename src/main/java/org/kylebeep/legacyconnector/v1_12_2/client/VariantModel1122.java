package org.kylebeep.legacyconnector.v1_12_2.client;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.Variant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

/**
 * A blockstate variant as a standalone model ({@code "loader": "legacyconnector:variant1122", "model", "x", "y", "uvlock"}): the
 * model baked with the variant's rotation and uvlock exactly as the game bakes a blockstate variant. The models of 1.12 states beyond
 * their block's metadata (stairs corners: the shape comes from getActualState) cannot be variants of the modern blockstate file, and a
 * root transform turns the geometry but not the texture coordinates, so uvlocked variants (most stairs) drew with turned textures.
 */
public record VariantModel1122(Identifier model, int x, int y, boolean uvlock) implements IUnbakedGeometry<VariantModel1122> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("legacyconnector", "variant1122");

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelState,
            ItemOverrides overrides) {
        BlockModelRotation rotation = BlockModelRotation.by(x, y);
        if (rotation == null) rotation = BlockModelRotation.X0_Y0;
        ModelState state = new Variant(model, rotation.transformation(), uvlock, 1);
        // a Forge transform of the variant (Assets1122.transformedModel) and the state it is itself drawn in
        com.mojang.math.Transformation root = context.getRootTransform();
        if (!root.isIdentity()) {
            state = new net.neoforged.neoforge.client.model.SimpleModelState(modelState.getRotation().compose(state.getRotation()), uvlock || modelState.isUvLocked());
            state = net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper.composeRootTransformIntoModelState(state, root);
        }
        BakedModel baked = baker.bake(model, state, spriteGetter);
        // The child's own "render_type" (the layer a 1.12 block's multi-layer model draws this part in) is the geometry context's hint: the
        // referenced model has none, so its baked quads advertised the solid layer and a composite parent dropped them from the translucent pass.
        Identifier hint = context.getRenderTypeHint();
        if (baked != null && hint != null) {
            var group = context.getRenderType(hint);
            if (!group.isEmpty()) return new Layered(baked, group.block(), group.entity());
        }
        return baked;
    }

    private static final class Layered extends legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper<BakedModel> {
        private final legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet types;
        private final net.minecraft.client.renderer.rendertype.RenderType type;

        Layered(BakedModel base, net.minecraft.client.renderer.rendertype.RenderType type, net.minecraft.client.renderer.rendertype.RenderType entity) {
            super(base);
            this.type = entity;
            this.types = legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet.of(type);
        }

        @Override
        public legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet getRenderTypes(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.util.RandomSource rand, net.neoforged.neoforge.model.data.ModelData data) {
            return types;
        }

        @Override
        public java.util.List<net.minecraft.client.renderer.rendertype.RenderType> getRenderTypes(net.minecraft.world.item.ItemStack stack, boolean fabulous) {
            return java.util.List.of(type);
        }
    }

    @Override
    public void resolveParents(Function<Identifier, UnbakedModel> modelGetter, IGeometryBakingContext context) {
        UnbakedModel unbaked = modelGetter.apply(model);
        if (unbaked != null) unbaked.resolveParents(modelGetter);
    }

    public static final class Loader implements IGeometryLoader<VariantModel1122> {
        public static final Loader INSTANCE = new Loader();

        private Loader() {}

        @Override
        public VariantModel1122 read(JsonObject json, JsonDeserializationContext context) throws JsonParseException {
            if (!json.has("model")) throw new JsonParseException("variant1122 model without a \"model\"");
            Identifier model = Identifier.parse(json.get("model").getAsString());
            int x = json.has("x") ? json.get("x").getAsInt() : 0;
            int y = json.has("y") ? json.get("y").getAsInt() : 0;
            boolean uvlock = json.has("uvlock") && json.get("uvlock").getAsBoolean();
            return new VariantModel1122(model, x, y, uvlock);
        }
    }
}
