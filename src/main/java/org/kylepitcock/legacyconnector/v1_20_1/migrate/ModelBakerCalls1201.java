package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/**
 * {@code ModelBaker.getModel(ResourceLocation)} and {@code bake(ResourceLocation, ...)} as 1.20.1 code calls them (rows in {@code mc-calls.tsv}). In 1.20.1 a
 * {@code ModelResourceLocation} was a ResourceLocation, and the baker loaded {@code ns:path#inventory} from {@code models/item/path.json} and a block state
 * variant from the block's blockstate file. The 1.21.1 baker reads every ResourceLocation as a plain model file, so the layer's stand-in
 * ({@link LegacyModelResourceLocation}) would load {@code models/path.json}: an inventory variant becomes {@code ns:item/path} here, a block state variant the
 * baker's top-level model of that variant. Plain locations pass through unchanged.
 */
public final class ModelBakerCalls1201 {
    private ModelBakerCalls1201() {}

    /** The location 1.20.1's baker read the model file of, for an inventory variant; the location itself for anything else. */
    public static ResourceLocation modelFile(ResourceLocation location) {
        if (location instanceof LegacyModelResourceLocation l && "inventory".equals(l.getVariant())) {
            return ResourceLocation.fromNamespaceAndPath(l.getNamespace(), "item/" + l.getPath());
        }
        if (location instanceof LegacyModelResourceLocation l) return ResourceLocation.fromNamespaceAndPath(l.getNamespace(), l.getPath());
        return location;
    }

    /** A block state variant's model ({@code ns:block#facing=north}), or null when the location is not one or the baker has none. */
    private static UnbakedModel variant(ModelBaker baker, ResourceLocation location) {
        if (!(location instanceof LegacyModelResourceLocation l) || "inventory".equals(l.getVariant()) || l.getVariant().isEmpty()) return null;
        try {
            return baker.getTopLevelModel(ModelLocationCompat.modern(l));
        } catch (RuntimeException | AbstractMethodError e) {
            return null;
        }
    }

    public static UnbakedModel getModel(ModelBaker baker, ResourceLocation location) {
        UnbakedModel v = variant(baker, location);
        return v != null ? v : baker.getModel(modelFile(location));
    }

    public static BakedModel bake(ModelBaker baker, ResourceLocation location, ModelState state) {
        UnbakedModel v = variant(baker, location);
        return v != null ? v.bake(baker, baker.getModelTextureGetter(), state) : baker.bake(modelFile(location), state);
    }

    public static BakedModel bake(ModelBaker baker, ResourceLocation location, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
        UnbakedModel v = variant(baker, location);
        return v != null ? v.bake(baker, sprites, state) : baker.bake(modelFile(location), state, sprites);
    }

    /** The same, called through Forge's {@code IForgeModelBaker} (NeoForge's {@code IModelBakerExtension}, which every baker implements). */
    public static BakedModel bake(net.neoforged.neoforge.client.extensions.IModelBakerExtension baker, ResourceLocation location, ModelState state,
            Function<Material, TextureAtlasSprite> sprites) {
        if (baker instanceof ModelBaker b) return bake(b, location, state, sprites);
        return baker.bake(modelFile(location), state, sprites);
    }
}
