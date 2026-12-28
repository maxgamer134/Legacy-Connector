package legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry;

import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;

/** A custom model geometry of NeoForge for Minecraft 1.21.1. */
public interface IUnbakedGeometry<T extends IUnbakedGeometry<T>> {
    BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state,
            ItemOverrides overrides);

    default void resolveParents(Function<Identifier, UnbakedModel> models, IGeometryBakingContext context) {
    }

    default Set<String> getConfigurableComponentNames() {
        return Set.of();
    }
}
