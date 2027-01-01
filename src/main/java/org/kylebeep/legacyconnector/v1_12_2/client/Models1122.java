package org.kylebeep.legacyconnector.v1_12_2.client;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import javax.vecmath.Matrix4f;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.tuple.Pair;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * Baked models across the two games: a modern model seen by legacy code ({@link LegacyView}: quads converted to the legacy layout) and
 * a mod's own legacy model drawn by the game ({@link ModernView}: asks it for quads per state, side and render layer), plus the names
 * of legacy model locations in the modern model registry (a block variant is one meta of the modern block; an inventory model is the
 * model of each item subtype registered with it).
 */
public final class Models1122 {
    // the values are weak too: a wrapper holds the model it is kept under, and a model baked for one draw (an animated item) must go
    private static final Map<BakedModel, WeakReference<IBakedModel>> LEGACY = new WeakHashMap<>();
    private static final Map<IBakedModel, WeakReference<BakedModel>> MODERN = new WeakHashMap<>();

    /** The wrapper kept for a model, the same one for as long as somebody holds it. */
    private static <K, V> V wrapper(Map<K, WeakReference<V>> kept, K model, Function<K, V> make) {
        synchronized (kept) {
            var known = kept.get(model);
            V wrapper = known == null ? null : known.get();
            if (wrapper == null) kept.put(model, new WeakReference<>(wrapper = make.apply(model)));
            return wrapper;
        }
    }

    /** A new bake. */
    static void reloaded() {
        synchronized (LEGACY) {
            LEGACY.clear();
        }
        synchronized (MODERN) {
            MODERN.clear();
        }
        BLOCK_ONLY.clear();
    }

    private record LocationIndex(Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> modern,
            Map<IBlockState, net.minecraft.client.resources.model.ModelResourceLocation> states,
            Map<String, ModelResourceLocation> originals, Map<String, IBlockState> built) {}
    private static volatile LocationIndex locations;
    private static long locationGeneration;

    private static LocationIndex locationIndex() {
        for (;;) {
            long generation;
            synchronized (Models1122.class) {
                if (locations != null) return locations;
                generation = locationGeneration;
            }
            // State mappers and mesh definitions are mod callbacks; do not hold our lock while they run.
            LocationIndex built = buildLocations();
            synchronized (Models1122.class) {
                if (generation != locationGeneration) continue;
                if (locations == null) locations = built;
                return locations;
            }
        }
    }

    private Models1122() {}

    public static IBakedModel legacy(BakedModel modern) {
        if (modern == null) return null;
        if (modern instanceof ModernView view) return view.legacy;
        if (modern instanceof BlendedBlockItems1122.Picks picks) return legacy(picks.original());
        return wrapper(LEGACY, modern, LegacyView::new);
    }

    /**
     * A modern item model as 1.12 code sees it in the bake event's registry: its override list names the overrides of its json (1.12 baked
     * them into the model; Electroblob's Wizardry finds its wands by an override pointing at a generator model and replaces them). Picking
     * the model for a stack still goes through the modern overrides. Not cached: models shared by identical items keep their own listing.
     */
    public static IBakedModel legacyListing(BakedModel modern, List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverride> overrides) {
        if (overrides == null || overrides.isEmpty()) return legacy(modern);
        return new LegacyView(modern, List.copyOf(overrides));
    }

    /** The views of {@link #legacyVariant}, by modern location, until the locations change. */
    private static final Map<net.minecraft.client.resources.model.ModelResourceLocation, IBakedModel> VARIANTS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The model at a legacy location. A Forge variant with submodels is one baked model in 1.12, with the same quads whatever state it is asked with;
     * here it is a multipart block state, which has none without a state. Mods wrap such a model for the block and its item alike (AE2's turning models:
     * the items of its wireless access point and molecular assembler were invisible), so the view asks with the state of its location. The model of
     * a real 1.12 multipart file has no quads without a state in 1.12 either and stays as it is.
     */
    static IBakedModel legacyVariant(ModelResourceLocation name, net.minecraft.client.resources.model.ModelResourceLocation location, BakedModel model) {
        if (!(model instanceof net.minecraft.client.resources.model.MultiPartBakedModel)) return legacy(model);
        IBakedModel known = VARIANTS.get(location);
        if (known instanceof LegacyView view && view.modern == model) return known;
        BlockState own = org.kylebeep.legacyconnector.v1_12_2.Assets1122.isMultipart(name) ? null : stateAt(location);
        IBakedModel view = own == null ? legacy(model) : new LegacyView(model, null, own);
        VARIANTS.put(location, view);
        return view;
    }

    private static BlockState stateAt(net.minecraft.client.resources.model.ModelResourceLocation location) {
        for (BlockState state : BuiltInRegistries.BLOCK.get(location.id()).getStateDefinition().getPossibleStates()) {
            if (BlockModelShaper.stateToModelLocation(state).equals(location)) return state;
        }
        return null;
    }

    /** Whether this is a block variant's model as {@link #legacyVariant} gave it: put under an item's name it would be a multipart without quads. */
    static boolean isVariantView(IBakedModel model) {
        return model instanceof LegacyView view && view.own != null;
    }

    public static BakedModel modern(IBakedModel legacy) {
        if (legacy == null) return null;
        if (legacy instanceof LegacyView view) return view.modern;
        return wrapper(MODERN, legacy, ModernView::new);
    }

    private static final ThreadLocal<java.util.Set<Object>> BLOCK_ONLY_ACTIVE = ThreadLocal.withInitial(java.util.HashSet::new);
    private static final Map<IBakedModel, IBakedModel> BLOCK_ONLY = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * A mod's own model as the model of a block state its metadata cannot hold, with no item overrides. In 1.12 such a state (a
     * property only the mod's renderer uses, e.g. EnderIO's {@code render=} part) had its own blockstate variant with a plain JSON model;
     * here a state is one modern {@code meta} state, so it gets the model of the whole block, and that model's item overrides may ask
     * for the same state's model again: EnderIO's item override list collects the quads of its machine's render-part states, got its
     * own override list back for each and recursed until the creative tab crashed with a StackOverflowError.
     */
    public static IBakedModel withoutOverrides(IBakedModel model) {
        if (model == null || model instanceof LegacyView) return model;
        return BLOCK_ONLY.computeIfAbsent(model, BlockOnlyView::new);
    }

    /** A mod model whose item overrides are none (see {@link #withoutOverrides}). */
    private record BlockOnlyView(IBakedModel model) implements IBakedModel {
        @Override
        public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
            // asked again for its own quads while it is collecting them (EnderIO's QuadCollector gathers the "friendly" states' models, which are
            // all this one model here): the nested ask draws nothing instead of recursing until the stack is gone
            var active = BLOCK_ONLY_ACTIVE.get();
            if (!active.add(this)) return List.of();
            try {
                return model.getQuads(state, side, rand);
            } finally {
                active.remove(this);
            }
        }

        @Override
        public boolean isAmbientOcclusion() {
            return model.isAmbientOcclusion();
        }

        @Override
        public boolean isAmbientOcclusion(IBlockState state) {
            return model.isAmbientOcclusion(state);
        }

        @Override
        public boolean isGui3d() {
            return model.isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return model.isBuiltInRenderer();
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return model.getParticleTexture();
        }

        @Override
        @SuppressWarnings("deprecation")
        public ItemCameraTransforms getItemCameraTransforms() {
            return model.getItemCameraTransforms();
        }

        @Override
        public ItemOverrideList getOverrides() {
            return ItemOverrideList.NONE;
        }

        @Override
        public Pair<? extends IBakedModel, Matrix4f> handlePerspective(ItemCameraTransforms.TransformType type) {
            return model.handlePerspective(type);
        }
    }

    /** The model the game has under a legacy location (the missing model if none). */
    public static IBakedModel legacyModel(ModelResourceLocation location) {
        for (var modern : modernLocations(location)) {
            BakedModel model = gameModel(modern);
            if (model != null) return legacyVariant(location, modern, model);
        }
        return legacy(missingModern());
    }

    /** The model at one of the game's own locations, or null for none (the missing model is none): of the bake in progress, else of the last one. */
    public static BakedModel gameModel(net.minecraft.client.resources.model.ModelResourceLocation location) {
        var manager = Minecraft.getInstance().getModelManager();
        return modelOf(CustomModels1122.baking(), manager == null ? null : manager::getModel, manager == null ? null : manager.getMissingModel(), location);
    }

    /**
     * 1.12.2's ModelManager had the new models before it posted ModelBakeEvent. The game's manager keeps those of the last bake until all are baked, so on
     * a resource reload it is not asked: its missing model is not the new one and passed for a model, and a mod that bakes the variants of its blockstate
     * file itself kept that cube, with its old place in the atlas (RedstoneControl's gates were gone after F3+T).
     */
    static BakedModel modelOf(Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> baking,
            java.util.function.Function<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> managers, BakedModel managersMissing,
            net.minecraft.client.resources.model.ModelResourceLocation location) {
        if (baking != null) return CustomModels1122.present(baking, location);
        BakedModel model = managers == null ? null : managers.apply(location);
        return model == managersMissing ? null : model;
    }

    /** Whether the game has baked its block models (before that a state has none to look up). */
    public static boolean baked() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var renderer = mc == null ? null : mc.getBlockRenderer();
        return renderer != null && renderer.getBlockModelShaper().getModelManager().getMissingModel() != null;
    }

    /**
     * The game's missing model; during the first bake (ModelEvent.ModifyBakingResult, where mods' IModel.bake runs) the manager has none yet and
     * answers null for every location, so the one being baked stands in (a null baked model made Botania's special flowers and Astral Sorcery's
     * item colorization throw).
     */
    /**
     * The model 1.12 code gets before the game made its model manager (a mod's postInit runs while the game is still being built, where 1.12 had
     * baked its models already: mods read block textures and item colors there): no quads, the missing sprite.
     */
    public static IBakedModel unbaked() {
        return UNBAKED;
    }

    private static final IBakedModel UNBAKED = new IBakedModel() {
        @Override public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) { return List.of(); }
        @Override public boolean isAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean isBuiltInRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleTexture() {
            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        }
        @Override public ItemOverrideList getOverrides() { return ItemOverrideList.NONE; }
    };

    public static BakedModel missingModern() {
        var manager = Minecraft.getInstance().getModelManager();
        return missingOf(CustomModels1122.baking(), manager == null ? null : manager.getMissingModel());
    }

    /**
     * The missing model of the models being baked, else the manager's. 1.12.2's ModelManager took it from the new registry before it posted
     * ModelBakeEvent; the game's manager still has the one of the last bake then, so on a resource reload a mod that compares the new registry's
     * models with it found none missing (Extra Utilities 2: its blocks and items became the stand-ins after F3+T).
     */
    static BakedModel missingOf(java.util.Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> baking, BakedModel managers) {
        BakedModel fresh = baking == null ? null : baking.get(net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_VARIANT);
        return fresh != null ? fresh : managers;
    }

    /** Whether a baked model is a copy of the missing model (a cube of missing-texture faces, baked for a location whose json failed to load). */
    static boolean looksMissing(BakedModel model, BakedModel missing) {
        if (model == missing) return true;
        if (model instanceof ModernView || !(model instanceof net.minecraft.client.resources.model.SimpleBakedModel)) return false;
        try {
            var sprite = missing.getParticleIcon();
            if (model.getParticleIcon() != sprite) return false;
            var random = RandomSource.create(0);
            int mine = 0;
            int theirs = 0;
            for (var side : new net.minecraft.core.Direction[] {null, net.minecraft.core.Direction.DOWN, net.minecraft.core.Direction.UP, net.minecraft.core.Direction.NORTH,
                    net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST}) {
                for (var q : model.getQuads(null, side, random)) {
                    if (q.getSprite() != sprite) return false;
                    mine++;
                }
                theirs += missing.getQuads(null, side, random).size();
            }
            return mine == theirs;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** What a block's state mapper answered: the modern state locations by variant name. */
    private record Mapped(Object mapper, Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> byName) {}

    /** Kept until the next reload: a mod that puts a model per state asked its mapper for all states each time (23 s of one mod's every start). */
    private static final Map<Block, Mapped> MAPPED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The modern state locations of a block variant name given by a state mapper registered after the location map was built (Extra Utilities 2
     * registers its mappers inside ModelBakeEvent): the block's current mapper is run again, for that block only.
     */
    private static List<net.minecraft.client.resources.model.ModelResourceLocation> viaCurrentMapper(ModelResourceLocation location) {
        String variant = location.getVariant();
        if (variant.equals("inventory")) return null;
        try {
            var block = Registries1122.BLOCKS.find(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(location.getNamespace(), location.getPath()));
            if (block == null || !(block.mcc$modern instanceof Legacy1122Block modern)) return null;
            var mapper = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stateMapper(block);
            if (mapper == null) return null;
            String name = location.toString();
            Mapped known = MAPPED.get(block);
            if (known != null && known.mapper == mapper) {
                var found = known.byName.get(name);
                if (found != null) return found;
            }
            // not known, or a name the mapper did not give then: it is asked (again), it may name more states later in the event
            Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> byName = new HashMap<>();
            for (var e : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$ownStateModels(mapper, block).entrySet()) {
                BlockState state = org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(modern.stateForMeta(block.getMetaFromState(e.getKey()) & 15));
                var target = BlockModelShaper.stateToModelLocation(state);
                var found = byName.computeIfAbsent(e.getValue().toString(), k -> new ArrayList<>());
                if (!found.contains(target)) found.add(target);
            }
            MAPPED.put(block, new Mapped(mapper, byName));
            return byName.get(name);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Forgets the location map (models were reloaded; registrations may have changed). */
    public static synchronized void invalidate() {
        locationGeneration++;
        locations = null;
        VARIANTS.clear();
        MAPPED.clear();
    }

    /** Model files a mod put into 1.12's model loader by name, without a blockstate file: their key is {@code name#normal}; baked as standalone models. */
    private static volatile java.util.Set<net.minecraft.resources.ResourceLocation> namedFiles = java.util.Set.of();

    static void setNamedFiles(java.util.Collection<net.minecraft.resources.ResourceLocation> files) {
        namedFiles = java.util.Set.copyOf(files);
    }

    /** The modern locations a legacy model location stands for (several item subtypes may share an inventory model). */
    public static List<net.minecraft.client.resources.model.ModelResourceLocation> modernLocations(ModelResourceLocation location) {
        Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> map = locationIndex().modern();
        List<net.minecraft.client.resources.model.ModelResourceLocation> found = map.get(location.toString());
        String variant = location.getVariant();
        if (found != null) {
            // a block variant name known only as an item's model (the map was built while the block's state mapper answered nothing: Techguns'
            // mapper is empty until its ModelBakeEvent, then names the slab states, whose models it puts there): the block's states too
            if (!"inventory".equals(variant) && found.stream().allMatch(l -> "inventory".equals(l.getVariant()))) {
                List<net.minecraft.client.resources.model.ModelResourceLocation> states = viaCurrentMapper(location);
                if (states != null) {
                    List<net.minecraft.client.resources.model.ModelResourceLocation> both = new ArrayList<>(found);
                    for (var s : states) if (!both.contains(s)) both.add(s);
                    return both;
                }
            }
            return found;
        }
        var id = location.mcc$modern();
        // an item's "inventory" location that no subtype uses, because the mod registered its own model locations for them: a model put there (Tinkers'
        // table models: ModelBakeEvent copies the tool station's model to "tooltables#inventory", which 1.12 never drew) is not the item's model
        if ("inventory".equals(variant)) {
            try {
                var item = Registries1122.ITEMS.find(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(location.getNamespace(), location.getPath()));
                if (item != null) {
                    var own = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, 0);
                    if (own != null && !"inventory".equals(own.getVariant())) return List.of();
                }
            } catch (RuntimeException | LinkageError e) {
                // the plain location below
            }
        }
        List<net.minecraft.client.resources.model.ModelResourceLocation> viaMapper = viaCurrentMapper(location);
        if (viaMapper != null) return viaMapper;
        if (variant.equals("normal") && namedFiles.contains(id)) return List.of(net.minecraft.client.resources.model.ModelResourceLocation.standalone(id));
        if (id.getNamespace().equals("minecraft") && !"inventory".equals(variant)) {
            List<net.minecraft.client.resources.model.ModelResourceLocation> old = VANILLA.computeIfAbsent(location.toString(),
                    name -> org.kylebeep.legacyconnector.v1_12_2.VanillaLooks1122.named(id.getPath(), variant).stream()
                            .map(net.minecraft.client.renderer.block.BlockModelShaper::stateToModelLocation).toList());
            if (!old.isEmpty()) return old;
        }
        return List.of(new net.minecraft.client.resources.model.ModelResourceLocation(id, variant.equals("normal") ? "" : variant));
    }

    /** The places of the game's own blocks by 1.12.2's names, as they were asked for; the same for every bake. */
    private static final Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> VANILLA = new java.util.concurrent.ConcurrentHashMap<>();

    /** The metadata value each value of a block is drawn as, or null when all of them have states of their own (see Assets1122.metaAliases). */
    private static int[] metaAliases(Block block) {
        java.util.Set<Integer> held = new java.util.HashSet<>();
        for (IBlockState state : block.getBlockState().getValidStates()) held.add(block.getMetaFromState(state) & 15);
        return org.kylebeep.legacyconnector.v1_12_2.Assets1122.metaAliases(block, held);
    }

    private static LocationIndex buildLocations() {
        Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> map = new HashMap<>();
        Map<IBlockState, net.minecraft.client.resources.model.ModelResourceLocation> byState = new java.util.IdentityHashMap<>();
        Map<String, ModelResourceLocation> originals = new HashMap<>();
        Map<String, IBlockState> built = new HashMap<>();
        for (Block block : Registries1122.BLOCKS.getValues()) {
            if (!(block.mcc$modern instanceof Legacy1122Block modern)) continue;
            try {
                var mapper = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stateMapper(block);
                if (mapper == null) mapper = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.DefaultStateMapper();
                int[] aliases = metaAliases(block);
                java.util.Set<String> stored = new java.util.HashSet<>();
                boolean later = org.kylebeep.legacyconnector.v1_12_2.Assets1122.stateLooks().containsKey(block);
                Map<String, Integer> held = new java.util.LinkedHashMap<>();
                for (var e : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$ownStateModels(mapper, block).entrySet()) {
                    String name = e.getValue().toString();
                    originals.putIfAbsent(name, e.getValue());
                    var own = StatesBridge1122.metaHolds(e.getKey()) ? null : org.kylebeep.legacyconnector.v1_12_2.Assets1122.stateModel(name);
                    if (own != null) {
                        // a state beyond the metadata with a model of its own (see Assets1122.stateModel)
                        var target = net.minecraft.client.resources.model.ModelResourceLocation.standalone(own);
                        map.put(name, new ArrayList<>(List.of(target)));
                        byState.put(e.getKey(), target);
                        continue;
                    }
                    if (later) {
                        if (StatesBridge1122.metaHolds(e.getKey())) stored.add(name);
                        else built.putIfAbsent(name, e.getKey());
                    }
                    int meta = block.getMetaFromState(e.getKey()) & 15;
                    BlockState state = org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(modern.stateForMeta(meta));
                    var target = BlockModelShaper.stateToModelLocation(state);
                    var named = map.computeIfAbsent(name, k -> new ArrayList<>());
                    // once each: thousands of states may share a name (a cable's connections), and a mod may put its model once per state
                    if (!named.contains(target)) named.add(target);
                    if (aliases != null && StatesBridge1122.metaHolds(e.getKey())) held.put(name, meta);
                }
                built.keySet().removeAll(stored); // the name of a stored state is that state's model
                // the metadata values that only read as one of these states draw its model too (the default state, metadata 0, of a block saved as 2 to 5);
                // after the state's own, which answers for the name
                for (var e : held.entrySet()) {
                    for (int meta = 0; meta < 16; meta++) {
                        if (meta == e.getValue() || aliases[meta] != e.getValue()) continue;
                        var location = BlockModelShaper.stateToModelLocation(
                                org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(modern.stateForMeta(meta)));
                        var locations = map.get(e.getKey());
                        if (!locations.contains(location)) locations.add(location);
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                // a mapper reaching an API the layer lacks: this block's variants keep their plain names
            }
        }
        for (var item : ItemBridge1122.modItems()) {
            var subtypes = ItemBridge1122.variants(item);
            java.util.Set<String> beside = new java.util.HashSet<>();
            for (var m : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$modelsBeside(item)) beside.add(m.toString());
            // every subtype, past 15 too, and at least metadata 0-15 (CoFH's frames and capacitors have metadata 64, 128, 32000...; Techguns'
            // shared item: the magazines and rockets from metadata 16 on kept their flat placeholder models, since the built-in-renderer models
            // its ModelBakeEvent put under their names reached no modern item)
            // an item without subtypes whose mod named a model has that one only: 1.12.2 never asked for its plain name, and what is found under both names
            // took the item's place in turn (Thaumcraft's thaumometer, named "normal", without the size and turn of that variant)
            boolean named = subtypes.size() <= 1 && ItemBridge1122.subtypeMetas(item).stream()
                    .anyMatch(meta -> legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta) != null);
            for (int meta : ItemBridge1122.subtypeMetas(item)) {
                // a model registered for a subtype belongs to that subtype's modern item; an item with several subtypes has no stand-in for the
                // ones it does not list (the base subtype's item would take the model of every unlisted metadata: BuildCraft's engines showed
                // the model put last, whichever type it was meant for)
                var modern = subtypes.size() > 1 ? subtypes.get(meta) : ItemBridge1122.modern(item, meta);
                if (modern == null) continue;
                var mrl = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$model(item, meta);
                if (mrl == null && named) continue;
                String key = mrl != null ? mrl.toString() : item.getRegistryName() == null ? null : item.getRegistryName() + "#inventory";
                // a model of its own for a value the item never lists is not the item's: the item's model may ask for it by that name and would get itself
                if (key == null || !subtypes.containsKey(meta) && beside.contains(key)) continue;
                if (mrl != null) originals.putIfAbsent(key, mrl);
                var target = net.minecraft.client.resources.model.ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(modern));
                List<net.minecraft.client.resources.model.ModelResourceLocation> list = map.computeIfAbsent(key, k -> new ArrayList<>());
                if (!list.contains(target)) list.add(target);
            }
        }
        // models an item registered beside its own: found under their inventory location, baked as standalone models
        for (var e : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$allItemVariantModels().entrySet()) {
            map.putIfAbsent(e.getKey().contains("#") ? e.getKey() : e.getKey() + "#inventory", new ArrayList<>(List.of(net.minecraft.client.resources.model.ModelResourceLocation.standalone(e.getValue()))));
        }
        return new LocationIndex(map, byState, originals, built);
    }

    /** The standalone model location of each block state beyond its metadata that has a model of its own. */
    static Map<IBlockState, net.minecraft.client.resources.model.ModelResourceLocation> stateLocations() {
        return locationIndex().states();
    }

    /**
     * The model of a block state the metadata does not hold, as 1.12 baked it from the state's own variant (see Assets1122.stateModel),
     * or null when it has none. A model a mod's ModelBakeEvent put under the state's own name comes first, as in 1.12's registry.
     */
    public static IBakedModel stateModel(IBlockState state) {
        IBlockState own = StatesBridge1122.canonical(state);
        IBakedModel placed = PlacedModels1122.get(own);
        if (placed != null) return placed;
        BakedModel put = bakedLooks.get(own);
        if (put != null) return legacy(put);
        var target = locationIndex().states().get(own);
        if (target == null) {
            var looks = StateLooks1122.of(own.getBlock());
            BakedModel look = looks == null ? null : looks.look(own);
            return look == null ? null : legacy(look);
        }
        var manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(target);
        return model == null || model == manager.getMissingModel() ? null : legacy(model);
    }

    /** Models of states beyond the metadata as the last bake event left them, where they are neither a location's nor their metadata's. */
    private static volatile Map<IBlockState, BakedModel> bakedLooks = Map.of();

    /** After each bake event: the models put for such states, and the ones that kept their baked look (see BakedRegistry1122.keptLooks). */
    static void setBakedLooks(Map<IBlockState, BakedModel> put, Map<IBlockState, BakedModel> kept) {
        Map<IBlockState, BakedModel> all = new HashMap<>(kept);
        all.putAll(put);
        bakedLooks = all;
    }

    /** The state a legacy name stands for whose look is built when it is asked for (see StateLooks1122), or null. */
    static IBlockState builtState(String name) {
        return locationIndex().built().get(name);
    }

    /** Legacy names of the modern models of legacy mods (the keys ModelBakeEvent's registry shows). */
    public static Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> allLocations() {
        Map<String, List<net.minecraft.client.resources.model.ModelResourceLocation>> map = locationIndex().modern();
        return map;
    }

    /** The mapper's original object can carry data used by its custom model loader. */
    static ModelResourceLocation originalLocation(String key) {
        return locationIndex().originals().get(key);
    }

    /** A modern model as a legacy one. */
    public static final class LegacyView implements IBakedModel {
        final BakedModel modern;
        private ItemCameraTransforms transforms;
        /** The item overrides of the model's json, listed by {@code getOverrides().getOverrides()}; null: none listed. */
        private final List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverride> listed;
        /** The block state to ask a variant's model with when the mod names none (see {@link #legacyVariant}), or null. */
        final BlockState own;

        LegacyView(BakedModel modern) {
            this(modern, null);
        }

        LegacyView(BakedModel modern, List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverride> listed) {
            this(modern, listed, null);
        }

        LegacyView(BakedModel modern, List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverride> listed, BlockState own) {
            this.modern = modern;
            this.listed = listed;
            this.own = own;
        }

        public BakedModel mcc$modern() {
            return modern;
        }

        @Override
        public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
            BlockState modernState = state == null ? own : StatesBridge1122.toModern(state);
            List<net.minecraft.client.renderer.block.model.BakedQuad> quads;
            try {
                quads = ofLayer(modernState, Quads1122.direction(side), rand);
            } catch (RuntimeException e) {
                RenderErrors1122.report("reading a model's quads", e);
                return List.of();
            }
            List<BakedQuad> out = new ArrayList<>(quads.size());
            for (var q : quads) out.add(Quads1122.toLegacy(q));
            return out;
        }

        /**
         * The quads of the layer being drawn ({@code MinecraftForgeClient.getRenderLayer}), of all layers when there is none: Forge's multi-layer model
         * answered so, while a model of one layer never looked and gave its quads in every layer.
         */
        private List<net.minecraft.client.renderer.block.model.BakedQuad> ofLayer(BlockState state, net.minecraft.core.Direction side, long rand) {
            var layer = legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient.getRenderLayer();
            // a layer a mod added has no render type here: the model gives all it has, as 1.12's own models did whatever the layer
            var type = legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk.mcc$type(layer);
            if (type != null && state != null) {
                var none = net.neoforged.neoforge.client.model.data.ModelData.EMPTY;
                var quads = modern.getQuads(state, side, RandomSource.create(rand), none, type);
                if (!quads.isEmpty()) return quads;
                var types = modern.getRenderTypes(state, RandomSource.create(rand), none);
                if (types.contains(type)) return quads;
                if (types.asList().size() != 1) return layer == legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.SOLID ? solidPiece(state, side, rand, types) : quads;
            }
            return modern.getQuads(state, side, RandomSource.create(rand));
        }

        /** The solid piece of a layered model is drawn cut out today (Assets1122.renderTypeOf): it is the one in a layer its block does not ask for,
         * and when the block asks for them all, the one that takes the solid piece in. */
        private List<net.minecraft.client.renderer.block.model.BakedQuad> solidPiece(BlockState state, net.minecraft.core.Direction side, long rand,
                net.neoforged.neoforge.client.ChunkRenderTypeSet types) {
            IBlockState legacy = state.getBlock() instanceof Legacy1122Block ? StatesBridge1122.toLegacy(state) : null;
            List<net.minecraft.client.renderer.block.model.BakedQuad> out = new ArrayList<>();
            if (legacy == null) return out;
            boolean found = false;
            for (var type : types) {
                if (legacy.getBlock().canRenderInLayer(legacy, layer(type))) continue;
                found = true;
                out.addAll(modern.getQuads(state, side, RandomSource.create(rand), net.neoforged.neoforge.client.model.data.ModelData.EMPTY, type));
            }
            if (!found && legacy.getBlock().canRenderInLayer(legacy, legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.SOLID)) {
                var cutout = net.minecraft.client.renderer.RenderType.cutout();
                var type = types.contains(cutout) ? cutout : net.minecraft.client.renderer.RenderType.cutoutMipped();
                if (types.contains(type)) return modern.getQuads(state, side, RandomSource.create(rand), net.neoforged.neoforge.client.model.data.ModelData.EMPTY, type);
            }
            return out;
        }

        @Override
        public boolean isAmbientOcclusion() {
            return modern.useAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return modern.isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return modern.isCustomRenderer();
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return Quads1122.legacySprite(modern.getParticleIcon());
        }

        @Override
        public ItemCameraTransforms getItemCameraTransforms() {
            if (transforms == null) transforms = ItemCameraTransforms.mcc$of(modern.getTransforms());
            return transforms;
        }

        @Override
        public ItemOverrideList getOverrides() {
            return new ItemOverrideList(listed == null ? List.of() : listed) {
                @Override
                public IBakedModel handleItemState(IBakedModel originalModel, ItemStack stack, World world, EntityLivingBase entity) {
                    var level = Minecraft.getInstance().level;
                    var living = entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
                    BakedModel resolved = modern.getOverrides().resolve(modern, Stacks1122.toModern(stack), level, living, 0);
                    return resolved == null || resolved == modern ? originalModel : legacy(resolved);
                }
            };
        }
    }

    /** The legacy render layer a modern render type is drawn in (MinecraftForgeClient.getRenderLayer while a model is asked). */
    public static legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer layer(net.minecraft.client.renderer.RenderType type) {
        if (type == null) return null;
        if (type == net.minecraft.client.renderer.RenderType.translucent()) return legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.TRANSLUCENT;
        if (type == net.minecraft.client.renderer.RenderType.cutout()) return legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.CUTOUT;
        if (type == net.minecraft.client.renderer.RenderType.cutoutMipped()) return legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.CUTOUT_MIPPED;
        return legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.SOLID;
    }

    /** The layers a block asks to be drawn in; null for none or only the solid one, the default: the layer the model's own json gave stays. */
    private static net.neoforged.neoforge.client.ChunkRenderTypeSet askedLayers(IBlockState state) {
        if (state == null) return null;
        var block = state.getBlock();
        List<net.minecraft.client.renderer.RenderType> types = legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk.mcc$types(layer -> block.canRenderInLayer(state, layer));
        if (types.isEmpty() || types.size() == 1 && types.get(0) == net.minecraft.client.renderer.RenderType.solid()) return null;
        return net.neoforged.neoforge.client.ChunkRenderTypeSet.of(types.toArray(new net.minecraft.client.renderer.RenderType[0]));
    }

    /**
     * A model of a mod's loader as the model of a block's state. A loader that sets its textures on a json model answers a model of the game, which knows no
     * layer: drawn solid, an ore's overlay hid the rock behind it. It is drawn in the layers its block asks for, as a mod's own model is.
     * The missing model stays as it is: a mod that puts its own model where that one stands has to recognise it.
     *
     * @param models the models being baked
     */
    static BakedModel ofBlock(BakedModel model, Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models) {
        if (model == null || model instanceof ModernView || model instanceof InLayersOfBlock) return model;
        BakedModel missing = missingOf(models, null);
        return missing != null && looksMissing(model, missing) ? model : new InLayersOfBlock(model);
    }

    private static final class InLayersOfBlock extends net.neoforged.neoforge.client.model.BakedModelWrapper<BakedModel> {
        InLayersOfBlock(BakedModel model) {
            super(model);
        }

        @Override
        public net.neoforged.neoforge.client.ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand,
                net.neoforged.neoforge.client.model.data.ModelData data) {
            try {
                var asked = state != null && state.getBlock() instanceof Legacy1122Block ? askedLayers(StatesBridge1122.toLegacy(state)) : null;
                if (asked != null) return asked;
            } catch (RuntimeException | LinkageError e) {
                // a layer check that needs a world: the model's own layers
            }
            return super.getRenderTypes(state, rand, data);
        }
    }

    /** Whether the model asks its block for the layers each time by itself. */
    static boolean asksLayers(BakedModel model) {
        return model instanceof InLayersOfBlock;
    }

    /** The legacy (actual, extended) state of a block position, computed in {@code getModelData}. */
    static final net.neoforged.neoforge.client.model.data.ModelProperty<IBlockState> LEGACY_STATE = new net.neoforged.neoforge.client.model.data.ModelProperty<>();

    /** The models a block's model picks from by the state at the position, or null for one that is drawn as it is (ActualStateModels1122). */
    public static java.util.Collection<BakedModel> choices(BakedModel model) {
        return ActualStateModels1122.choices(model);
    }

    /** Whether some of {@link #choices} are built only when they are drawn. */
    public static boolean buildsLater(BakedModel model) {
        return ActualStateModels1122.buildsLater(model);
    }

    /** A mod's legacy model as a modern one. */
    public static final class ModernView implements BakedModel {
        final IBakedModel legacy;
        private net.minecraft.client.renderer.block.model.ItemTransforms transforms;

        ModernView(IBakedModel legacy) {
            this.legacy = legacy;
        }

        public IBakedModel mcc$legacy() {
            return legacy;
        }

        @Override
        public List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(BlockState state, net.minecraft.core.Direction side, RandomSource rand) {
            return quads(state, side, rand, null, null);
        }

        @Override
        public List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(BlockState state, net.minecraft.core.Direction side, RandomSource rand,
                net.neoforged.neoforge.client.model.data.ModelData data, net.minecraft.client.renderer.RenderType renderType) {
            IBlockState given = data == null ? null : data.get(LEGACY_STATE);
            return org.kylebeep.legacyconnector.client.FaintCutout.ofLegacyModel(renderType, type -> quads(state, side, rand, type, given), () -> layers(state, rand, data));
        }

        /**
         * Forge 1.12 asked the block for the state a model draws: {@code getActualState} (connections...) and {@code getExtendedState}
         * (unlisted render properties, which custom models such as Thaumcraft's crystals cast to IExtendedBlockState). The modern renderer gives the
         * model only the stored state, so the legacy state is worked out here, where the position is known, and travels as model data.
         */
        @Override
        public net.neoforged.neoforge.client.model.data.ModelData getModelData(net.minecraft.world.level.BlockAndTintGetter level,
                net.minecraft.core.BlockPos pos, BlockState state, net.neoforged.neoforge.client.model.data.ModelData modelData) {
            if (state == null || !(state.getBlock() instanceof Legacy1122Block)) return modelData;
            try {
                IBlockState base = StatesBridge1122.toLegacy(state);
                if (base == null) return modelData;
                var access = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.access(level);
                var legacyPos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ());
                IBlockState actual = base.getBlock().getActualState(base, access, legacyPos);
                IBlockState extended = base.getBlock().getExtendedState(actual == null ? base : actual, access, legacyPos);
                if (extended == null || extended == base) return modelData;
                return modelData.derive().with(LEGACY_STATE, extended).build();
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("asking a legacy block for its actual/extended state", e);
                return modelData;
            }
        }

        private List<net.minecraft.client.renderer.block.model.BakedQuad> quads(BlockState state, net.minecraft.core.Direction side, RandomSource rand,
                net.minecraft.client.renderer.RenderType renderType, IBlockState given) {
            var previous = legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient.getRenderLayer();
            legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(layer(renderType));
            try {
                IBlockState legacyState = given != null ? given : state == null ? null : StatesBridge1122.toLegacy(state);
                List<BakedQuad> quads = legacy.getQuads(legacyState, Quads1122.facing(side), rand.nextLong());
                if (quads == null || quads.isEmpty()) return List.of();
                List<net.minecraft.client.renderer.block.model.BakedQuad> out = new ArrayList<>(quads.size());
                for (BakedQuad q : quads) if (q != null) out.add(Quads1122.toModern(q));
                return renderType == net.minecraft.client.renderer.RenderType.translucent()
                        ? org.kylebeep.legacyconnector.core.client.SeeThroughLayers.apart(out) : out;
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                // a model that relays to "its" model of another state (EnderIO's RelayingBakedModel: its render= states are one meta state here) can
                // ask itself forever; that must cost the block its drawing, not the client
                RenderErrors1122.report("asking a legacy model " + legacy.getClass().getName() + " for quads", e instanceof StackOverflowError so ? new RuntimeException(so.toString()) : e);
                return List.of();
            } finally {
                legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(previous);
            }
        }

        /**
         * 1.12 drew a block in every terrain layer its {@code canRenderInLayer} accepted, asking the model for that layer's quads (a CodeChickenLib
         * bakery model bakes cutout quads only). The modern default takes the layer from the model's own json, which a model a mod made in code lacks.
         */
        @Override
        public net.neoforged.neoforge.client.ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand,
                net.neoforged.neoforge.client.model.data.ModelData data) {
            return org.kylebeep.legacyconnector.client.FaintCutout.layersOfLegacyModel(layers(state, rand, data));
        }

        private net.neoforged.neoforge.client.ChunkRenderTypeSet layers(BlockState state, RandomSource rand, net.neoforged.neoforge.client.model.data.ModelData data) {
            if (state != null && state.getBlock() instanceof Legacy1122Block) {
                try {
                    IBlockState given = data == null ? null : data.get(LEGACY_STATE);
                    var asked = askedLayers(given != null ? given : StatesBridge1122.toLegacy(state));
                    if (asked != null) return asked;
                } catch (RuntimeException | LinkageError e) {
                    // a layer check that needs a world: the default layers
                }
            }
            return BakedModel.super.getRenderTypes(state, rand, data);
        }

        @Override
        public boolean useAmbientOcclusion() {
            try {
                return legacy.isAmbientOcclusion();
            } catch (RuntimeException e) {
                return true;
            }
        }

        @Override
        public boolean isGui3d() {
            try {
                return legacy.isGui3d();
            } catch (RuntimeException e) {
                return true;
            }
        }

        @Override
        public boolean usesBlockLight() {
            return isGui3d();
        }

        @Override
        public boolean isCustomRenderer() {
            try {
                return legacy.isBuiltInRenderer();
            } catch (RuntimeException e) {
                return false;
            }
        }

        @Override
        public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon() {
            net.minecraft.client.renderer.texture.TextureAtlasSprite sprite = null;
            try {
                TextureAtlasSprite legacySprite = legacy.getParticleTexture();
                if (legacySprite != null) sprite = legacySprite.mcc$modern();
            } catch (RuntimeException e) {
                // the missing sprite
            }
            return sprite != null ? sprite : Quads1122.missingSprite();
        }

        @Override
        public net.minecraft.client.renderer.block.model.ItemTransforms getTransforms() {
            if (transforms == null) {
                try {
                    transforms = legacy.getItemCameraTransforms().mcc$modern();
                } catch (RuntimeException e) {
                    transforms = net.minecraft.client.renderer.block.model.ItemTransforms.NO_TRANSFORMS;
                }
            }
            return transforms;
        }

        @Override
        public net.minecraft.client.renderer.block.model.ItemOverrides getOverrides() {
            return new net.minecraft.client.renderer.block.model.ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel model, net.minecraft.world.item.ItemStack stack, net.minecraft.client.multiplayer.ClientLevel level,
                        net.minecraft.world.entity.LivingEntity entity, int seed) {
                    try {
                        ItemOverrideList overrides = legacy.getOverrides();
                        if (overrides == null) return model;
                        World world = level == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
                        EntityLivingBase living = entity == null ? null
                                : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(entity) instanceof EntityLivingBase l ? l : null;
                        // the hand's own legacy stack when the stack is held: getters compare it with the active stack by identity
                        IBakedModel result = overrides.handleItemState(legacy, ItemProperties1122.stackFor(stack, entity, living), world, living);
                        return result == null || result == legacy ? model : modern(result);
                    } catch (RuntimeException | LinkageError e) {
                        RenderErrors1122.report("resolving a legacy model's item overrides", e);
                        return model;
                    }
                }
            };
        }

        /** An item model's quads are drawn in the order the model lists them, as 1.12.2 did. */
        @Override
        public List<net.minecraft.client.renderer.RenderType> getRenderTypes(net.minecraft.world.item.ItemStack stack, boolean fabulous) {
            return org.kylebeep.legacyconnector.client.DrawnInOrder.of(BakedModel.super.getRenderTypes(stack, fabulous));
        }

        /** The legacy perspective handler picks the model and the matrix of a display type (Forge 1.12's handlePerspective). */
        @Override
        public BakedModel applyTransform(net.minecraft.world.item.ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack pose, boolean leftHand) {
            return applyTransform(context, pose, leftHand, CodeModels18.written(legacy));
        }

        /** {@code of18}: the model was written for 1.8, whose transforms sat at another place of the drawing, see {@link CodeModels18}. */
        BakedModel applyTransform(net.minecraft.world.item.ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack pose, boolean leftHand, boolean of18) {
            Pair<? extends IBakedModel, Matrix4f> pair;
            org.joml.Matrix4f matrix;
            try {
                var type = ItemCameraTransforms.TransformType.mcc$of(of18 ? CodeModels18.rightHand(context) : context);
                CodeModels18.ask();
                pair = PerspectiveDraw1122.perspective(legacy, pose, () -> legacy.handlePerspective(type));
                Matrix4f m = pair == null ? null : pair.getRight();
                matrix = m == null ? null : new legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation(m).mcc$joml();
                if (of18 && pair != null && !CodeModels18.gaveGames()) {
                    IBakedModel drawn = pair.getLeft() == null ? legacy : pair.getLeft();
                    matrix = CodeModels18.modern(context, matrix, legacy.isGui3d(), drawn.isBuiltInRenderer());
                }
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("a legacy model's perspective transform", e);
                return this;
            }
            if (pair == null) return this;
            if (matrix != null) {
                if (leftHand) {
                    // flip * matrix * flip: JOML's mul changes the receiver, so the chain must not start on (and then multiply by) flip itself,
                    // which gave (flip * matrix)^2 and drew left-hand items with a perspective handler far off (shields floating beside the offhand)
                    org.joml.Matrix4f flip = new org.joml.Matrix4f().scaling(-1, 1, 1);
                    matrix = new org.joml.Matrix4f(flip).mul(matrix).mul(flip);
                }
                pose.last().pose().mul(matrix);
                org.joml.Matrix3f normal = new org.joml.Matrix3f(matrix);
                if (Math.abs(normal.determinant()) > 1.0E-12F) {
                    normal.invert().transpose();
                    // the game packs a vertex normal in signed bytes and its shaders expect unit length: a transform that scales the model (a
                    // 3D item's gui or ground matrix, 0.1 to 0.5) would make the inverse-transpose longer than 1, so every item lit by the
                    // normal drew black (Galacticraft's rockets and buggy in the gui); vanilla's PoseStack.scale keeps the normal matrix unit as well
                    float k = (float) Math.cbrt(Math.abs(normal.determinant()));
                    if (k > 1.0E-6F && Float.isFinite(k)) normal.scale(1.0F / k);
                    pose.last().normal().mul(normal);
                }
            }
            IBakedModel chosen = pair.getLeft();
            return chosen == null || chosen == legacy ? this : modern(chosen);
        }
    }
}
