package org.kylebeep.legacyconnector.v1_12_2.client;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;
import org.kylebeep.legacyconnector.v1_12_2.Assets1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * Bakes the looks of {@link Assets1122.StateLooks} when they are asked for: the block states of 1.12 beyond their block's metadata, of blocks with so many
 * that baking all of them with the resources would take the memory of a whole pack. The bake is the game's (ModelBakery): the same model files, the
 * same readers, the sprites of the same atlas. Each look is baked once and kept, its parts are shared by all looks; everything goes with the
 * next bake. Chunks are meshed on many threads: a look two of them want at once may be baked twice, and all get the one that was kept. No lock is held
 * while a look is built, since it asks the mod's block for its render layer.
 */
final class StateLooks1122 {
    private static volatile StateLooks1122 current = new StateLooks1122(Map.of(), material -> null, file -> null);

    /** One {@code null} for the maps. */
    private static final Object NONE = new Object();
    private static final ItemModelGenerator FLAT = new ItemModelGenerator();

    private record Part(ResourceLocation model, com.mojang.math.Transformation rotation, boolean uvLocked) {}

    private final Map<Block, OfBlock> blocks = new IdentityHashMap<>();
    private final Function<Material, TextureAtlasSprite> sprites;
    /** The text of a file of the game's resources, or null. */
    private final Function<ResourceLocation, String> resources;
    private final Map<Part, BakedModel> parts = new ConcurrentHashMap<>();
    /**
     * The texts of the model files of the game's resources. Not the parsed models: the game's FaceBakery writes to a face's texture coordinates while it
     * bakes it and puts them back after, so a parsed model is for one thread only.
     */
    private final Map<ResourceLocation, String> read = new ConcurrentHashMap<>();

    StateLooks1122(Map<Block, Assets1122.StateLooks> looks, Function<Material, TextureAtlasSprite> sprites, Function<ResourceLocation, String> resources) {
        this.sprites = sprites;
        this.resources = resources;
        looks.forEach((block, of) -> blocks.put(block, new OfBlock(of)));
    }

    /** A new bake: nothing built with the atlas and the files before it is used again. */
    static void begin(Function<Material, TextureAtlasSprite> sprites) {
        begin(Assets1122.stateLooks(), sprites, StateLooks1122::resource);
    }

    static void begin(Map<Block, Assets1122.StateLooks> looks, Function<Material, TextureAtlasSprite> sprites, Function<ResourceLocation, String> resources) {
        current = new StateLooks1122(looks, sprites, resources);
    }

    /** The looks of a block that are built when they are asked for, or null when it has none. */
    static OfBlock of(Block block) {
        return current.blocks.get(block);
    }

    private static String resource(ResourceLocation file) {
        var found = Minecraft.getInstance().getResourceManager().getResource(file);
        if (found.isEmpty()) return null;
        try (var in = found.get().open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /** The looks of one block in one bake. */
    final class OfBlock {
        private final Assets1122.StateLooks looks;
        private final Map<IBlockState, Object> baked = new ConcurrentHashMap<>();

        private OfBlock(Assets1122.StateLooks looks) {
            this.looks = looks;
        }

        /** The model of a state, or null when it is drawn by the model of its metadata. */
        BakedModel look(IBlockState asked) {
            IBlockState state = StatesBridge1122.canonical(asked);
            if (state == null) return null;
            Object known = baked.get(state);
            if (known == null) {
                BakedModel made = null;
                try {
                    var look = looks.look(state);
                    if (look != null) made = bake(look);
                } catch (RuntimeException | LinkageError e) {
                    RenderErrors1122.report("building the look of " + looks.id() + " as " + state, e);
                }
                known = made == null ? NONE : made;
                Object other = baked.putIfAbsent(state, known);
                if (other != null) known = other;
            }
            return known == NONE ? null : (BakedModel) known;
        }

        /** Whether any look, built or not, may show one of the sprites. */
        boolean mayShow(Set<TextureAtlasSprite> sprites) {
            Set<String> names = new HashSet<>();
            for (String texture : looks.textures()) names.add(folder(named(texture)));
            for (TextureAtlasSprite sprite : sprites) {
                ResourceLocation name = sprite.contents().name();
                if (names.contains(folder(name.toString())) || looks.gameModels() && name.getNamespace().equals("minecraft")) return true;
            }
            return false;
        }

        /** How many looks were built. */
        int built() {
            return baked.size();
        }
    }

    /** The name the atlas has for a texture as a model file writes it: "blocks/stone" is the game's, as for the bakery. */
    private static String named(String texture) {
        int colon = texture.indexOf(':');
        return (colon < 0 ? "minecraft" : UnitIds1122.namespace(texture.substring(0, colon))) + ":" + Ids.normalizePath(texture.substring(colon + 1));
    }

    /** A texture's name with the folder's name of today, which a model may write either way. */
    private static String folder(String texture) {
        return texture.replaceFirst(":blocks/", ":block/").replaceFirst(":items/", ":item/");
    }

    private BakedModel bake(Assets1122.StateLooks.Look look) {
        Baker baker = new Baker(look.files());
        UnbakedModel model = baker.getModel(look.model());
        if (model == baker.missing) return null;
        model.resolveParents(baker::getModel);
        return baker.bake(look.model(), BlockModelRotation.X0_Y0);
    }

    /** The game's ModelBakerImpl for one look: the unbaked models are its own (reading their parents and baking write to them), the baked parts are shared. */
    private final class Baker implements ModelBaker {
        private final Map<String, Supplier<byte[]>> files;
        private final Map<ResourceLocation, UnbakedModel> own = new HashMap<>();
        private final UnbakedModel missing = parse(ModelBakery.MISSING_MODEL_LOCATION, ModelBakery.MISSING_MODEL_MESH);

        Baker(Map<String, Supplier<byte[]>> files) {
            this.files = files;
        }

        @Override
        public UnbakedModel getModel(ResourceLocation name) {
            UnbakedModel model = own.get(name);
            if (model != null) return model;
            try {
                model = load(name);
            } catch (IOException | RuntimeException e) {
                RenderErrors1122.report("reading the model " + name, e);
                model = missing;
            }
            own.put(name, model);
            return model;
        }

        private UnbakedModel load(ResourceLocation name) throws IOException {
            switch (name.getPath()) {
                case "builtin/generated" -> {
                    return ModelBakery.GENERATION_MARKER;
                }
                case "builtin/entity" -> {
                    return ModelBakery.BLOCK_ENTITY_MARKER;
                }
                case "builtin/missing" -> {
                    return missing;
                }
                default -> {}
            }
            // made for this look, or changed by the pack and then the game's file too
            Supplier<byte[]> file = files.get("assets/" + name.getNamespace() + "/models/" + name.getPath() + ".json");
            String text = file != null ? new String(file.get(), StandardCharsets.UTF_8) : read.computeIfAbsent(ModelBakery.MODEL_LISTER.idToFile(name), resources);
            if (text == null) throw new FileNotFoundException(name.toString());
            return parse(name, text);
        }

        @Override
        public UnbakedModel getTopLevelModel(ModelResourceLocation location) {
            return null;
        }

        @Override
        public Function<Material, TextureAtlasSprite> getModelTextureGetter() {
            return sprites;
        }

        @Override
        public BakedModel bake(ResourceLocation name, ModelState state) {
            return bake(name, state, sprites);
        }

        @Override
        public BakedModel bake(ResourceLocation name, ModelState state, Function<Material, TextureAtlasSprite> getter) {
            Part part = new Part(name, state.getRotation(), state.isUvLocked());
            BakedModel known = parts.get(part);
            if (known != null) return known;
            BakedModel made = bakeUncached(getModel(name), state, getter);
            if (made == null) return null;
            known = parts.putIfAbsent(part, made);
            return known == null ? made : known;
        }

        @Override
        public BakedModel bakeUncached(UnbakedModel model, ModelState state, Function<Material, TextureAtlasSprite> getter) {
            if (model instanceof BlockModel json && json.getRootModel() == ModelBakery.GENERATION_MARKER) {
                return FLAT.generateBlockModel(getter, json).bake(this, json, getter, state, false);
            }
            return model.bake(this, getter, state);
        }
    }

    private static BlockModel parse(ResourceLocation name, String text) {
        BlockModel model = BlockModel.fromStream(new StringReader(text));
        model.name = name.toString();
        return model;
    }

    /** A look by its 1.12 name, as ModelBakeEvent's registry gives it: built when it is first asked for anything. */
    static final class Named implements BakedModel {
        private final OfBlock looks;
        private final IBlockState state;
        private final Supplier<BakedModel> ofMeta;
        private volatile BakedModel model;

        Named(OfBlock looks, IBlockState state, Supplier<BakedModel> ofMeta) {
            this.looks = looks;
            this.state = state;
            this.ofMeta = ofMeta;
        }

        BakedModel model() {
            BakedModel known = model;
            if (known == null) {
                known = looks.look(state);
                if (known == null) known = ofMeta.get();
                model = known;
            }
            return known;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            return model().getQuads(state, side, rand);
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType type) {
            return model().getQuads(state, side, rand, data, type);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return model().useAmbientOcclusion();
        }

        @Override
        public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType type) {
            return model().useAmbientOcclusion(state, data, type);
        }

        @Override
        public boolean isGui3d() {
            return model().isGui3d();
        }

        @Override
        public boolean usesBlockLight() {
            return model().usesBlockLight();
        }

        @Override
        public boolean isCustomRenderer() {
            return model().isCustomRenderer();
        }

        @Override
        @SuppressWarnings("deprecation")
        public TextureAtlasSprite getParticleIcon() {
            return model().getParticleIcon();
        }

        @Override
        public TextureAtlasSprite getParticleIcon(ModelData data) {
            return model().getParticleIcon(data);
        }

        @Override
        @SuppressWarnings("deprecation")
        public ItemTransforms getTransforms() {
            return model().getTransforms();
        }

        @Override
        public ItemOverrides getOverrides() {
            return model().getOverrides();
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack pose, boolean leftHand) {
            return model().applyTransform(context, pose, leftHand);
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            return model().getModelData(level, pos, state, data);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            return model().getRenderTypes(state, rand, data);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return model().getRenderTypes(stack, fabulous);
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return model().getRenderPasses(stack, fabulous);
        }
    }
}
