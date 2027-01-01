package legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model;

import com.google.common.base.Joiner;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.ITransformation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 1.12.2 model bakery: its public constants and the item variant registration (the game's own model bakery bakes the models). */
public class ModelBakery {
    public static final ModelResourceLocation MODEL_MISSING = new ModelResourceLocation("builtin/missing", "missing");
    protected static final Logger LOGGER = LogManager.getLogger();
    protected static final Joiner JOINER = Joiner.on(" -> ");
    /** The marker parent of generated item models (item/generated). */
    public static final ModelBlock MODEL_GENERATED = mcc$marker("generation marker");
    /** The marker parent of models drawn by a tile entity item renderer (builtin/entity). */
    public static final ModelBlock MODEL_ENTITY = mcc$marker("block entity marker");
    /** The face bakery json models are baked with (mods replace it by reflection to add data to the quads: AE2's light maps). */
    protected FaceBakery faceBakery = new FaceBakery();
    /** The baked models by location; the game's own model manager holds the real ones (see ModelManager.getModel). */
    protected final legacyconnector.v1_12_2.net.minecraft.util.registry.RegistrySimple<ModelResourceLocation, IBakedModel> bakedRegistry =
            new legacyconnector.v1_12_2.net.minecraft.util.registry.RegistrySimple<>();
    /** The client's resources and block model shapes (Forge's model loaders read models and blockstates through them). */
    protected final legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManager;
    /** The block atlas the models' sprites come from. */
    protected final TextureMap textureMap;
    protected final legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelShapes blockModelShapes;
    /**
     * The sprites of the models by texture name ("missingno" for the missing one). 1.12.2 filled it with the textures of every model it loaded; here
     * the game loads the models, so a name that was not put is looked up in the atlas.
     */
    protected final java.util.Map<ResourceLocation, TextureAtlasSprite> sprites = new java.util.HashMap<>() {
        @Override
        public TextureAtlasSprite get(Object key) {
            TextureAtlasSprite own = super.get(key);
            if (own != null || !(key instanceof ResourceLocation name) || textureMap == null) return own;
            return "missingno".equals(name.getPath()) ? textureMap.getMissingSprite() : textureMap.getTextureExtry(name.toString());
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }
    };

    public ModelBakery(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManagerIn, TextureMap textureMapIn,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelShapes blockModelShapesIn) {
        resourceManager = resourceManagerIn;
        textureMap = textureMapIn;
        blockModelShapes = blockModelShapesIn;
    }

    /** The game's own resources, atlas and shapes (not a 1.12.2 constructor). */
    public ModelBakery() {
        this(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager(), TextureMap.mcc$blocks(),
                ModelManager.mcc$instance().getBlockModelShapes());
    }

    private IBakedModel bakeModel(ModelBlock modelBlockIn, ModelRotation modelRotationIn, boolean uvLocked) {
        return bakeModel(modelBlockIn, (ITransformation) modelRotationIn, uvLocked);
    }

    /** Bakes a json model whose parents are linked, with the sprites of {@link #sprites}; null for one without elements (an item model of layers). */
    protected IBakedModel bakeModel(ModelBlock modelBlockIn, ITransformation modelRotationIn, boolean uvLocked) {
        TextureAtlasSprite particle = sprites.get(new ResourceLocation(modelBlockIn.resolveTextureName("particle")));
        SimpleBakedModel.Builder builder = new SimpleBakedModel.Builder(modelBlockIn, modelBlockIn.createOverrides()).setTexture(particle);
        if (modelBlockIn.getElements().isEmpty()) return null;
        for (BlockPart part : modelBlockIn.getElements()) {
            for (var side : part.mapFaces.entrySet()) {
                BlockPartFace face = side.getValue();
                TextureAtlasSprite sprite = sprites.get(new ResourceLocation(modelBlockIn.resolveTextureName(face.texture)));
                BakedQuad quad = makeBakedQuad(part, face, sprite, side.getKey(), modelRotationIn, uvLocked);
                // turned by other than quarter turns a face is on no side of the block any more
                if (face.cullFace != null && legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation.isInteger(modelRotationIn.getMatrix())) {
                    builder.addFaceQuad(modelRotationIn.rotate(face.cullFace), quad);
                } else {
                    builder.addGeneralQuad(quad);
                }
            }
        }
        return builder.makeBakedModel();
    }

    private BakedQuad makeBakedQuad(BlockPart part, BlockPartFace face, TextureAtlasSprite sprite, EnumFacing side, ModelRotation rotation, boolean uvLocked) {
        return makeBakedQuad(part, face, sprite, side, (ITransformation) rotation, uvLocked);
    }

    /** One face of a model's element as a quad. */
    protected BakedQuad makeBakedQuad(BlockPart part, BlockPartFace face, TextureAtlasSprite sprite, EnumFacing side, ITransformation rotation, boolean uvLocked) {
        return faceBakery.makeBakedQuad(part.positionFrom, part.positionTo, face, sprite, side, rotation, part.partRotation, uvLocked, part.shade);
    }

    private static ModelBlock mcc$marker(String name) {
        ModelBlock model;
        try {
            model = ModelBlock.deserialize("{\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"faces\":{\"down\":{\"uv\":[0,0,16,16],\"texture\":\"\"}}}]}");
        } catch (RuntimeException e) {
            model = new ModelBlock(null, new java.util.ArrayList<>(), new java.util.HashMap<>(), true, true, ItemCameraTransforms.DEFAULT, new java.util.ArrayList<>());
        }
        model.name = name;
        return model;
    }

    private static final java.util.Map<String, String> BUILT_IN_MODELS = java.util.Map.of("missing",
            "{    'textures': {       'particle': 'missingno',       'missingno': 'missingno'    },    'elements': [         {  'from': [ 0, 0, 0 ],            'to': [ 16, 16, 16 ],            'faces': {                'down':  { 'uv': [ 0, 0, 16, 16 ], 'cullface': 'down', 'texture': '#missingno' },                'up':    { 'uv': [ 0, 0, 16, 16 ], 'cullface': 'up', 'texture': '#missingno' },                'north': { 'uv': [ 0, 0, 16, 16 ], 'cullface': 'north', 'texture': '#missingno' },                'south': { 'uv': [ 0, 0, 16, 16 ], 'cullface': 'south', 'texture': '#missingno' },                'west':  { 'uv': [ 0, 0, 16, 16 ], 'cullface': 'west', 'texture': '#missingno' },                'east':  { 'uv': [ 0, 0, 16, 16 ], 'cullface': 'east', 'texture': '#missingno' }            }        }    ]}".replace('\'', '"'));

    /** Reads a model file as 1.12.2 did, from the text the mod wrote. Here only a mod's code in the reader has it called (ModelLoaderRegistry). */
    protected ModelBlock loadModel(ResourceLocation location) throws java.io.IOException {
        java.io.Reader reader = null;
        legacyconnector.v1_12_2.net.minecraft.client.resources.IResource iresource = null;
        try {
            String s = location.getPath();
            if ("builtin/generated".equals(s)) return MODEL_GENERATED;
            if ("builtin/entity".equals(s)) return MODEL_ENTITY;
            if (s.startsWith("builtin/")) {
                String s1 = BUILT_IN_MODELS.get(s.substring("builtin/".length()));
                if (s1 == null) throw new java.io.FileNotFoundException(location.toString());
                reader = new java.io.StringReader(s1);
            } else {
                iresource = resourceManager.getResource(getModelLocation(location));
                reader = new java.io.InputStreamReader(iresource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8);
            }
            ModelBlock lvt_5_2_ = ModelBlock.deserialize(reader);
            lvt_5_2_.name = location.toString();
            return lvt_5_2_;
        } finally {
            org.apache.commons.io.IOUtils.closeQuietly(reader);
            org.apache.commons.io.IOUtils.closeQuietly(iresource);
        }
    }

    /** Where the file of a model is; Forge's model loader takes a name that gives the folder already as it is. */
    protected ResourceLocation getModelLocation(ResourceLocation location) {
        String path = location.getPath();
        return new ResourceLocation(location.getNamespace(), (path.startsWith("models/") ? path : "models/" + path) + ".json");
    }

    /** The names of the models an item can show: the ones registered for it, else its own name. */
    protected java.util.List<String> getVariantNames(Item stack) {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (ResourceLocation name : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$itemVariants(stack)) names.add(name.toString());
        return names.isEmpty() ? java.util.Collections.singletonList(String.valueOf(stack.getRegistryName())) : names;
    }

    /** Where the model file of such a name is. */
    protected ResourceLocation getItemLocation(String location) {
        ResourceLocation name = new ResourceLocation(location.replaceAll("#.*", ""));
        return new ResourceLocation(name.getNamespace(), "item/" + name.getPath());
    }

    /** 1.8's form, by name. */
    public static void addVariantName(Item item, String... names) {
        for (String name : names) if (name != null) registerItemVariants(item, new ResourceLocation(name));
    }

    public static void registerItemVariants(Item item, ResourceLocation... names) {
        legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.registerItemVariants(item, names);
    }

    /**
     * 1.12.2's private maps of the models it had read and of the variants of the blockstates by model location. The game reads and bakes the models itself, so
     * they hold what a mod registers ({@link #registerVariant}) or puts in.
     */
    private final java.util.Map<ResourceLocation, ModelBlock> models = new java.util.LinkedHashMap<>();
    private final java.util.Map<ModelResourceLocation, VariantList> variants = new java.util.LinkedHashMap<>();

    protected void registerVariant(ModelBlockDefinition blockstateDefinition, ModelResourceLocation location) {
        try {
            variants.put(location, blockstateDefinition.getVariant(location.getVariant()));
        } catch (RuntimeException e) {
            if (!blockstateDefinition.hasMultipartData()) LOGGER.warn("Unable to load variant: {} from {}", location.getVariant(), location);
        }
    }
}
