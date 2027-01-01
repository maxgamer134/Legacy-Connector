package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;

/**
 * Forge 1.12.2 model registry. Models come from the mods' custom loaders ({@link #registerLoader}) when one accepts the location;
 * every other location (json and blockstate models) is the model the game baked under it, whose {@link IModel#bake} returns that baked
 * model. Plain model locations asked for here are also given to the game as standalone models, so they are baked from the next resource
 * reload on.
 */
public class ModelLoaderRegistry {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Models1122");
    private static final Map<ResourceLocation, IModel> CACHE = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> REQUESTED = ConcurrentHashMap.newKeySet();
    /** Blockstate variants asked for here ({@code techguns:grenadelauncher_1#inventory}): some name a file no block or item owns (Assets1122.orphanModel). */
    private static final Set<ModelResourceLocation> REQUESTED_VARIANTS = ConcurrentHashMap.newKeySet();
    private static final IModel MISSING = new GameModel(null);

    public static void registerLoader(ICustomModelLoader loader) {
        if (loader == null) return;
        ClientRegistrations1122.addModelLoader(loader);
        try {
            if (legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager()
                    instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.IReloadableResourceManager manager) {
                manager.registerReloadListener(loader);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Could not register the model loader {} for resource reloads: {}", loader.getClass().getName(), e.toString());
        }
    }

    public static boolean loaded(ResourceLocation location) {
        return CACHE.containsKey(location);
    }

    /** The custom loader that accepts a location, or null. */
    public static ICustomModelLoader mcc$loaderFor(ResourceLocation location) {
        for (Object o : ClientRegistrations1122.modelLoaders()) {
            if (!(o instanceof ICustomModelLoader loader)) continue;
            try {
                if (loader.accepts(location)) return loader;
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Model loader {} failed on {}: {}", loader.getClass().getName(), location, e.toString());
            }
        }
        return mcc$readerMakes(location) ? ModelLoader.VanillaLoader.INSTANCE : null;
    }

    /** What the game's reader of model files made of a file, by its location under models/: kept until the next load. */
    private static final Map<ResourceLocation, java.util.Optional<IModel>> READ = new ConcurrentHashMap<>();
    private static volatile Boolean readerMixed;

    /** Whether a mod's mixin sits in the game's reader of model files. Such a mod registers no loader; free for everyone else. */
    public static boolean mcc$readerMixed() {
        Boolean known = readerMixed;
        if (known == null) {
            readerMixed = known = net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && (
                    org.kylebeep.legacyconnector.v1_12_2.client.MixedIn1122.in(
                            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock.Deserializer.class, "deserialize")
                    || org.kylebeep.legacyconnector.v1_12_2.client.MixedIn1122.in(ModelLoader.VanillaLoader.class, "loadModel"));
        }
        return known;
    }

    /** Whether the mod's code in the reader makes a model of its own of a file, and not the game's plain one. */
    public static boolean mcc$readerMakes(ResourceLocation location) {
        return mcc$readerMixed() && !(location instanceof ModelResourceLocation) && location.getPath().startsWith("models/") && read(location).isPresent();
    }

    private static java.util.Optional<IModel> read(ResourceLocation location) {
        java.util.Optional<IModel> known = READ.get(location);
        if (known != null) return known;
        IModel made = null;
        try {
            IModel model = ModelLoader.VanillaLoader.INSTANCE.loadModel(location);
            if (!(model instanceof ModelLoader.VanillaModelWrapper) && !(model instanceof GameModel)) made = model;
        } catch (java.io.IOException e) {
            LOG.debug("No model file {}", location); // the game's loader says what is missing
        } catch (Exception | LinkageError e) {
            LOG.error("A mod's reader of model files failed on {}", location, e);
        }
        known = java.util.Optional.ofNullable(made);
        READ.put(location, known);
        return known;
    }

    public static IModel getModel(ResourceLocation location) throws Exception {
        // Legacy variant deserializers can qualify builtin/generated as a block model.
        // It is the same generated-item marker, not a models/block JSON file.
        if (!(location instanceof ModelResourceLocation) && "minecraft".equals(location.getNamespace())
                && "block/builtin/generated".equals(location.getPath())) {
            location = new ResourceLocation("minecraft", "builtin/generated");
        }
        IModel cached = CACHE.get(location);
        if (cached != null) return cached;
        // Forge showed custom loaders the actual location of a plain model name: the json under models/ (Tinkers' Construct reads item/parts/x.tmat
        // as models/item/parts/x.tmat.json)
        ResourceLocation actual = location instanceof ModelResourceLocation || location.getPath().startsWith("models/") || location.getPath().startsWith("builtin/")
                ? location : new ResourceLocation(location.getNamespace(), "models/" + location.getPath());
        ICustomModelLoader loader = mcc$loaderFor(actual);
        IModel model;
        if (loader == null && isForgeFluid(actual)) {
            // Forge's own loader of "forge:fluid" / "forge:block/fluid" (a blockstate's fluid layer: The Betweenlands' underwater reeds); the custom data
            // picks the fluid. It is not a mod loader, so without this the location became a json model that is not there: a cube of the missing texture.
            model = ModelFluid.WATER;
        } else if (loader == null && mcc$isForgeBucket(actual)) {
            // Forge's own loader of "forge:forgebucket" (a blockstate's variant for a mod's fluid container); retexture and the custom data set it up
            model = ModelDynBucket.MODEL;
        } else if (loader != null) {
            // Forge made its model loader before it loaded any model; mods read VanillaLoader's private field for it (AE2's light-mapped models)
            if (net.minecraft.client.Minecraft.getInstance() != null) ModelLoader.VanillaLoader.INSTANCE.getLoader();
            try {
                model = loader == ModelLoader.VanillaLoader.INSTANCE ? read(actual).orElse(null) : loader.loadModel(actual);
            } catch (Exception e) {
                throw new LoaderException(String.format("Exception loading model %s with loader %s, skipping", location, loader), e);
            }
            if (model == getMissingModel()) throw new LoaderException(String.format("Loader %s returned missing model while loading model %s", loader, location));
            if (model == null) throw new LoaderException(String.format("Loader %s returned null while loading model %s", loader, location));
        } else if (location instanceof ModelResourceLocation variant
                && (model = org.kylebeep.legacyconnector.v1_12_2.client.OrphanVariants1122.loaderModel(variant)) != null) {
            // a blockstate variant whose model is one of a mod's loader
        } else {
            model = mcc$gameModel(location);
        }
        CACHE.put(location, model);
        return model;
    }

    /** The json (or blockstate) model the game bakes under a location, whether or not a custom loader accepts it. */
    static IModel mcc$gameModel(ResourceLocation location) {
        if (location instanceof ModelResourceLocation variant) {
            REQUESTED_VARIANTS.add(variant);
        } else {
            // custom loaders see "models/x", the game knows the model as "x"
            if (location.getPath().startsWith("models/")) location = new ResourceLocation(location.getNamespace(), location.getPath().substring("models/".length()));
            REQUESTED.add(location);
            if (mcc$readerMixed()) {
                IModel wrapped = mcc$wrapped(location);
                if (wrapped != null) return wrapped;
            }
        }
        return new GameModel(location);
    }

    /**
     * A json model of the game's as the instance of {@code VanillaModelWrapper} it was: a mod whose models are read by its own code in the reader looks at the class
     * of their parents, and at the marker models themselves. Everything asked of it is answered by the model the game bakes. Null without such a file.
     */
    private static IModel mcc$wrapped(ResourceLocation location) {
        ModelLoader loader = ModelLoader.VanillaLoader.INSTANCE.getLoader();
        if (location.getPath().startsWith("builtin/")) {
            var marker = switch (location.getPath()) {
                case "builtin/generated" -> legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBakery.MODEL_GENERATED;
                case "builtin/entity" -> legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBakery.MODEL_ENTITY;
                default -> null;
            };
            return marker == null ? null : new WrappedGameModel(loader, location, marker, new GameModel(location));
        }
        GameModel game = new GameModel(location);
        var json = game.asVanillaModel().orElse(null);
        return json == null ? null : new WrappedGameModel(loader, location, json, game);
    }

    /**
     * A model a block state names, for a hook that reads the table of all of them ({@code StateModels1122}): a mod loader's, else the json file as Forge's
     * wrapper of it. Not kept and not asked of the game, which would bake each of them once more.
     */
    public static IModel mcc$ofState(ResourceLocation at) throws Exception {
        if (mcc$loaderFor(new ResourceLocation(at.getNamespace(), "models/" + at.getPath())) != null) return getModel(at);
        GameModel game = new GameModel(at);
        var json = game.asVanillaModel().orElse(null);
        if (json == null) return game;
        return new WrappedGameModel(ModelLoader.VanillaLoader.INSTANCE.getLoader(), at, org.kylebeep.legacyconnector.v1_12_2.client.StateModels1122.oldParents(json), game);
    }

    private static IModel ofGame(IModel model) {
        return model instanceof WrappedGameModel wrapped ? wrapped.game : model;
    }

    /** See {@link #mcc$wrapped}. */
    private static final class WrappedGameModel extends ModelLoader.VanillaModelWrapper {
        private final GameModel game;

        WrappedGameModel(ModelLoader loader, ResourceLocation location, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock json, GameModel game) {
            loader.super(location, json, false, null);
            this.game = game;
        }

        @Override
        public java.util.Optional<? extends legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IClip> getClip(String name) {
            return game.getClip(name);
        }

        @Override
        public java.util.Collection<ResourceLocation> getDependencies() {
            return game.getDependencies();
        }

        @Override
        public java.util.Collection<ResourceLocation> getTextures() {
            return game.getTextures();
        }

        @Override
        public IModel retexture(com.google.common.collect.ImmutableMap<String, String> textures) {
            return textures.isEmpty() ? this : of(game.retexture(textures), textures);
        }

        @Override
        public IModel uvlock(boolean value) {
            return value ? of(game.uvlock(true), com.google.common.collect.ImmutableMap.of()) : this;
        }

        /** Forge's wrapper answered another wrapper to both. */
        private IModel of(IModel changed, com.google.common.collect.ImmutableMap<String, String> textures) {
            var json = asVanillaModel().orElse(null);
            return changed instanceof GameModel model && json != null ? new WrappedGameModel(ModelLoader.VanillaLoader.INSTANCE.getLoader(), model.location,
                    textures.isEmpty() ? json : json.mcc$retextured(textures), model) : changed;
        }

        @Override
        public IBakedModel bake(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> getter) {
            return game.bake(state, format, getter);
        }
    }

    /** Whether Forge's ModelDynBucket.LoaderDynBucket accepted a location: namespace "forge", a path holding "forgebucket". */
    public static boolean mcc$isForgeBucket(ResourceLocation location) {
        return !(location instanceof ModelResourceLocation) && "forge".equals(location.getNamespace()) && location.getPath().contains("forgebucket");
    }

    private static boolean isForgeFluid(ResourceLocation location) {
        if (!"forge".equals(location.getNamespace()) || location instanceof ModelResourceLocation) return false;
        String path = location.getPath();
        return path.equals("fluid") || path.equals("models/block/fluid") || path.equals("models/block/fluid.json") || path.equals("models/fluid");
    }

    public static IModel getModelOrMissing(ResourceLocation location) {
        try {
            return getModel(location);
        } catch (Exception e) {
            return getMissingModel();
        }
    }

    public static IModel getModelOrLogError(ResourceLocation location, String error) {
        try {
            return getModel(location);
        } catch (Exception e) {
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLLog.log.error(error, e);
            return getMissingModel(location, e);
        }
    }

    public static IModel getMissingModel() {
        return MISSING;
    }

    /** Forge's private answer for a model that failed (mixins of mods call it). Forge drew the model's name into the cube; here it is the plain one. */
    private static IModel getMissingModel(ResourceLocation location, Throwable cause) {
        return getMissingModel();
    }

    /** Forge's animation state machine of an {@code asms/*.json} file; one that cannot be read is logged and answered by one that stands still. */
    public static legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IAnimationStateMachine loadASM(ResourceLocation location,
            com.google.common.collect.ImmutableMap<String, legacyconnector.v1_12_2.net.minecraftforge.common.animation.ITimeValue> customParameters) {
        try (java.io.Reader reader = new java.io.InputStreamReader(
                legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureUtil.open(location), java.nio.charset.StandardCharsets.UTF_8)) {
            return legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.AnimationStateMachine.mcc$read(reader, customParameters,
                    (model, clip) -> getModelOrMissing(model).getClip(clip));
        } catch (java.io.IOException | com.google.gson.JsonParseException e) {
            LOG.error("Exception loading Animation State Machine {}, skipping", location, e);
            return legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.AnimationStateMachine.getMissing();
        }
    }

    /** {@code still} answering animations when {@code model} is a json model with joints; else {@code still} itself. */
    public static IBakedModel mcc$animated(IModel model, IModelState rest, IBakedModel still, VertexFormat format,
            Function<ResourceLocation, TextureAtlasSprite> getter) {
        var joints = ofGame(model) instanceof GameModel game ? game.jointed() : null;
        return joints == null ? still : new AnimatedModel1122(still, joints, rest, format, getter);
    }

    /**
     * The animation overrides of the json model an item's location names (its model file, or the model of its blockstate variant), or null when
     * that has no joints.
     */
    public static legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.AnimationItemOverrideList mcc$itemAnimation(
            ModelResourceLocation location, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> getter) {
        IModel model = new GameModel(location);
        IModelState rest = null;
        if (((GameModel) model).itemFile() == null) {
            var variant = org.kylebeep.legacyconnector.v1_12_2.client.OrphanVariants1122.jsonModel(location);
            if (variant == null) return null;
            model = variant.getLeft();
            rest = variant.getRight();
        }
        var joints = model instanceof GameModel game ? game.jointed() : null;
        if (joints == null || !joints.mcc$jointed()) return null;
        return new legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.AnimationItemOverrideList(joints,
                rest == null ? legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation.identity() : rest, format, getter,
                com.google.common.collect.ImmutableList.of());
    }

    /** Forgets loaded models (resources were reloaded). */
    public static void clearModelCache(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager manager) {
        CACHE.clear();
        READ.clear();
        org.kylebeep.legacyconnector.v1_12_2.client.OrphanVariants1122.clear();
        org.kylebeep.legacyconnector.v1_12_2.client.AnimatedVariants1122.clear();
    }

    /** Plain model locations mods asked for, to be baked by the game as standalone models. */
    public static Set<ResourceLocation> mcc$requested() {
        return java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(REQUESTED)); // not Set.copyOf: see ModelLoader.mcc$itemVariants
    }

    /**
     * Those of {@link #mcc$requested} that have a model file. A mod's model may name a blockstate file as its dependency without a variant (a wizard's
     * bookshelves): Forge answered the missing model without a word, the game would report the missing file.
     */
    public static Set<ResourceLocation> mcc$requestedFiles(net.minecraft.server.packs.resources.ResourceManager resources) {
        Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
        for (ResourceLocation location : mcc$requested()) {
            String path = location.getPath();
            if (path.startsWith("builtin/") || resources.getResource(location.mcc$modern().withPath("models/" + path + ".json")).isPresent()) out.add(location);
            else LOG.debug("No model file for {}, which a mod's model names", location);
        }
        return out;
    }

    public static Set<ModelResourceLocation> mcc$requestedVariants() {
        return java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(REQUESTED_VARIANTS)); // not Set.copyOf: see ModelLoader.mcc$itemVariants
    }

    /** The game's missing model, as a legacy baked model. */
    public static IBakedModel mcc$missingBaked() {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$instance().getMissingModel();
    }

    /** A model the game itself bakes (json model, blockstate variant). */
    private static final class GameModel implements IModel {
        private final ResourceLocation location;
        /** Texture variables a mod set with retexture (null: the json's own), and its uvlock. */
        private final com.google.common.collect.ImmutableMap<String, String> textures;
        private final boolean uvlock;

        GameModel(ResourceLocation location) {
            this(location, null, false);
        }

        private GameModel(ResourceLocation location, com.google.common.collect.ImmutableMap<String, String> textures, boolean uvlock) {
            this.location = location;
            this.textures = textures;
            this.uvlock = uvlock;
        }

        /**
         * The json behind a plain model location, or behind an item's {@code inventory} variant that no blockstate file names (Forge loaded
         * that one as {@code models/item/<name>}), as Forge's wrapper of a vanilla model answered it: the parsed model with its parents
         * linked and this model's textures set. Mods read its item overrides and textures (Electroblob's Wizardry builds each wand's pointing
         * model from them). A blockstate variant has none, as in Forge.
         */
        @Override
        public java.util.Optional<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock> asVanillaModel() {
            if (location == null || location.getPath().startsWith("builtin/")) return java.util.Optional.empty();
            ResourceLocation json = location instanceof ModelResourceLocation ? itemFile() : location;
            if (json == null) return java.util.Optional.empty();
            var model = readJson(json);
            if (model == null) return java.util.Optional.empty();
            var cur = model;
            for (int depth = 0; cur != null && cur.getParentLocation() != null && depth < 24; depth++) {
                ResourceLocation parentLocation = cur.getParentLocation();
                var parent = readJson(parentLocation);
                if (parent == null) break;
                cur.getParentFromMap(java.util.Map.of(parentLocation, parent));
                cur = parent;
            }
            return java.util.Optional.of(textures == null ? model : model.mcc$retextured(textures));
        }

        /** This json model with the joints of its armature file, once asked for; {@link #NO_JOINTS} when it has none. */
        private volatile Object jointed;
        private static final Object NO_JOINTS = new Object();

        private ModelLoader.VanillaModelWrapper jointed() {
            Object known = jointed;
            if (known == null) {
                if (legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft() == null) return null;
                known = NO_JOINTS;
                ResourceLocation json = json() ? location : itemFile();
                if (json != null && !json.getPath().startsWith("builtin/")) {
                    String path = json.getPath().startsWith("models/") ? json.getPath().substring("models/".length()) : json.getPath();
                    var animation = legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.ModelBlockAnimation.loadVanillaAnimation(
                            legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager(),
                            new ResourceLocation(json.getNamespace(), "armatures/" + path + ".json"));
                    if (!animation.mcc$joints().isEmpty() || !animation.getClips().isEmpty()) {
                        var model = asVanillaModel().orElse(null);
                        if (model != null) known = ModelLoader.VanillaLoader.INSTANCE.getLoader().new VanillaModelWrapper(json, model, uvlock, animation);
                    }
                }
                jointed = known;
            }
            return known instanceof ModelLoader.VanillaModelWrapper w ? w : null;
        }

        @Override
        public java.util.Optional<? extends legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IClip> getClip(String name) {
            var joints = jointed();
            return joints == null ? java.util.Optional.empty() : joints.getClip(name);
        }

        /** The model file of an item's {@code inventory} variant that no blockstate file names; null for another location. */
        private ResourceLocation itemFile() {
            if (!(location instanceof ModelResourceLocation variant) || !"inventory".equals(variant.getVariant())
                    || exists(new ResourceLocation(variant.getNamespace(), "blockstates/" + variant.getPath() + ".json"))) return null;
            return new ResourceLocation(variant.getNamespace(), "item/" + variant.getPath());
        }

        private static boolean exists(ResourceLocation file) {
            try {
                legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager.mcc$converted(file).getInputStream().close();
                return true;
            } catch (java.io.IOException | RuntimeException e) {
                return false;
            }
        }

        private static legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock readJson(ResourceLocation location) {
            String path = location.getPath();
            if (path.startsWith("builtin/")) return null;
            if (!path.startsWith("models/")) path = "models/" + path;
            if (!path.endsWith(".json")) path = path + ".json";
            try {
                var resource = legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager.mcc$converted(new ResourceLocation(location.getNamespace(), path));
                try (java.io.Reader reader = new java.io.InputStreamReader(resource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
                    var model = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock.deserialize(reader);
                    model.name = location.toString();
                    return model;
                }
            } catch (java.io.IOException | RuntimeException e) {
                return null;
            }
        }

        /** Whether this is a plain json model (a model location, not a blockstate variant), the kind retexture and a rotation apply to. */
        private boolean json() {
            return location != null && !(location instanceof ModelResourceLocation);
        }

        /**
         * Forge's retextured vanilla model: the json with its texture variables set (Techguns bakes its stairs and slabs from vanilla's
         * {@code block/stairs} and {@code block/half_slab} with its own textures; returned unchanged, every face kept the unresolved
         * {@code #side} and drew the missing texture).
         */
        @Override
        public IModel retexture(com.google.common.collect.ImmutableMap<String, String> newTextures) {
            // a blockstate variant takes textures too (Forge's variant loader retextured the variant's model)
            if (location == null || newTextures == null || newTextures.isEmpty()) return this;
            java.util.Map<String, String> merged = new java.util.LinkedHashMap<>();
            if (textures != null) merged.putAll(textures);
            merged.putAll(newTextures);
            return new GameModel(location, com.google.common.collect.ImmutableMap.copyOf(merged), uvlock);
        }

        @Override
        public IModel uvlock(boolean value) {
            if (!json() || value == uvlock) return this;
            return new GameModel(location, textures, value);
        }

        /**
         * The textures a json model names (its own, then its parents', as Forge's wrapper of a vanilla model lists them; "#name" references to
         * other textures are not textures): mods take the first of a model's textures (Tinkers' Construct reads a pattern's base texture).
         */
        @Override
        public java.util.Collection<ResourceLocation> getTextures() {
            if (location == null) return com.google.common.collect.ImmutableList.of();
            if (location instanceof ModelResourceLocation variant) {
                java.util.Set<ResourceLocation> own = new java.util.LinkedHashSet<>(org.kylebeep.legacyconnector.v1_12_2.client.OrphanVariants1122.textures(variant));
                if (textures != null) {
                    for (String texture : textures.values()) {
                        if (texture != null && !texture.isEmpty() && !texture.startsWith("#")) {
                            try { own.add(new ResourceLocation(texture)); } catch (RuntimeException ignored) { }
                        }
                    }
                }
                return com.google.common.collect.ImmutableList.copyOf(own);
            }
            java.util.Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
            if (textures != null) {
                for (String texture : textures.values()) {
                    if (texture != null && !texture.isEmpty() && !texture.startsWith("#")) {
                        try { out.add(new ResourceLocation(texture)); } catch (RuntimeException ignored) { }
                    }
                }
            }
            String path = location.getPath();
            readTextures(location.getNamespace(), path.startsWith("models/") ? path : "models/" + path, out, 0);
            return com.google.common.collect.ImmutableList.copyOf(out);
        }

        /**
         * The models a json model depends on, as Forge's wrapper of a vanilla model listed them: the models of its item overrides, then its
         * parent (not builtin/ ones). Mods walk these to find every texture an item can show (The Betweenlands registers its generated
         * corrosion sprites for the textures of the override models).
         */
        @Override
        public java.util.Collection<ResourceLocation> getDependencies() {
            if (location == null || location instanceof ModelResourceLocation) return com.google.common.collect.ImmutableList.of();
            String path = location.getPath();
            if (!path.startsWith("models/")) path = "models/" + path;
            java.util.Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
            try {
                var resource = legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager.mcc$converted(new ResourceLocation(location.getNamespace(), path.endsWith(".json") ? path : path + ".json"));
                try (java.io.Reader reader = new java.io.InputStreamReader(resource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
                    var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    if (json.has("overrides") && json.get("overrides").isJsonArray()) {
                        for (var o : json.getAsJsonArray("overrides")) {
                            if (!o.isJsonObject() || !o.getAsJsonObject().has("model") || !o.getAsJsonObject().get("model").isJsonPrimitive()) continue;
                            ResourceLocation dep = new ResourceLocation(o.getAsJsonObject().get("model").getAsString());
                            if (!dep.equals(location)) out.add(dep);
                        }
                    }
                    if (json.has("parent") && json.get("parent").isJsonPrimitive()) {
                        String parent = json.get("parent").getAsString();
                        if (!parent.startsWith("builtin/") && !parent.startsWith("minecraft:builtin/")) out.add(new ResourceLocation(parent));
                    }
                }
            } catch (java.io.IOException | RuntimeException e) {
                // a missing or unreadable model has no dependencies
            }
            return com.google.common.collect.ImmutableList.copyOf(out);
        }

        private static void readTextures(String namespace, String path, java.util.Set<ResourceLocation> out, int depth) {
            if (depth > 12) return;
            try {
                var resource = legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager.mcc$converted(new ResourceLocation(namespace, path.endsWith(".json") ? path : path + ".json"));
                try (java.io.Reader reader = new java.io.InputStreamReader(resource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
                    var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    if (json.has("textures") && json.get("textures").isJsonObject()) {
                        for (var e : json.getAsJsonObject("textures").entrySet()) {
                            if (!e.getValue().isJsonPrimitive()) continue;
                            String texture = e.getValue().getAsString();
                            if (!texture.startsWith("#")) out.add(new ResourceLocation(texture));
                        }
                    }
                    if (json.has("parent") && json.get("parent").isJsonPrimitive()) {
                        String parent = json.get("parent").getAsString();
                        if (!parent.startsWith("builtin/")) {
                            ResourceLocation p = new ResourceLocation(parent);
                            readTextures(p.getNamespace(), p.getPath().startsWith("models/") ? p.getPath() : "models/" + p.getPath(), out, depth + 1);
                        }
                    }
                }
            } catch (java.io.IOException | RuntimeException e) {
                // a missing or unreadable model has no textures
            }
        }

        @Override
        public IBakedModel bake(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter) {
            IBakedModel still = bakeStill(state, format, bakedTextureGetter);
            var getter = bakedTextureGetter != null ? bakedTextureGetter : ModelLoader.defaultTextureGetter();
            if (location instanceof ModelResourceLocation variant && itemFile() == null) {
                return org.kylebeep.legacyconnector.v1_12_2.client.AnimatedVariants1122.of(variant, textures, state, still, format, getter);
            }
            var joints = jointed();
            return joints == null ? still : new AnimatedModel1122(still, joints, state, format, getter);
        }

        private IBakedModel bakeStill(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter) {
            // a mod asking for a model in init (Dawn of Time bakes its custom models there): the game's model manager does not exist yet
            var mc = net.minecraft.client.Minecraft.getInstance();
            // a state that moves the model's joints (made from its clips): baked element by element, as Forge did. The game's own turns move none.
            if (state != null && !(state instanceof legacyconnector.v1_12_2.net.minecraftforge.common.model.ITransformation)) {
                var joints = jointed();
                if (joints != null && joints.mcc$movedBy(state)) {
                    var getter = bakedTextureGetter != null ? bakedTextureGetter : ModelLoader.defaultTextureGetter();
                    if (mc == null || mc.getModelManager() == null) return new LazyBaked(() -> joints.bake(state, format, getter));
                    return joints.bake(state, format, getter);
                }
            }
            // a rotation (a blockstate variant's x/y as the model state) or retextured variables: the json baked again with them
            net.minecraft.client.resources.model.ModelState turn = org.kylebeep.legacyconnector.v1_12_2.client.JsonBake1122.turnOf(state);
            boolean rotated = turn != net.minecraft.client.resources.model.BlockModelRotation.X0_Y0;
            if (json() && (textures != null || uvlock || rotated)) {
                var getter = bakedTextureGetter != null ? bakedTextureGetter : ModelLoader.defaultTextureGetter();
                java.util.function.Supplier<IBakedModel> custom = () -> {
                    IBakedModel own = org.kylebeep.legacyconnector.v1_12_2.client.JsonBake1122.bake(location.mcc$modern(), textures, turn, uvlock, getter);
                    return withViews(own != null ? own : bakeNow(), state);
                };
                if (mc == null || mc.getModelManager() == null) return new LazyBaked(custom);
                return custom.get();
            }
            if (location instanceof ModelResourceLocation mrl && textures != null) {
                var getter = bakedTextureGetter;
                java.util.function.Supplier<IBakedModel> retextured = () -> {
                    IBakedModel own = org.kylebeep.legacyconnector.v1_12_2.client.OrphanVariants1122.bakeRetextured(mrl, textures, uvlock, getter);
                    return own != null ? withViews(own, state) : bakeVariant(state, format, getter);
                };
                if (mc == null || mc.getModelManager() == null) return new LazyBaked(retextured);
                return retextured.get();
            }
            if (mc == null || mc.getModelManager() == null) return new LazyBaked(() -> bakeVariant(state, format, bakedTextureGetter));
            // a texture getter of the mod's own (EnderIO's paint registry gives every texture of a wall model the paint block's sprite): the game's
            // baked model has the textures of its json, so the json is baked again with the getter's sprites
            if (location != null && !(location instanceof ModelResourceLocation) && bakedTextureGetter != null && !(bakedTextureGetter instanceof ModelLoader.DefaultTextureGetter)) {
                IBakedModel own = org.kylebeep.legacyconnector.v1_12_2.client.JsonBake1122.bake(location.mcc$modern(), bakedTextureGetter);
                if (own != null) return withViews(own, state);
            }
            return bakeVariant(state, format, bakedTextureGetter);
        }

        /**
         * {@link #bakeNow}, and for a blockstate variant the game has no model of whose model is an OBJ file, that file baked by the OBJ loader with
         * the caller's texture getter (OrphanVariants1122.bakeObj).
         */
        private IBakedModel bakeVariant(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> getter) {
            IBakedModel now = bakeNow();
            if (location instanceof ModelResourceLocation mrl && (now == null
                    || org.kylebeep.legacyconnector.v1_12_2.client.Models1122.modern(now) == org.kylebeep.legacyconnector.v1_12_2.client.Models1122.missingModern())) {
                IBakedModel obj = org.kylebeep.legacyconnector.v1_12_2.client.OrphanVariants1122.bakeObj(mrl, state, format, getter);
                if (obj != null) return obj;
            }
            return withViews(now, state);
        }

        /**
         * The model with the views of the model state it was baked with ({@code new SimpleModelState(transforms)}), as Forge's wrapper of a vanilla model
         * baked it: a view the state has replaces the model's own, the others stay.
         */
        private static IBakedModel withViews(IBakedModel baked, IModelState state) {
            if (baked == null || state == null) return baked;
            var views = PerspectiveMapWrapper.getTransforms(state);
            return views.isEmpty() ? baked : new StateViews(baked, views);
        }

        private IBakedModel bakeNow() {
            if (location == null) return mcc$missingBaked();
            if (location instanceof ModelResourceLocation mrl) {
                if (org.kylebeep.legacyconnector.v1_12_2.client.CustomModels1122.baking() != null) {
                    for (var modern : org.kylebeep.legacyconnector.v1_12_2.client.Models1122.modernLocations(mrl)) {
                        var found = org.kylebeep.legacyconnector.v1_12_2.client.CustomModels1122.bakingModel(modern);
                        if (found != null) return org.kylebeep.legacyconnector.v1_12_2.client.Models1122.legacy(found);
                    }
                }
                var game = org.kylebeep.legacyconnector.v1_12_2.client.Models1122.legacyModel(mrl);
                if (game == org.kylebeep.legacyconnector.v1_12_2.client.Models1122.legacy(org.kylebeep.legacyconnector.v1_12_2.client.Models1122.missingModern())) {
                    // no game model under that name: a blockstate file no block owns (Botania's special flowers), baked from the mod's own json
                    var own = org.kylebeep.legacyconnector.v1_12_2.client.OrphanVariants1122.bake(mrl);
                    if (own != null) return own;
                }
                return game;
            }
            var key = net.minecraft.client.resources.model.ModelResourceLocation.standalone(location.mcc$modern());
            var modern = org.kylebeep.legacyconnector.v1_12_2.client.Models1122.gameModel(key);
            if (modern == null && !location.getPath().startsWith("builtin/")) {
                // first asked for while the models are baked (ModelBakeEvent, the parts a tile entity's renderer draws): too late for the game to load it, but
                // Forge read a model the moment a mod asked for it
                var own = org.kylebeep.legacyconnector.v1_12_2.client.JsonBake1122.bake(location.mcc$modern(), ModelLoader.defaultTextureGetter());
                if (own != null) return own;
            }
            return org.kylebeep.legacyconnector.v1_12_2.client.Models1122.legacy(
                    modern == null ? org.kylebeep.legacyconnector.v1_12_2.client.Models1122.missingModern() : modern);
        }
    }

    /** A baked model whose model state has transforms for some display types. */
    static final class StateViews extends BakedModelWrapper<IBakedModel> {
        private final com.google.common.collect.ImmutableMap<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType,
                legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation> views;

        StateViews(IBakedModel baked,
                com.google.common.collect.ImmutableMap<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType,
                        legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation> views) {
            super(baked);
            this.views = views;
        }

        @Override
        public org.apache.commons.lang3.tuple.Pair<? extends IBakedModel, javax.vecmath.Matrix4f> handlePerspective(
                legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType type) {
            return views.containsKey(type) ? PerspectiveMapWrapper.handlePerspective(this, views, type) : super.handlePerspective(type);
        }
    }

    /** A baked model that is looked up when first used (the game bakes its models after the mods' init). */
    private static final class LazyBaked implements IBakedModel {
        private final java.util.function.Supplier<IBakedModel> source;
        private IBakedModel target;

        LazyBaked(java.util.function.Supplier<IBakedModel> source) {
            this.source = source;
        }

        private IBakedModel get() {
            if (target == null) target = source.get();
            return target;
        }

        @Override
        public java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad> getQuads(
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, long rand) {
            return get().getQuads(state, side, rand);
        }

        @Override
        public boolean isAmbientOcclusion() {
            return get().isAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return get().isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return get().isBuiltInRenderer();
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return get().getParticleTexture();
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList getOverrides() {
            return get().getOverrides();
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms getItemCameraTransforms() {
            return get().getItemCameraTransforms();
        }

        @Override
        public boolean isAmbientOcclusion(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return get().isAmbientOcclusion(state);
        }

        /** The model's own handler: a mod loader's model answers its transforms here only. */
        @Override
        public org.apache.commons.lang3.tuple.Pair<? extends IBakedModel, javax.vecmath.Matrix4f> handlePerspective(
                legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType type) {
            return get().handlePerspective(type);
        }
    }

    public static class LoaderException extends Exception {
        public LoaderException(String message) {
            super(message);
        }

        public LoaderException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
