package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.Transformation;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.client.model.QuadTransformers;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelGeometry1182;

/**
 * Forge 36's {@code ItemLayerModel} (NeoForge's {@code ItemLayerModel} has no public constructor and no static quad helpers): a flat item model of
 * texture layers {@code layer0}, {@code layer1}, ..., each layer drawn with the tint index of its number; fullbright layers unlit. Mods build one in
 * code and bake it ({@code new ItemLayerModel(textures).bake(...)}), and call the static helpers for layers of their own models. Model files with
 * Forge's {@code item-layers} loader are NeoForge's own loader.
 */
public final class ItemLayerModel1165 implements IModelGeometry1182<ItemLayerModel1165> {
    @Nullable
    private ImmutableList<SpriteId> textures;
    private final ImmutableSet<Integer> fullbrightLayers;

    public ItemLayerModel1165() {
        this(null, ImmutableSet.of());
    }

    public ItemLayerModel1165(@Nullable ImmutableList<SpriteId> textures) {
        this(textures, ImmutableSet.of());
    }

    public ItemLayerModel1165(@Nullable ImmutableList<SpriteId> textures, ImmutableSet<Integer> fullbrightLayers) {
        this.textures = textures;
        this.fullbrightLayers = fullbrightLayers;
    }

    private static ImmutableList<SpriteId> getTextures(IModelConfiguration1182 model) {
        ImmutableList.Builder<SpriteId> builder = ImmutableList.builder();
        for (int i = 0; model.isTexturePresent("layer" + i); i++) builder.add(model.resolveTexture("layer" + i));
        return builder.build();
    }

    @Override
    public Collection<SpriteId> getTextures(IModelConfiguration1182 owner, Function<Identifier, UnbakedModel> modelGetter,
            Set<Pair<String, String>> missingTextureErrors) {
        if (textures == null) textures = getTextures(owner);
        return textures;
    }

    @Override
    public BakedModel bake(IModelConfiguration1182 owner, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelTransform,
            ItemOverrides overrides, Identifier modelLocation) {
        if (textures == null) textures = getTextures(owner);
        ImmutableMap<ItemDisplayContext, Transformation> transformMap = PerspectiveMapWrapper1165.getTransforms(
                new ModelTransformComposition1165(owner.getCombinedTransform(), modelTransform));
        Transformation transform = modelTransform.getRotation();
        TextureAtlasSprite particle = spriteGetter.apply(owner.isTexturePresent("particle") || textures.isEmpty()
                ? owner.resolveTexture("particle") : textures.get(0));
        ItemMultiLayerBakedModel1165.Builder builder = ItemMultiLayerBakedModel1165.builder(owner, particle, overrides, transformMap);
        for (int i = 0; i < textures.size(); i++) {
            TextureAtlasSprite sprite = spriteGetter.apply(textures.get(i));
            boolean fullbright = fullbrightLayers.contains(i);
            builder.addQuads(getLayerRenderType(fullbright), getQuadsForSprite(i, sprite, transform, fullbright));
        }
        return builder.build();
    }

    /** The render type of an item layer: translucent, unsorted, unlit when fullbright. */
    public static RenderType getLayerRenderType(boolean isFullbright) {
        return isFullbright ? NeoForgeRenderTypes.ITEM_UNSORTED_UNLIT_TRANSLUCENT.get() : NeoForgeRenderTypes.ITEM_UNSORTED_TRANSLUCENT.get();
    }

    /** The quads of several layers, each with the tint index of its place in the list. */
    public static ImmutableList<BakedQuad> getQuadsForSprites(List<SpriteId> textures, Transformation transform,
            Function<SpriteId, TextureAtlasSprite> spriteGetter) {
        ImmutableList.Builder<BakedQuad> builder = ImmutableList.builder();
        for (int i = 0; i < textures.size(); i++) builder.addAll(getQuadsForSprite(i, spriteGetter.apply(textures.get(i)), transform));
        return builder.build();
    }

    /** The quads of one flat layer (front, back and the pixel edges). */
    public static ImmutableList<BakedQuad> getQuadsForSprite(int tint, TextureAtlasSprite sprite, Transformation transform) {
        return Models1165.getQuadsForSprite(tint, sprite, transform);
    }

    /** The same, at full light when fullbright. */
    public static ImmutableList<BakedQuad> getQuadsForSprite(int tint, TextureAtlasSprite sprite, Transformation transform, boolean fullbright) {
        ImmutableList<BakedQuad> quads = getQuadsForSprite(tint, sprite, transform);
        return fullbright ? ImmutableList.copyOf(QuadTransformers.settingMaxEmissivity().process(quads)) : quads;
    }
}
