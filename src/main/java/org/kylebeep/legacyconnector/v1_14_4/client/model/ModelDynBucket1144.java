package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.kylebeep.legacyconnector.v1_18_2.client.model.DynamicBucketModel1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelConfiguration1182;
import org.kylebeep.legacyconnector.v1_19_2.client.model.UnbakedModels1192;

/**
 * Forge 28's {@code ModelDynBucket}, an unbaked model of its own (Forge 31: {@code DynamicBucketModel}, a geometry that takes its textures from the model
 * file): the container, a fluid cut to a mask, and a cover. It bakes the later geometry with its own textures and the state's display transformations.
 */
public final class ModelDynBucket1144 implements UnbakedModel, Models1144.OldBake, Models1144.Retexture, Models1144.Process, UnbakedModels1192.Materials {
    public static final ModelDynBucket1144 MODEL = new ModelDynBucket1144();

    private final Map<String, Identifier> textures = new TreeMap<>();
    private final Fluid fluid;
    private final boolean flipGas;
    private final boolean tint;
    private final boolean coverIsMask;

    public ModelDynBucket1144() {
        this(Fluids.EMPTY, false, true, false);
    }

    public ModelDynBucket1144(Identifier base, Identifier fluidMask, Identifier cover, Fluid fluid, boolean flipGas, boolean tint) {
        this(fluid == null ? Fluids.EMPTY : fluid, flipGas, tint, false);
        texture("base", base);
        texture("fluid", fluidMask);
        texture("cover", cover);
    }

    public ModelDynBucket1144(Fluid fluid, boolean flipGas, boolean tint, boolean coverIsMask) {
        this.fluid = fluid;
        this.flipGas = flipGas;
        this.tint = tint;
        this.coverIsMask = coverIsMask;
    }

    private void texture(String name, Identifier location) {
        if (location != null) textures.put(name, location);
    }

    private static boolean flag(ImmutableMap<String, String> data, String key, boolean fallback) {
        String value = data.get(key);
        if (value == null) return fallback;
        if (value.equals("true")) return true;
        if (value.equals("false")) return false;
        throw new IllegalArgumentException("DynBucket custom data \"" + key + "\" must have value 'true' or 'false' (was '" + value + "')");
    }

    @Override
    public ModelDynBucket1144 process(ImmutableMap<String, String> customData) {
        String name = customData.get("fluid");
        Identifier id = name == null ? null : Identifier.tryParse(name);
        Fluid named = id == null ? fluid : BuiltInRegistries.FLUID.getOptional(id).orElse(fluid);
        ModelDynBucket1144 out = new ModelDynBucket1144(named, flag(customData, "flipGas", flipGas), flag(customData, "applyTint", tint), coverIsMask);
        out.textures.putAll(textures);
        return out;
    }

    @Override
    public ModelDynBucket1144 retexture(ImmutableMap<String, String> replacements) {
        ModelDynBucket1144 out = new ModelDynBucket1144(fluid, flipGas, tint, coverIsMask);
        out.textures.putAll(textures);
        for (String name : new String[] {"base", "fluid", "cover"}) {
            if (replacements.containsKey(name)) out.texture(name, Identifier.parse(replacements.get(name)));
        }
        return out;
    }

    @Override
    public Collection<Identifier> getDependencies() {
        return List.of();
    }

    @Override
    public void resolveParents(Function<Identifier, UnbakedModel> resolver) {}

    @Override
    public Collection<SpriteId> getMaterials(Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors) {
        return textures.values().stream().map(Models1144::blockMaterial).toList();
    }

    @Override
    public BakedModel bake(ModelBaker baker, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state) {
        return bucket(null, sprites, state);
    }

    @Override
    public BakedModel bake(ModelBakery bakery, Function<Identifier, TextureAtlasSprite> sprites, ModelState state, VertexFormat format) {
        return bucket(bakery, Models1144.byMaterial(sprites), state);
    }

    private BakedModel bucket(ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state) {
        IModelState1144 forge = States1144.getState(state);
        ModelState root = new net.neoforged.neoforge.client.model.SimpleModelState(States1144.toModern(States1144.apply(forge, Optional.empty()).orElse(null)));
        BakedModel baked = new DynamicBucketModel1182(fluid, flipGas, tint, coverIsMask).bake(new Textures(this), bakery, sprites, root, ItemOverrides.EMPTY,
                Identifier.fromNamespaceAndPath("legacyconnector", "dynbucket"));
        // the display transformations are the state's, about the block's corner; a model its overrides choose for another fluid keeps them
        return new PerspectiveMapWrapper1144(baked, forge);
    }

    /** What a model file would say: the textures, lit from the front like any flat item. */
    private record Textures(ModelDynBucket1144 model) implements IModelConfiguration1182 {
        @Override
        public UnbakedModel getOwnerModel() {
            return model;
        }

        @Override
        public String getModelName() {
            return "dynbucket";
        }

        @Override
        public boolean isTexturePresent(String name) {
            return model.textures.containsKey(name);
        }

        @Override
        public SpriteId resolveTexture(String name) {
            return Models1144.blockMaterial(model.textures.getOrDefault(name, Identifier.withDefaultNamespace("missingno")));
        }

        @Override
        public boolean isShadedInGui() {
            return false;
        }

        @Override
        public boolean isSideLit() {
            return false;
        }

        @Override
        public boolean useSmoothLighting() {
            return true;
        }

        @Override
        public ItemTransforms getCameraTransforms() {
            return ItemTransforms.NO_TRANSFORMS;
        }

        @Override
        public ModelState getCombinedTransform() {
            return null;
        }
    }
}
