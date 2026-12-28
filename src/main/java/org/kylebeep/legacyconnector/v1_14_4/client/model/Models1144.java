package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.cuboid.ItemModelGenerator;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import org.kylebeep.legacyconnector.v1_16_5.client.model.Models1165;
import org.kylebeep.legacyconnector.v1_16_5.client.model.obj.OBJLoader1165;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelGeometry1182;
import org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192;
import org.kylebeep.legacyconnector.v1_19_2.client.model.UnbakedModels1192;

/**
 * Forge 28's unbaked models over Minecraft's: {@code bake} took the vertex format, sprites were asked for by texture name (1.15: by {@code SpriteId}), and
 * {@code IModel} (which Forge patched onto {@code IUnbakedModel}, one type here) could answer a copy of a model with other textures.
 */
public final class Models1144 {
    private Models1144() {}

    /** A mod's model with the Forge 28 {@code bake}. */
    public interface OldBake {
        BakedModel bake(ModelBakery bakery, Function<Identifier, TextureAtlasSprite> sprites, ModelState state, VertexFormat format);
    }

    /** A mod's model that overrides {@code IModel.retexture}. */
    public interface Retexture {
        UnbakedModel retexture(ImmutableMap<String, String> textures);
    }

    /** A mod's model that overrides {@code IModel.process}. */
    public interface Process {
        UnbakedModel process(ImmutableMap<String, String> customData);
    }

    // ------------------------------------------------------------------ sprites by name or by material

    /**
     * A sprite getter that takes a texture name or a {@code SpriteId}: mods hand the getter they were given on to Minecraft's models and back, through types that
     * are erased, so one object serves both sides.
     */
    private record Sprites(Function<Object, TextureAtlasSprite> byName, Function<SpriteId, TextureAtlasSprite> byMaterial)
            implements Function<Object, TextureAtlasSprite> {
        @Override
        public TextureAtlasSprite apply(Object texture) {
            if (texture instanceof SpriteId material) return byMaterial != null ? byMaterial.apply(material) : byName.apply(material.texture());
            return byMaterial != null ? byMaterial.apply(blockMaterial((Identifier) texture)) : byName.apply(texture);
        }
    }

    public static SpriteId blockMaterial(Identifier texture) {
        return new SpriteId(TextureAtlas.LOCATION_BLOCKS, texture);
    }

    /** Minecraft's getter as a 1.14.4 mod's. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Function<Identifier, TextureAtlasSprite> byLocation(Function<SpriteId, TextureAtlasSprite> sprites) {
        return (Function) (((Object) sprites) instanceof Sprites both ? both : new Sprites(null, sprites));
    }

    /** A 1.14.4 mod's getter as Minecraft's. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Function<SpriteId, TextureAtlasSprite> byMaterial(Function<Identifier, TextureAtlasSprite> sprites) {
        return (Function) (((Object) sprites) instanceof Sprites both ? both : new Sprites((Function) sprites, null));
    }

    /** {@code ModelLoader.defaultTextureGetter()}. */
    public static Function<Identifier, TextureAtlasSprite> defaultTextureGetter() {
        return byLocation(Models1165.defaultTextureGetter());
    }

    // ------------------------------------------------------------------ baking

    /** The format a mod's {@code bake} is given. */
    public static VertexFormat format(Object ignored) {
        return DefaultVertexFormat.BLOCK;
    }

    /** The 1.21.1 {@code bake} of a mod's model: its Forge 28 {@code bake}, with this baker as the one its bakery calls reach. */
    public static BakedModel bake(Object self, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> sprites, ModelState state) {
        return Bakery1192.with(baker, () -> ((OldBake) self).bake(Bakery1192.bakeryOf(baker), byLocation(sprites), state, DefaultVertexFormat.BLOCK));
    }

    /** {@code model.bake(bakery, sprites, state, format)} on any model. */
    public static BakedModel callBake(UnbakedModel model, ModelBakery bakery, Function<Identifier, TextureAtlasSprite> sprites, ModelState state,
            VertexFormat format) {
        if (model instanceof OldBake old) return old.bake(bakery, sprites, state, format);
        BakedModel baked = bakeModern(model, bakery, sprites, state);
        ImmutableMap<ItemDisplayContext, TRSRTransformation1144> views = views(model, state);
        return views == null ? baked : new PerspectiveMapWrapper1144(baked, views);
    }

    /**
     * The display transformations of a json model baked with a state that has some of its own: the state's, else the model's (Forge 25's and 28's
     * {@code ModelLoader.VanillaModelWrapper}). Null when the state has none: the baked model knows its own.
     */
    public static ImmutableMap<ItemDisplayContext, TRSRTransformation1144> views(UnbakedModel model, ModelState state) {
        if (!(model instanceof BlockModel block) || state == null) return null;
        IModelState1144 forge = States1144.getState(state);
        for (ItemDisplayContext context : ItemDisplayContext.values()) {
            if (States1144.applyPart(forge, context).isPresent()) return PerspectiveMapWrapper1144.getTransformsWithFallback(forge, block.getTransforms());
        }
        return null;
    }

    /** Minecraft's own bake of a model that is not a mod's: the state's transformation, not its display transformations. */
    public static BakedModel bakeModern(UnbakedModel model, ModelBakery bakery, Function<Identifier, TextureAtlasSprite> sprites, ModelState state) {
        ModelBaker baker = Bakery1192.baker(bakery);
        Function<SpriteId, TextureAtlasSprite> modern = byMaterial(sprites);
        // the bakery itself builds the elements of a flat item model; a model baked by its own method would come out empty
        if (model instanceof BlockModel block && block.getRootModel() == ModelBakery.GENERATION_MARKER) {
            return new ItemModelGenerator().generateBlockModel(modern, block).bake(baker, block, modern, state, false);
        }
        return model.bake(baker, modern, state);
    }

    public static BakedModel callBake(BlockModel model, ModelBakery bakery, Function<Identifier, TextureAtlasSprite> sprites, ModelState state,
            VertexFormat format) {
        return callBake((UnbakedModel) model, bakery, sprites, state, format);
    }

    /** {@code bakery.getBakedModel(location, state, sprites, format)}. */
    public static BakedModel getBakedModel(ModelBakery bakery, Identifier location, ModelState state, Function<Identifier, TextureAtlasSprite> sprites,
            VertexFormat format) {
        return Models1165.getBakedModel(bakery, location, state, byMaterial(sprites));
    }

    /** {@code model.getTextures(modelGetter, errors)} on any model: texture names (1.15: materials). */
    public static Collection<Identifier> getTextures(UnbakedModel model, Function<Identifier, UnbakedModel> modelGetter, Set<String> errors) {
        // a mod's own model answers names here, through the erased type
        Collection<?> found = UnbakedModels1192.callGetMaterials(model, modelGetter, new java.util.HashSet<>());
        Set<Identifier> out = new LinkedHashSet<>();
        for (Object o : found) out.add(o instanceof SpriteId material ? material.texture() : (Identifier) o);
        return out;
    }

    // ------------------------------------------------------------------ IModel

    /** {@code model.retexture(textures)} on any model: a copy with these textures. A value may name another texture ({@code #all}). */
    public static UnbakedModel retexture(UnbakedModel model, ImmutableMap<String, String> textures) {
        if (model instanceof Retexture own) return own.retexture(textures);
        if (!(model instanceof BlockModel block) || textures.isEmpty()) return model;
        return new Child(block, ObjModel1144.textures(textures), null);
    }

    /** {@code model.process(customData)}: only a mod's own model reads it. */
    public static UnbakedModel process(UnbakedModel model, ImmutableMap<String, String> customData) {
        return model instanceof Process own ? own.process(customData) : model;
    }

    public static UnbakedModel smoothLighting(UnbakedModel model, boolean smooth) {
        return model instanceof BlockModel block && block.hasAmbientOcclusion() != smooth ? new Child(block, new HashMap<>(), smooth) : model;
    }

    /** {@code model.gui3d(value)}: Minecraft's models know it from their parents. */
    public static UnbakedModel gui3d(UnbakedModel model, boolean value) {
        return model;
    }

    public static IModelState1144 getDefaultState(UnbakedModel model) {
        return TRSRTransformation1144.identity();
    }

    /** A block model that takes everything it does not say from {@code base}, which need not be a file. */
    static final class Child extends BlockModel {
        private final BlockModel base;

        Child(BlockModel base, Map<String, Either<SpriteId, String>> textures, Boolean ambientOcclusion) {
            super(null, new ArrayList<>(), textures, ambientOcclusion, null, ItemTransforms.NO_TRANSFORMS, base.getOverrides());
            this.base = base;
            this.parent = base;
            this.name = base.name;
        }

        @Override
        public Collection<Identifier> getDependencies() {
            return base.getDependencies();
        }

        @Override
        public void resolveParents(Function<Identifier, UnbakedModel> resolver) {
            base.resolveParents(resolver);
        }
    }

    // ------------------------------------------------------------------ OBJLoader

    /** {@code OBJLoader.INSTANCE.loadModel(location)}: the file as a model with NeoForge's {@code .obj} geometry. */
    public static UnbakedModel loadObj(OBJLoader1165 loader, Identifier location) {
        return new ObjModel1144(location);
    }

    // ------------------------------------------------------------------ geometries (Forge 28's ModelLoaderRegistry2)

    /** A mod's geometry with the Forge 28 {@code bake}. */
    public interface OldGeometryBake {
        BakedModel bake(IModelConfiguration1182 owner, ModelBakery bakery, Function<Identifier, TextureAtlasSprite> sprites, ModelState state,
                VertexFormat format, ItemOverrides overrides);
    }

    /** A mod's geometry with the Forge 28 {@code getTextureDependencies}. */
    public interface OldGeometryTextures {
        Collection<Identifier> getTextureDependencies(IModelConfiguration1182 owner, Function<Identifier, UnbakedModel> modelGetter, Set<String> errors);
    }

    public static BakedModel bakeGeometry(Object self, Object owner, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> sprites,
            ModelState state, ItemOverrides overrides, Identifier location) {
        return ((OldGeometryBake) self).bake((IModelConfiguration1182) owner, bakery, byLocation(sprites), state, DefaultVertexFormat.BLOCK, overrides);
    }

    public static Collection<SpriteId> geometryTextures(Object self, Object owner, Function<Identifier, UnbakedModel> modelGetter,
            Set<Pair<String, String>> errors) {
        List<SpriteId> out = new ArrayList<>();
        for (Identifier texture : ((OldGeometryTextures) self).getTextureDependencies((IModelConfiguration1182) owner, modelGetter, new java.util.HashSet<>())) {
            out.add(blockMaterial(texture));
        }
        return out;
    }

    /** {@code geometry.bake(owner, bakery, sprites, state, format, overrides)} on any geometry. */
    public static BakedModel callBakeGeometry(IModelGeometry1182<?> geometry, IModelConfiguration1182 owner, ModelBakery bakery,
            Function<Identifier, TextureAtlasSprite> sprites, ModelState state, VertexFormat format, ItemOverrides overrides) {
        if (geometry instanceof OldGeometryBake old) return old.bake(owner, bakery, sprites, state, format, overrides);
        return geometry.bake(owner, bakery, byMaterial(sprites), state, overrides, Identifier.withDefaultNamespace("missingno"));
    }

    public static Collection<Identifier> callGeometryTextures(IModelGeometry1182<?> geometry, IModelConfiguration1182 owner,
            Function<Identifier, UnbakedModel> modelGetter, Set<String> errors) {
        if (geometry instanceof OldGeometryTextures old) return old.getTextureDependencies(owner, modelGetter, errors);
        Set<Identifier> out = new LinkedHashSet<>();
        for (SpriteId material : geometry.getTextures(owner, modelGetter, new java.util.HashSet<>())) out.add(material.texture());
        return out;
    }

    /** {@code owner.resolveTexture(name)}: the texture's name. */
    public static String resolveTexture(IModelConfiguration1182 owner, String name) {
        return owner.resolveTexture(name).texture().toString();
    }

    /** Forge 28's {@code ModelLoaderRegistry2.FILESYSTEM_PATH_TO_RESLOC}: a texture named by the path of its file. */
    private static final java.util.regex.Pattern FILE_PATH = java.util.regex.Pattern.compile(
            "(?:.*[\\\\/]assets[\\\\/](?<namespace>[a-z_-]+)[\\\\/]textures[\\\\/])?(?<path>[a-z_\\\\/-]+)\\.png");

    /**
     * Forge 28's {@code ModelLoaderRegistry2.resolveTexture(texture, owner)}: no name is the white texture, a {@code #name} is the model's texture (asked
     * with its {@code #}), a file path is the texture of that file, anything else the texture of that name.
     */
    public static Identifier resolveTexture(String texture, IModelConfiguration1182 owner) {
        if (texture == null) return Identifier.parse("forge:white");
        if (texture.startsWith("#")) return Identifier.parse(resolveTexture(owner, texture));
        java.util.regex.Matcher file = FILE_PATH.matcher(texture);
        if (!file.matches()) return Identifier.parse(texture);
        String namespace = file.group("namespace");
        String path = file.group("path").replace("\\", "/");
        return namespace != null ? Identifier.fromNamespaceAndPath(namespace, path) : Identifier.parse(path);
    }

    /** {@code owner.getCombinedState()}. */
    public static IModelState1144 getCombinedState(IModelConfiguration1182 owner) {
        return States1144.getState(owner.getCombinedTransform());
    }
}
