package legacyconnector.v1_21_1.net.minecraft.client.resources.model;

import java.util.function.Function;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** What an unbaked model of Minecraft 1.21.1 and older gets while it bakes. */
public interface ModelBaker {
    UnbakedModel getModel(Identifier id);

    @Nullable
    BakedModel bake(Identifier id, ModelState state);

    @Nullable
    UnbakedModel getTopLevelModel(ModelResourceLocation id);

    @Nullable
    BakedModel bake(Identifier id, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites);

    @Nullable
    BakedModel bakeUncached(UnbakedModel model, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites);

    Function<SpriteId, TextureAtlasSprite> getModelTextureGetter();
}
