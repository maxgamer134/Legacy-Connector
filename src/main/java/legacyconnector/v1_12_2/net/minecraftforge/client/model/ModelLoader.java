package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.ItemMeshDefinition;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.MultipartBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.Variant;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.VariantList;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.WeightedBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.multipart.Multipart;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.multipart.Selector;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Item model registration: which model file shows an item (and each of its subtypes). An instance is handed to {@code ModelBakeEvent}
 * (a {@link legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBakery}, as in Forge).
 */
public class ModelLoader extends legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBakery {
    /** Forge's delegate/metadata map, which some legacy resource providers inspect or edit. */
    private static final Map<org.apache.commons.lang3.tuple.Pair<legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<Item>, Integer>,
            ModelResourceLocation> customModels = java.util.Collections.synchronizedMap(new java.util.HashMap<>());
    private static final Map<Item, ItemMeshDefinition> MESH = new java.util.IdentityHashMap<>();
    private static final Map<legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<Item>,
            it.unimi.dsi.fastutil.ints.Int2ObjectMap<ModelResourceLocation>> LOCATIONS = new java.util.IdentityHashMap<>();

    /**
     * Forge's constructor. Unlike there it does not empty {@link ModelLoaderRegistry}'s cache. The layer itself keeps one loader for all loads
     * ({@link VanillaLoader#getLoader}): the models in that cache outlive a reload, and those a mod wrapped hold the loader they were made with.
     */
    public ModelLoader(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager manager,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap map, legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelShapes shapes) {
        super(manager, map, shapes);
        VanillaLoader.INSTANCE.setLoader(this);
    }

    /** A loader over the game's own resources and atlas (not a Forge constructor). */
    public ModelLoader() {
    }

    public static synchronized void setCustomModelResourceLocation(Item item, int metadata, ModelResourceLocation model) {
        if (item != null) item.mcc$initDelegate();
        var replaced = customModels.put(org.apache.commons.lang3.tuple.Pair.of(item == null ? null : item.delegate, metadata), model);
        // Forge registered each model as a variant of the item, so one replaced by a later call was baked all the same: mods register the flat
        // and the 3D model of an item in turn and take both from ModelBakeEvent's registry (Epic Fight's swords)
        if (replaced != null && !replaced.toString().equals(String.valueOf(model))) registerItemVariants(item, replaced);
        if (item != null) LOCATIONS.computeIfAbsent(item.delegate, k -> new it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap<>()).put(metadata, model);
    }

    /** Forge's metadata map for an item delegate, including registrations made directly through ModelLoader. */
    public static synchronized it.unimi.dsi.fastutil.ints.Int2ObjectMap<ModelResourceLocation> mcc$registeredLocations(Object delegate) {
        return LOCATIONS.get(delegate);
    }

    /** Snapshot of registered item delegate pairs; inner metadata maps remain live. */
    public static synchronized Map<legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<Item>,
            it.unimi.dsi.fastutil.ints.Int2ObjectMap<ModelResourceLocation>> mcc$registeredLocations() {
        return new java.util.IdentityHashMap<>(LOCATIONS);
    }

    /** Snapshot of mesh definitions registered directly through ModelLoader. */
    public static synchronized Map<Item, ItemMeshDefinition> mcc$registeredMeshes() {
        return new java.util.IdentityHashMap<>(MESH);
    }

    private static final Map<legacyconnector.v1_12_2.net.minecraft.block.Block, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper> STATE_MAPPERS =
            new java.util.IdentityHashMap<>();

    public static synchronized void setCustomStateMapper(legacyconnector.v1_12_2.net.minecraft.block.Block block,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper mapper) {
        STATE_MAPPERS.put(block, mapper);
    }

    /**
     * Forge's field (by delegate), read by reflection: mods (Botania's ModelHandler) look a block's mapper up in it to name its state
     * models. A view of the registered mappers.
     */
    @SuppressWarnings("unused")
    private static final Map<legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<legacyconnector.v1_12_2.net.minecraft.block.Block>,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper> customStateMappers = new java.util.AbstractMap<>() {
        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper get(Object key) {
            if (!(key instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<?> d)
                    || !(d.get() instanceof legacyconnector.v1_12_2.net.minecraft.block.Block block)) return null;
            return mcc$stateMapper(block);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper put(
                legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<legacyconnector.v1_12_2.net.minecraft.block.Block> key,
                legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper value) {
            if (key == null || key.get() == null) return null;
            var old = mcc$stateMapper(key.get());
            setCustomStateMapper(key.get(), value);
            return old;
        }

        @Override
        public java.util.Set<Entry<legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<legacyconnector.v1_12_2.net.minecraft.block.Block>,
                legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper>> entrySet() {
            java.util.Set<Entry<legacyconnector.v1_12_2.net.minecraftforge.registries.IRegistryDelegate<legacyconnector.v1_12_2.net.minecraft.block.Block>,
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper>> out = new java.util.LinkedHashSet<>();
            synchronized (ModelLoader.class) {
                for (var e : STATE_MAPPERS.entrySet()) out.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey().delegate, e.getValue()));
            }
            return out;
        }
    };

    /** The mapper a block's state variants come from, or null for the default (property string) one. */
    public static synchronized legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper mcc$stateMapper(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        return STATE_MAPPERS.get(block);
    }

    /** Every mapper a mod registered, by block: a copy. */
    public static synchronized Map<legacyconnector.v1_12_2.net.minecraft.block.Block, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper> mcc$stateMappers() {
        return new java.util.IdentityHashMap<>(STATE_MAPPERS);
    }

    /**
     * The model of each state of the block as the mapper names it. A mapper keeps the states of every block it was asked about and answers with all of
     * them (StateMapperBase); 1.12 put them in one map by state, so a mapper that a mod shares between its blocks named each state once. Whoever reads the
     * answer as this block's has to leave out the others'.
     */
    public static java.util.Map<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState, ModelResourceLocation> mcc$ownStateModels(
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.IStateMapper mapper, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        java.util.Map<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState, ModelResourceLocation> own = new java.util.LinkedHashMap<>();
        for (var e : mapper.putStateModelLocations(block).entrySet()) {
            if (e.getKey() != null && e.getKey().getBlock() == block) own.put(e.getKey(), e.getValue());
        }
        return own;
    }

    public static synchronized void setCustomMeshDefinition(Item item, ItemMeshDefinition meshDefinition) {
        MESH.put(item, meshDefinition);
    }

    private static final Map<Item, java.util.Set<ResourceLocation>> VARIANTS = new java.util.IdentityHashMap<>();

    /** Models an item may show besides its own (ModelBakery.registerItemVariants): loaded with the item's models. */
    public static synchronized void registerItemVariants(Item item, ResourceLocation... names) {
        if (item == null || names == null) return;
        var set = VARIANTS.computeIfAbsent(item, k -> new java.util.LinkedHashSet<>());
        for (ResourceLocation n : names) if (n != null) set.add(n);
    }

    /** The extra models registered for an item. */
    public static synchronized java.util.Set<ResourceLocation> mcc$itemVariants(Item item) {
        var set = VARIANTS.get(item);
        // not Set.copyOf: it compares with equals, and a ResourceLocation equals a ModelResourceLocation of the same name while the reverse is false
        // (as in 1.12.2), so a set holding both threw "duplicate element"
        return set == null ? java.util.Set.of() : java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(set));
    }

    /**
     * Every extra item model any item registered (ModelBakery.registerItemVariants), as modern model ids: the model written for a blockstate variant
     * (Forge asked the blockstate file first and the model file only when it had no such variant), else "namespace:item/path".
     */
    public static synchronized java.util.Map<String, net.minecraft.resources.ResourceLocation> mcc$allItemVariantModels() {
        java.util.Map<String, net.minecraft.resources.ResourceLocation> out = new java.util.LinkedHashMap<>();
        java.util.List<java.util.Collection<? extends ResourceLocation>> all = new java.util.ArrayList<>(VARIANTS.values());
        for (var delegate : java.util.List.copyOf(LOCATIONS.keySet())) all.add(mcc$modelsBeside(delegate.get()));
        for (var set : all) {
            for (ResourceLocation v : set) {
                var written = v instanceof ModelResourceLocation ? org.kylebeep.legacyconnector.v1_12_2.Assets1122.variantModel(v.toString()) : null;
                if (written != null) {
                    out.put(v.toString(), written);
                    continue;
                }
                String path = v.getPath().toLowerCase(java.util.Locale.ROOT);
                String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(v.getNamespace().toLowerCase(java.util.Locale.ROOT));
                try {
                    out.put(v.toString(), net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ns, path.startsWith("item/") || path.startsWith("block/") ? path : "item/" + path));
                } catch (RuntimeException e) {
                    // not a valid model name
                }
            }
        }
        return out;
    }

    /**
     * Those of {@link #mcc$allItemVariantModels} the game is to bake from a file. A model a mod's own loader makes under that name (Applied
     * Energistics' memory card: "models/item/builtin/memory_card") has none and is put in its place after the baking; asked for it too, the game
     * reported a missing file. A name with neither a file nor a loader stays: that model is missing, and 1.12.2 reported it as well.
     */
    public static java.util.Set<net.minecraft.resources.ResourceLocation> mcc$itemVariantFiles(net.minecraft.server.packs.resources.ResourceManager resources) {
        java.util.Set<net.minecraft.resources.ResourceLocation> out = new java.util.LinkedHashSet<>();
        for (var model : mcc$allItemVariantModels().values()) {
            boolean file = resources.getResource(model.withPath("models/" + model.getPath() + ".json")).isPresent();
            if (file || ModelLoaderRegistry.mcc$loaderFor(new ResourceLocation(model.getNamespace(), "models/" + model.getPath())) == null) out.add(model);
        }
        return out;
    }

    /**
     * The models an item was given for metadata values it never lists, other than those of the listed values. Forge baked every one as a variant of the item,
     * and a mod asks for them by name: LittleTiles' chisel draws "chisel_background", registered for metadata 1, from inside its own model.
     */
    public static synchronized java.util.List<ModelResourceLocation> mcc$modelsBeside(Item item) {
        if (item == null) return java.util.List.of();
        item.mcc$initDelegate();
        var registered = LOCATIONS.get(item.delegate);
        if (registered == null || registered.size() < 2) return java.util.List.of();
        var listed = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).keySet();
        var models = mcc$unlistedModels(registered, listed);
        java.util.Set<String> own = new java.util.HashSet<>();
        for (Integer meta : listed) if (registered.get(meta) != null) own.add(registered.get(meta).toString());
        return models.stream().filter(m -> !own.contains(m.toString())).toList();
    }

    /** The models an item may show, in registration order (the order {@link #mcc$mesh} results are numbered in). */
    public static synchronized java.util.List<ResourceLocation> mcc$variantList(Item item) {
        var set = VARIANTS.get(item);
        return set == null ? java.util.List.of() : java.util.List.copyOf(set);
    }

    /**
     * The models of an item whose mod registered models for metadata values the item never lists (a paintbrush lists the clean brush, damage 1 to
     * 16 is the paint on it), in the order {@link #mcc$stackMesh} is numbered in: the listed value's first. Empty for every other item. 1.12 asked
     * for the model of the stack's own metadata; an unlisted value has no modern item of its own, so its stacks showed the listed value's model.
     */
    public static synchronized java.util.List<ResourceLocation> mcc$unlistedModels(Item item) {
        if (item == null || item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock || MESH.containsKey(item)) return java.util.List.of();
        item.mcc$initDelegate();
        var registered = LOCATIONS.get(item.delegate);
        if (registered == null || registered.size() < 2) return java.util.List.of();
        try {
            if (item.getMaxDamage() > 0) return java.util.List.of(); // 1.12 looked up the model of metadata 0 for an item with durability
        } catch (RuntimeException | LinkageError e) {
            return java.util.List.of();
        }
        return java.util.List.copyOf(mcc$unlistedModels(registered, org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).keySet()));
    }

    /** The distinct models of an item's registered metadata values, those of the listed values first; empty when no unlisted value adds one. */
    public static <T> java.util.List<T> mcc$unlistedModels(Map<Integer, T> registered, java.util.Collection<Integer> listed) {
        java.util.List<T> out = new java.util.ArrayList<>();
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Integer meta : listed) {
            T model = registered.get(meta);
            if (model != null && names.add(model.toString())) out.add(model);
        }
        int own = out.size();
        if (own == 0) return java.util.List.of();
        for (var e : new java.util.TreeMap<>(registered).entrySet()) {
            if (e.getValue() != null && names.add(e.getValue().toString())) out.add(e.getValue());
        }
        return out.size() == own ? java.util.List.of() : out;
    }

    /**
     * The per-stack model chooser of an item's modern item: the mod's own, or, on the item that stands for the unlisted metadata values (the first
     * listed one's), the model of the stack's metadata ({@link #mcc$unlistedModels}); null when the item has one model.
     */
    public static ItemMeshDefinition mcc$stackMesh(Item item, net.minecraft.world.item.Item modern) {
        ItemMeshDefinition mesh = mcc$mesh(item);
        if (mesh != null || mcc$unlistedModels(item).isEmpty()) return mesh;
        var variants = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).values().iterator();
        if (!variants.hasNext() || variants.next() != modern) return null;
        var registered = mcc$registeredLocations(item.delegate);
        return stack -> registered.get(stack.mcc$rawDamage());
    }

    /** The models {@link #mcc$stackMesh} chooses from, in the order its results are numbered in. */
    public static java.util.List<ResourceLocation> mcc$stackModels(Item item) {
        return mcc$mesh(item) != null ? mcc$variantList(item) : mcc$unlistedModels(item);
    }

    /**
     * The model of a stack in {@code ItemModelMesher.getItemModel}'s order: the one registered for the stack's metadata (0 for an item with durability),
     * and only without one what the mod's chooser answers.
     */
    public static ModelResourceLocation mcc$location(ItemStack stack, ItemMeshDefinition mesh) {
        Item item = stack.getItem();
        if (item != null) {
            item.mcc$initDelegate();
            var registered = mcc$registeredLocations(item.delegate);
            var own = registered == null ? null : registered.get(stack.getMaxDamage() > 0 ? 0 : stack.getMetadata());
            if (own != null) return own;
        }
        return mesh.getModelLocation(stack);
    }

    /** The per-stack model chooser a mod gave an item, or null. */
    public static synchronized ItemMeshDefinition mcc$mesh(Item item) {
        return MESH.get(item);
    }

    /** The model a registered item subtype was given, or null. */
    public static synchronized ModelResourceLocation mcc$model(Item item, int meta) {
        if (item != null) item.mcc$initDelegate();
        var model = customModels.get(org.apache.commons.lang3.tuple.Pair.of(item == null ? null : item.delegate, meta));
        if (model != null) return model;
        ItemMeshDefinition mesh = MESH.get(item);
        if (mesh != null) {
            try {
                return mesh.getModelLocation(new ItemStack(item, 1, meta));
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }
        return null;
    }

    /** Sprites by name from the block atlas (the texture getter models are baked with). */
    public static java.util.function.Function<ResourceLocation, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite> defaultTextureGetter() {
        return DEFAULT_GETTER;
    }

    /** The default texture getter (a class of its own: baking a json model with any other getter takes that getter's sprites, see ModelLoaderRegistry). */
    public static final class DefaultTextureGetter implements java.util.function.Function<ResourceLocation, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite> {
        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite apply(ResourceLocation location) {
            return legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap.mcc$blocks().getAtlasSprite(location.toString());
        }
    }

    private static final DefaultTextureGetter DEFAULT_GETTER = new DefaultTextureGetter();

    public static ModelResourceLocation getInventoryVariant(String s) {
        if (s.contains("#")) return new ModelResourceLocation(s);
        return new ModelResourceLocation(s, "inventory");
    }

    /** The variant names an item's models were registered under (each subtype's model location). */
    public java.util.List<String> getVariantNames(Item item) {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (int meta : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.subtypeMetas(item)) {
            ModelResourceLocation m = mcc$model(item, meta);
            if (m != null && !names.contains(m.toString())) names.add(m.toString());
        }
        var registered = item == null ? null : LOCATIONS.get(item.delegate); // also at a metadata that is no subtype
        if (registered != null) for (var m : registered.values()) if (m != null && !names.contains(m.toString())) names.add(m.toString());
        for (ResourceLocation v : mcc$itemVariants(item)) if (!names.contains(v.toString())) names.add(v.toString());
        if (names.isEmpty() && item != null) names.add(String.valueOf(Item.REGISTRY.getNameForObject(item)));
        return names;
    }

    /** A plain white sprite for untextured quads (Forge's "white" texture). */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class White extends legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite {
        public static final ResourceLocation LOCATION = new ResourceLocation("white");
        public static final White INSTANCE = new White();

        private White() {
            super(LOCATION.toString());
        }

        public static void register(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap map) {
            map.setTextureEntry(INSTANCE);
        }
    }

    /**
     * Forge's private map of the IModel behind each state's model location. Mods read it by reflection in ModelBakeEvent (CTM:
     * {@code ReflectionHelper.getPrivateValue(ModelLoader.class, loader, "stateModels")}) to wrap the models that carry connected-texture
     * data; it is empty then (the game's own bakery owns the models; only the hooks at the end of the reading of the block states find it filled, see
     * {@link org.kylebeep.legacyconnector.v1_12_2.client.StateModels1122}), so those mods find nothing to wrap and the blockstates' plain
     * base models draw (connected textures show their unconnected texture) instead of the handler failing on a null map.
     */
    @SuppressWarnings("unused")
    private final Map<ModelResourceLocation, IModel> stateModels = new java.util.LinkedHashMap<>();

    public Map<ModelResourceLocation, IModel> mcc$stateModels() {
        return stateModels;
    }

    /** Where a model of a block state's models comes from. */
    public interface Mcc$Models {
        IModel get(ResourceLocation at) throws Exception;
    }

    /**
     * Forge's loader of vanilla (json) models, and the way to the model loader instance: CodeChickenLib's blockstate loader reads
     * {@code VanillaLoader.INSTANCE} and calls {@code getLoader()} by reflection to reach the loader's block model shapes and resource
     * manager. It claims no model location here (the game's own bakery loads the json models); where a mod's mixin sits in the game's reader of model
     * files, {@link #loadModel} reads them in Forge's order, and {@link ModelLoaderRegistry} gives the mod's model where that makes one.
     */
    public enum VanillaLoader implements ICustomModelLoader {
        INSTANCE;

        private ModelLoader loader;

        synchronized void setLoader(ModelLoader loader) {
            this.loader = loader;
        }

        public synchronized ModelLoader getLoader() {
            if (loader == null) loader = new ModelLoader();
            return loader;
        }

        @Override
        public boolean accepts(ResourceLocation modelLocation) {
            return false;
        }

        @Override
        public IModel loadModel(ResourceLocation modelLocation) throws Exception {
            // Never through the custom loaders: one of them asks this for the plain model of the file it is loading itself (CTM), which
            // through the registry came straight back to it until the stack overflowed.
            if (!ModelLoaderRegistry.mcc$readerMixed()) return ModelLoaderRegistry.mcc$gameModel(modelLocation);
            // no other local variable: mixins take these four
            String modelPath = modelLocation.getPath();
            if (modelPath.startsWith("models/")) modelPath = modelPath.substring("models/".length());
            ResourceLocation armatureLocation = new ResourceLocation(modelLocation.getNamespace(), "armatures/" + modelPath + ".json");
            legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.ModelBlockAnimation animation =
                    legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.ModelBlockAnimation.loadVanillaAnimation(getLoader().resourceManager, armatureLocation);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock model = loader.loadModel(modelLocation);
            return loader.new VanillaModelWrapper(modelLocation, model, false, animation);
        }

        @Override
        public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManager) {
        }
    }

    /** Forge's records of what failed while baking (private; mods read them by reflection to report broken models: Blood Magic). They stay empty here. */
    @SuppressWarnings("unused")
    private final Map<ModelResourceLocation, Exception> loadingExceptions = new java.util.LinkedHashMap<>();
    @SuppressWarnings("unused")
    private final java.util.Set<ModelResourceLocation> missingVariants = new java.util.LinkedHashSet<>();
    @SuppressWarnings("unused")
    private final com.google.common.collect.SetMultimap<ModelResourceLocation, String> missingTextures = com.google.common.collect.HashMultimap.create();

    /**
     * Forge's model of a multipart blockstate: each part with the model of its variants. The game bakes the blockstates itself, so the layer makes none;
     * mods build one, or read its private part list.
     */
    public static class MultipartModel implements IModel {
        private final ResourceLocation location;
        private final Multipart multipart;
        private final ImmutableMap<Selector, IModel> partModels;

        /** Without parts (not a constructor of Forge's; an earlier version of this class had it). */
        public MultipartModel() {
            this(null, null, ImmutableMap.of());
        }

        public MultipartModel(ResourceLocation location, Multipart multipart) throws Exception {
            this(location, multipart, parts(location, multipart, null));
        }

        /** Not one of Forge's: with models the registry does not keep. */
        public MultipartModel(ResourceLocation location, Multipart multipart, Mcc$Models models) throws Exception {
            this(location, multipart, parts(location, multipart, models));
        }

        private MultipartModel(ResourceLocation location, Multipart multipart, ImmutableMap<Selector, IModel> partModels) {
            this.location = location;
            this.multipart = multipart;
            this.partModels = partModels;
        }

        private static ImmutableMap<Selector, IModel> parts(ResourceLocation location, Multipart multipart, Mcc$Models models) throws Exception {
            ImmutableMap.Builder<Selector, IModel> parts = ImmutableMap.builder();
            for (Selector selector : multipart.getSelectors()) parts.put(selector, new WeightedRandomModel(location, selector.getVariantList(), models));
            return parts.build();
        }

        @Override
        public IBakedModel bake(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter) {
            MultipartBakedModel.Builder builder = new MultipartBakedModel.Builder();
            for (Selector selector : partModels.keySet()) {
                IModel part = partModels.get(selector);
                builder.putModel(selector.getPredicate(multipart.getStateContainer()), part.bake(part.getDefaultState(), format, bakedTextureGetter));
            }
            return builder.makeMultipartModel();
        }

        @Override
        public IModel retexture(ImmutableMap<String, String> textures) {
            if (textures.isEmpty()) return this;
            ImmutableMap.Builder<Selector, IModel> parts = ImmutableMap.builder();
            for (var part : partModels.entrySet()) parts.put(part.getKey(), part.getValue().retexture(textures));
            return new MultipartModel(location, multipart, parts.build());
        }
    }

    /** Forge's model of a blockstate variant: the models it picks from by weight, each with its rotation. Made by mods only, as {@link MultipartModel}. */
    public static final class WeightedRandomModel implements IModel {
        private final List<Variant> variants;
        private final List<ResourceLocation> locations;
        private final Set<ResourceLocation> textures;
        private final List<IModel> models;
        private final IModelState defaultState;

        public WeightedRandomModel(ResourceLocation parent, VariantList variants) throws Exception {
            this(parent, variants, null);
        }

        /** Not one of Forge's: {@code from} gives the models, which are then not asked for in the registry (null: they are). */
        public WeightedRandomModel(ResourceLocation parent, VariantList variants, Mcc$Models from) throws Exception {
            this.variants = variants.getVariantList();
            this.locations = new ArrayList<>();
            this.textures = new java.util.HashSet<>();
            this.models = new ArrayList<>();
            ImmutableList.Builder<Pair<IModel, IModelState>> states = ImmutableList.builder();
            for (Variant variant : this.variants) {
                ResourceLocation at = variant.getModelLocation();
                locations.add(at);
                IModel model = variant.process(at.equals(MODEL_MISSING) ? ModelLoaderRegistry.getMissingModel() : from == null ? ModelLoaderRegistry.getModel(at) : from.get(at));
                if (from == null) for (ResourceLocation dependency : model.getDependencies()) ModelLoaderRegistry.getModelOrMissing(dependency);
                textures.addAll(model.getTextures());
                models.add(model);
                IModelState own = java.util.Objects.requireNonNull(model.getDefaultState(), () -> "Model " + at + " returned null as default state");
                states.add(Pair.of(model, new ModelStateComposition(variant.getState(), own)));
            }
            if (models.isEmpty()) {
                IModel missing = ModelLoaderRegistry.getMissingModel();
                models.add(missing);
                states.add(Pair.of(missing, legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation.identity()));
            }
            this.defaultState = new MultiModelState(states.build());
        }

        private WeightedRandomModel(List<Variant> variants, List<ResourceLocation> locations, Set<ResourceLocation> textures, List<IModel> models, IModelState state) {
            this.variants = variants;
            this.locations = locations;
            this.textures = textures;
            this.models = models;
            this.defaultState = state;
        }

        @Override
        public Collection<ResourceLocation> getDependencies() {
            return ImmutableList.copyOf(locations);
        }

        @Override
        public Collection<ResourceLocation> getTextures() {
            return com.google.common.collect.ImmutableSet.copyOf(textures);
        }

        @Override
        public IBakedModel bake(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter) {
            if (!Attributes.moreSpecific(format, Attributes.DEFAULT_BAKED_FORMAT)) {
                throw new IllegalArgumentException("can't bake vanilla weighted models to the format that doesn't fit into the default one: " + format);
            }
            if (variants.size() == 1) return part(state, 0, format, bakedTextureGetter);
            WeightedBakedModel.Builder builder = new WeightedBakedModel.Builder();
            for (int i = 0; i < variants.size(); i++) builder.add(part(state, i, format, bakedTextureGetter), variants.get(i).getWeight());
            return builder.build();
        }

        private IBakedModel part(IModelState state, int index, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> getter) {
            IModel model = models.get(index);
            return model.bake(MultiModelState.getPartState(state, model, index), format, getter);
        }

        @Override
        public IModelState getDefaultState() {
            return defaultState;
        }

        @Override
        public WeightedRandomModel retexture(ImmutableMap<String, String> replaced) {
            if (replaced.isEmpty()) return this;
            Set<ResourceLocation> names = new java.util.HashSet<>();
            List<IModel> changed = new ArrayList<>();
            ImmutableList.Builder<Pair<IModel, IModelState>> states = ImmutableList.builder();
            for (int i = 0; i < variants.size(); i++) {
                IModel model = models.get(i).retexture(replaced);
                names.addAll(model.getTextures());
                changed.add(model);
                states.add(Pair.of(model, variants.get(i).getState()));
            }
            return new WeightedRandomModel(variants, locations, names, changed, new MultiModelState(states.build()));
        }
    }

    /** Forge's wrapper of a vanilla model; mods read the wrapped model by reflection (CTM). */
    public class VanillaModelWrapper implements IModel {
        private legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock model;
        private final ResourceLocation location;
        private final boolean uvlock;
        private final legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.ModelBlockAnimation animation;

        /** Forge's (private, inner) constructor: mods reflect it to wrap their own json models (AE2's UVL models). */
        public VanillaModelWrapper(ResourceLocation location, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock model,
                boolean uvlock, legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.ModelBlockAnimation animation) {
            this.location = location;
            this.model = model;
            this.uvlock = uvlock;
            this.animation = animation;
        }

        @Override
        public java.util.Optional<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock> asVanillaModel() {
            return java.util.Optional.ofNullable(model);
        }

        @Override
        public java.util.Optional<? extends legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IClip> getClip(String name) {
            return animation == null ? java.util.Optional.empty() : java.util.Optional.ofNullable(animation.getClips().get(name));
        }

        /** Whether the armature of the model has joints: without one no animation moves it. */
        public boolean mcc$jointed() {
            return animation != null && !animation.mcc$joints().isEmpty();
        }

        /** Whether the state moves an element of the model through its joints. */
        boolean mcc$movedBy(legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState state) {
            var elements = model.getElements();
            for (int i = 0; i < elements.size(); i++) if (animation.getPartTransform(state, elements.get(i), i) != null) return true;
            return false;
        }

        /** Reads the parents of the model (up the chain) from the resources and links them; a parent that cannot be read ends the chain. */
        private void resolveParents() {
            if (model == null || model.isResolved()) return;
            var cur = model;
            for (int depth = 0; cur != null && cur.getParentLocation() != null && depth < 24; depth++) {
                ResourceLocation parentLocation = cur.getParentLocation();
                var parent = readModel(parentLocation);
                if (parent == null) break;
                cur.getParentFromMap(java.util.Map.of(parentLocation, parent));
                cur = parent;
            }
        }

        private static legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock readModel(ResourceLocation location) {
            String path = location.getPath();
            if (path.startsWith("builtin/")) return null;
            try {
                var resource = legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager.mcc$converted(new ResourceLocation(location.getNamespace(), (path.startsWith("models/") ? path : "models/" + path) + ".json"));
                try (java.io.Reader reader = new java.io.InputStreamReader(resource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
                    var parent = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock.deserialize(reader);
                    parent.name = location.toString();
                    return parent;
                }
            } catch (java.io.IOException | RuntimeException e) {
                return null;
            }
        }

        @Override
        public java.util.Collection<ResourceLocation> getDependencies() {
            ResourceLocation parent = model == null ? null : model.getParentLocation();
            return parent == null || parent.getPath().startsWith("builtin/") ? com.google.common.collect.ImmutableList.of()
                    : com.google.common.collect.ImmutableList.of(parent);
        }

        @Override
        public java.util.Collection<ResourceLocation> getTextures() {
            resolveParents();
            java.util.Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
            for (var part : model.getElements()) {
                for (var face : part.mapFaces.values()) {
                    String name = model.resolveTextureName(face.texture);
                    if (!"missingno".equals(name)) out.add(new ResourceLocation(name));
                }
            }
            String particle = model.resolveTextureName("particle");
            if (!"missingno".equals(particle)) out.add(new ResourceLocation(particle));
            for (int i = 0; i < 5; i++) {
                String layer = model.resolveTextureName("layer" + i);
                if (!"missingno".equals(layer)) out.add(new ResourceLocation(layer));
            }
            return com.google.common.collect.ImmutableList.copyOf(out);
        }

        @Override
        public IModel retexture(com.google.common.collect.ImmutableMap<String, String> textures) {
            if (textures.isEmpty()) return this;
            return new VanillaModelWrapper(location, model.mcc$retextured(textures), uvlock, animation);
        }

        @Override
        public IModel uvlock(boolean value) {
            return value == uvlock ? this : new VanillaModelWrapper(location, model, value, animation);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel bake(
                legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState state,
                legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat format,
                java.util.function.Function<ResourceLocation, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite> getter) {
            resolveParents();
            if (model.getElements().isEmpty()) {
                // a generated item model: the layers' textures
                return new ItemLayerModel(model).bake(state, format, getter);
            }
            var whole = state.apply(java.util.Optional.empty()).orElse(
                    legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation.identity());
            var particle = getter.apply(new ResourceLocation(model.resolveTextureName("particle")));
            var builder = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.SimpleBakedModel.Builder(model, model.createOverrides())
                    .setTexture(particle);
            int index = -1;
            for (var part : model.getElements()) {
                index++;
                if (state.apply(java.util.Optional.of(legacyconnector.v1_12_2.net.minecraftforge.common.model.Models.getHiddenModelPart(
                        com.google.common.collect.ImmutableList.of(Integer.toString(index))))).isPresent()) continue;
                var joint = animation == null ? null : animation.getPartTransform(state, part, index);
                var transformation = joint == null ? whole : whole.compose(joint);
                boolean integer = legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation.isInteger(transformation.getMatrix());
                var rotation = part.partRotation;
                if (joint != null && rotation == null) { // Forge's: a face of an element with a rotation is not turned back onto the grid
                    rotation = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BlockPartRotation(
                            new legacyconnector.v1_12_2.org.lwjgl.util.vector.Vector3f(), legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.Axis.Y, 0.0F, false);
                }
                for (var face : part.mapFaces.entrySet()) {
                    var sprite = getter.apply(new ResourceLocation(model.resolveTextureName(face.getValue().texture)));
                    var quad = faceBakery.makeBakedQuad(part.positionFrom, part.positionTo, face.getValue(), sprite, face.getKey(), transformation,
                            rotation, uvlock, part.shade);
                    if (face.getValue().cullFace == null || !integer) builder.addGeneralQuad(quad);
                    else builder.addFaceQuad(whole.rotate(face.getValue().cullFace), quad);
                }
            }
            java.util.Map<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType,
                    legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation> transforms = new java.util.EnumMap<>(
                            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.class);
            transforms.putAll(PerspectiveMapWrapper.getTransforms(model.getAllTransforms()));
            transforms.putAll(PerspectiveMapWrapper.getTransforms(state));
            // Forge's: the item overrides of a baked json model bake it again for a stack with an animation
            return new PerspectiveMapWrapper(builder.makeBakedModel(), com.google.common.collect.ImmutableMap.copyOf(transforms)) {
                private legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList overrides;

                @Override
                public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList getOverrides() {
                    if (overrides == null) {
                        overrides = new legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.AnimationItemOverrideList(
                                VanillaModelWrapper.this, state, format, getter, super.getOverrides());
                    }
                    return overrides;
                }
            };
        }
    }
}
