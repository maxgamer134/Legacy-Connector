package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_16_5.client.model.Models1165;
import org.kylebeep.legacyconnector.v1_19_2.client.model.UnbakedModels1192;

/** Forge 28's {@code ItemLayerModel}, an unbaked model of its own then (Forge 31: a geometry): one flat layer per texture. */
public final class ItemLayerModel1144 implements UnbakedModel, Models1144.OldBake, Models1144.Retexture, UnbakedModels1192.Materials {
    public static final ItemLayerModel1144 INSTANCE = new ItemLayerModel1144(ImmutableList.of());

    private final ImmutableList<Identifier> textures;
    private final ItemOverrides overrides;

    public ItemLayerModel1144(ImmutableList<Identifier> textures) {
        this(textures, ItemOverrides.EMPTY);
    }

    public ItemLayerModel1144(ImmutableList<Identifier> textures, ItemOverrides overrides) {
        this.textures = textures;
        this.overrides = overrides;
    }

    public ItemLayerModel1144(ModelBakery bakery, BlockModel model, VertexFormat format) {
        this(layers(model), ItemOverrides.EMPTY);
    }

    private static ImmutableList<Identifier> layers(BlockModel model) {
        ImmutableList.Builder<Identifier> layers = ImmutableList.builder();
        for (int i = 0; model.hasTexture("layer" + i); i++) layers.add(model.getMaterial("layer" + i).texture());
        return layers.build();
    }

    @Override
    public Collection<Identifier> getDependencies() {
        return List.of();
    }

    @Override
    public void resolveParents(Function<Identifier, UnbakedModel> resolver) {}

    @Override
    public Collection<SpriteId> getMaterials(Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors) {
        return textures.stream().map(Models1144::blockMaterial).toList();
    }

    @Override
    public ItemLayerModel1144 retexture(ImmutableMap<String, String> replacements) {
        ImmutableList.Builder<Identifier> out = ImmutableList.builder();
        for (int i = 0; i < textures.size() || replacements.containsKey("layer" + i); i++) {
            String own = replacements.get("layer" + i);
            out.add(own != null ? Identifier.parse(own) : textures.get(i));
        }
        return new ItemLayerModel1144(out.build(), overrides);
    }

    @Override
    public BakedModel bake(ModelBaker baker, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state) {
        return bake(null, Models1144.byLocation(sprites), state, DefaultVertexFormat.BLOCK);
    }

    @Override
    public BakedModel bake(ModelBakery bakery, Function<Identifier, TextureAtlasSprite> sprites, ModelState state, VertexFormat format) {
        IModelState1144 forge = States1144.getState(state);
        Optional<TRSRTransformation1144> root = States1144.apply(forge, Optional.empty());
        ImmutableList.Builder<BakedQuad> quads = ImmutableList.builder();
        for (int i = 0; i < textures.size(); i++) quads.addAll(getQuadsForSprite(i, sprites.apply(textures.get(i)), format, root));
        TextureAtlasSprite particle = sprites.apply(textures.isEmpty() ? Identifier.withDefaultNamespace("missingno") : textures.get(0));
        return new BakedItemModel1144(quads.build(), particle, PerspectiveMapWrapper1144.getTransforms(forge), overrides,
                root.map(TRSRTransformation1144::isIdentity).orElse(true));
    }

    public static ImmutableList<BakedQuad> getQuadsForSprite(int tint, TextureAtlasSprite sprite, VertexFormat format, Optional<TRSRTransformation1144> transform) {
        return Models1165.getQuadsForSprite(tint, sprite, States1144.toModern(transform.orElse(null)));
    }
}
