package legacyconnector.v1_21_1.net.minecraft.client.resources.model;

import java.util.Collection;
import java.util.function.Function;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** The unbaked model of Minecraft 1.21.1 and older, which bakes itself. */
public interface UnbakedModel {
    Collection<Identifier> getDependencies();

    void resolveParents(Function<Identifier, UnbakedModel> models);

    @Nullable
    BakedModel bake(ModelBaker baker, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state);
}
