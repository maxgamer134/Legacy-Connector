package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelStateComposition;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;

/**
 * The models of blockstate variants whose json has joints. The game bakes them at rest; Forge's loader kept the json and baked it again for the animation a
 * block's renderer hands over in the state.
 */
public final class AnimatedVariants1122 {
    private static final Map<IBlockState, Animated> STATES = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Variant>> VARIANTS = new ConcurrentHashMap<>();

    private record Animated(IBakedModel still, IBakedModel model) {}

    /** The model a variant names, with its textures, and how the variant turns it (null: not at all). */
    private record Variant(IModel model, IModelState rest) {}

    private AnimatedVariants1122() {}

    /** Forgets the models (resources were reloaded). */
    public static void clear() {
        STATES.clear();
        VARIANTS.clear();
    }

    /** The model of a state of a block that can carry an animation; {@code still} for any other. */
    public static IBakedModel of(IBlockState state, IBakedModel still) {
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.animated(state.getBlock())) return still;
        IBlockState key = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.canonical(state);
        Animated known = STATES.get(key);
        if (known == null || known.still != still) {
            IBakedModel model = still;
            try {
                var mapper = ModelLoader.mcc$stateMapper(key.getBlock());
                if (mapper == null) mapper = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.DefaultStateMapper();
                ModelResourceLocation location = ModelLoader.mcc$ownStateModels(mapper, key.getBlock()).get(key);
                if (location != null) model = of(location, null, null, still, DefaultVertexFormats.BLOCK, ModelLoader.defaultTextureGetter());
            } catch (RuntimeException | LinkageError e) { // the mod's mapper
                RenderErrors1122.report("finding the animated model of " + key, e);
            }
            STATES.put(key, known = new Animated(still, model));
        }
        return known.model;
    }

    /** {@code still}, baked from a variant with {@code textures} and {@code state}, answering animations when the variant's model has joints. */
    public static IBakedModel of(ModelResourceLocation location, com.google.common.collect.ImmutableMap<String, String> textures, IModelState state, IBakedModel still,
            VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> getter) {
        Variant variant = VARIANTS.computeIfAbsent(location.toString(), k -> Optional.ofNullable(OrphanVariants1122.jsonModel(location)).map(m -> new Variant(m.getLeft(), m.getRight())))
                .orElse(null);
        if (variant == null) return still;
        IModel model = textures == null ? variant.model : variant.model.retexture(textures);
        IModelState rest = state == null ? variant.rest : variant.rest == null ? state : new ModelStateComposition(state, variant.rest);
        return ModelLoaderRegistry.mcc$animated(model, rest, still, format, getter);
    }
}
