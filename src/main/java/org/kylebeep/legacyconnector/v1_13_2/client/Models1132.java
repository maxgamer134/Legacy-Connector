package org.kylebeep.legacyconnector.v1_13_2.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_14_4.client.model.HostState1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.IModelState1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.ItemLayerModel1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.Models1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.States1144;
import org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192;

/**
 * Forge 25's unbaked models over Minecraft's: {@code IModel.bake} took a getter of the models where 1.14 took the bakery, and Forge's own model state with
 * the UV lock beside it where 1.14 took one {@code ISprite}. The rest of the model API is Forge 28's ({@link Models1144}).
 */
public final class Models1132 {
    private Models1132() {}

    /** A mod's model with the Forge 25 {@code bake}. */
    public interface OldBake {
        BakedModel bake(Function<Identifier, UnbakedModel> models, Function<Identifier, TextureAtlasSprite> sprites, IModelState1144 state,
                boolean uvLock, VertexFormat format);
    }

    private record State(IModelState1144 getState, boolean isUvLocked) implements HostState1144 {}

    /** The 1.21.1 {@code bake} of a mod's model: its Forge 25 {@code bake}, with this baker as the one its model lookups reach. */
    public static BakedModel bake(Object self, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state) {
        return Bakery1192.with(baker, () -> ((OldBake) self).bake(baker::getModel, Models1144.byLocation(sprites), States1144.getState(state),
                state != null && state.isUvLocked(), DefaultVertexFormat.BLOCK));
    }

    /** {@code model.bake(models, sprites, state, uvLock, format)} on any model. */
    public static BakedModel callBake(UnbakedModel model, Function<Identifier, UnbakedModel> models, Function<Identifier, TextureAtlasSprite> sprites,
            IModelState1144 state, boolean uvLock, VertexFormat format) {
        if (model instanceof OldBake old) return old.bake(models, sprites, state, uvLock, format);
        State host = new State(state, uvLock);
        if (model instanceof Models1144.OldBake) return Models1144.callBake(model, bakery(), sprites, host, format);
        BakedModel baked = Models1144.bakeModern(model, bakery(), sprites, host);
        var views = Models1144.views(model, host);
        return views == null ? baked : new PerspectiveMapWrapper1132(baked, views);
    }

    /** The same on Forge's own item layer model. */
    public static BakedModel callBake(ItemLayerModel1144 model, Function<Identifier, UnbakedModel> models, Function<Identifier, TextureAtlasSprite> sprites,
            IModelState1144 state, boolean uvLock, VertexFormat format) {
        return callBake((UnbakedModel) model, models, sprites, state, uvLock, format);
    }

    /** {@code ModelLoader.defaultModelGetter()}. */
    public static Function<Identifier, UnbakedModel> defaultModelGetter() {
        return location -> Bakery1192.getModel(bakery(), location);
    }

    /** Null while a bake runs (its own baker answers); outside one, Forge 25 let a model bake at any time: over the game's bakery. */
    private static ModelBakery bakery() {
        Minecraft mc = Minecraft.getInstance();
        return Bakery1192.current() != null || mc == null || mc.getModelManager() == null ? null : mc.getModelManager().getModelBakery();
    }
}
