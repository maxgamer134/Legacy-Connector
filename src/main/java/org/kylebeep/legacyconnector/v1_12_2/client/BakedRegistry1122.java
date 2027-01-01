package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.resources.model.BakedModel;

/** The modern baked model map as ModelBakeEvent's registry: keyed by legacy locations (see {@link Models1122#modernLocations}). */
public final class BakedRegistry1122 extends legacyconnector.v1_12_2.net.minecraft.util.registry.RegistrySimple<ModelResourceLocation, IBakedModel> {
    // a RegistrySimple: mods cast ModelBakeEvent.getModelRegistry() to it (OpenComputers' ModelInitialization)
    private final Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models;
    int replaced;

    public BakedRegistry1122(Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models) {
        this.models = models;
    }

    /**
     * The registry's own map (mods read it past the registry: {@code registryObjects}), as a view: asked by name like {@link #getObject}, and listing
     * every key with its model when it is walked. The listing is kept until a model is put; the bake event's registry, whose models still change
     * underneath, lists anew each time.
     */
    @Override
    protected Map<ModelResourceLocation, IBakedModel> createUnderlyingMap() {
        return new java.util.AbstractMap<>() {
            private Set<Entry<ModelResourceLocation, IBakedModel>> listing;

            @Override
            public IBakedModel get(Object key) {
                return key instanceof ModelResourceLocation name ? getObject(name) : null;
            }

            @Override
            public boolean containsKey(Object key) {
                return get(key) != null;
            }

            @Override
            public IBakedModel put(ModelResourceLocation key, IBakedModel value) {
                IBakedModel before = getObject(key);
                putObject(key, value);
                listing = null;
                return before;
            }

            @Override
            public Set<Entry<ModelResourceLocation, IBakedModel>> entrySet() {
                Set<Entry<ModelResourceLocation, IBakedModel>> known = listing;
                if (known != null && puts == replaced && models != CustomModels1122.baking()) return known;
                Map<ModelResourceLocation, IBakedModel> all = new java.util.LinkedHashMap<>();
                for (ModelResourceLocation key : getKeys()) {
                    IBakedModel model = getObject(key);
                    if (model != null) all.put(key, model);
                }
                puts = replaced;
                return listing = java.util.Collections.unmodifiableSet(all.entrySet());
            }

            private int puts;
        };
    }

    /** Whether this shows the given model map. */
    public boolean shows(Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> map) {
        return models == map;
    }

    @Override
    public IBakedModel getObject(ModelResourceLocation name) {
        if (name == null) return null;
        BakedModel[] override = LoaderChildModel1122.overrideSlot(name.toString());
        if (override != null) return Models1122.legacy(override[0]);
        IBakedModel own = statesPut.get(name.toString());
        if (own != null) return own;
        own = builtLater(name);
        if (own != null) return own;
        for (var modern : Models1122.modernLocations(name)) {
            BakedModel model = models.get(modern);
            BakedModel first = before.get(modern);
            if (first != null && org.kylebeep.legacyconnector.v1_12_2.Assets1122.looksLikeItsMeta(name.toString())) model = first;
            if (model != null) {
                // 1.12 gave every location whose json failed to load the missing model itself; the modern bake draws a copy of it per location, and a
                // mod that asks "is this the missing model" (Extra Utilities 2 decides whether a json overrides its built-in models) must see it
                BakedModel missing = models.get(net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_VARIANT);
                if (missing != null && model != missing && (standsIn(modern, model, org.kylebeep.legacyconnector.v1_12_2.Assets1122.isStandIn(modern))
                        || Models1122.looksMissing(model, missing))) model = missing;
                if (model == missing && !known(name, modern)) continue;
                if (model != missing && "inventory".equals(name.getVariant())
                        && model.getOverrides() != net.minecraft.client.renderer.block.model.ItemOverrides.EMPTY) {
                    return Models1122.legacyListing(model, jsonOverrides(name));
                }
                return Models1122.legacyVariant(name, modern, model);
            }
        }
        return null;
    }

    /**
     * The model of a name whose look is built when it is asked for: 1.12's registry had it baked, and a mod may take it to draw or to wrap it. What it
     * gets builds the look only when it is asked for something, so that a mod that goes over all names builds none.
     */
    private IBakedModel builtLater(ModelResourceLocation name) {
        String key = name.toString();
        var state = Models1122.builtState(key);
        var looks = state == null ? null : StateLooks1122.of(state.getBlock());
        if (looks == null) return null;
        return Models1122.legacy(built.computeIfAbsent(key, k -> new StateLooks1122.Named(looks, state, () -> {
            for (var modern : Models1122.modernLocations(name)) {
                BakedModel model = before.getOrDefault(modern, models.get(modern));
                if (model != null) return model;
            }
            return models.get(net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_VARIANT);
        })));
    }

    private final Map<String, BakedModel> built = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Whether a model is only the layer's stand-in for one the mod has no file for. An item's stand-in is the empty built-in model or the plain cube
     * of its block, and only as long as nothing was put in its place: Extra Utilities 2 puts the models of its items where it finds the missing
     * model, and left its tools empty and its blocks grey cubes.
     */
    static boolean standsIn(net.minecraft.client.resources.model.ModelResourceLocation location, BakedModel model, boolean marked) {
        return marked && (!"inventory".equals(location.getVariant()) || model instanceof net.minecraft.client.resources.model.BuiltInModel
                || model instanceof net.minecraft.client.resources.model.SimpleBakedModel);
    }

    /**
     * Whether the registry has a name at all, though its model is the missing one. A map that bakes on demand answers the missing model for any name;
     * 1.12's registry had nothing there, and a mod that then bakes the model itself and puts it (the models its item overrides name) must see that.
     */
    private boolean known(ModelResourceLocation name, net.minecraft.client.resources.model.ModelResourceLocation modern) {
        // a map that bakes on demand has any location one asks for and lists none
        boolean onDemand = models.size() == 0 && !models.isEmpty();
        return !onDemand || registered(modern) || Models1122.allLocations().containsKey(name.toString());
    }

    /** Whether a full bake has a model at this location in any case: an item's, or a block state's. */
    private static boolean registered(net.minecraft.client.resources.model.ModelResourceLocation modern) {
        if (net.minecraft.client.resources.model.ModelResourceLocation.INVENTORY_VARIANT.equals(modern.variant())) {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(modern.id());
        }
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(modern.id()).orElse(null);
        if (block == null) return false;
        for (var state : block.getStateDefinition().getPossibleStates()) {
            if (net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state).equals(modern)) return true;
        }
        return false;
    }

    private final Map<ModelResourceLocation, java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverride>> listings = new java.util.HashMap<>();

    /** The overrides an item model's json lists (models/item/<name>.json, as 1.12 loaded an inventory variant without a blockstate). */
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverride> jsonOverrides(ModelResourceLocation name) {
        return listings.computeIfAbsent(name, n -> {
            try {
                var model = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.getModel(
                        new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(n.getNamespace(), "item/" + n.getPath()));
                var json = model == null ? null : model.asVanillaModel().orElse(null);
                return json == null || json.getOverrides() == null ? java.util.List.of() : java.util.List.copyOf(json.getOverrides());
            } catch (Exception | LinkageError e) {
                return java.util.List.of();
            }
        });
    }

    @Override
    public void putObject(ModelResourceLocation key, IBakedModel value) {
        if (key == null || value == null) return;
        BakedModel modern = Models1122.modern(value);
        putByName.put(key.toString(), modern);
        BakedModel[] override = LoaderChildModel1122.overrideSlot(key.toString());
        if (override != null) {
            override[0] = modern;
            replaced++;
            return;
        }
        // a variant of block states the metadata does not hold (Techguns puts a model for every stairs shape, which getActualState works out):
        // kept per state for ActualStateModels1122, and not written over the metadata state's model (the last shape put won every stair)
        List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> states = statesNamed(key);
        List<net.minecraft.client.resources.model.ModelResourceLocation> places = Models1122.modernLocations(key);
        if (standing(key, value, modern, states, places)) return;
        boolean beyondMeta = !states.isEmpty()
                && beyond.computeIfAbsent(key.toString(), k -> states.stream().noneMatch(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122::metaHolds));
        if (beyondMeta) {
            if (statesWritten.put(key.toString(), modern) != modern) {
                for (var state : states) stateModels.put(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.canonical(state), modern);
            }
            if (statesPut.put(key.toString(), value) != value) replaced++;
        }
        boolean skipped = false;
        for (var location : places) {
            if (beyondMeta && !"inventory".equals(location.getVariant())
                    || Models1122.isVariantView(value) && "inventory".equals(location.getVariant())) { // a view put back unchanged: the item keeps its own model
                skipped = true;
                continue;
            }
            // asked for, not taken from put: a map that bakes on demand answers null there, and bakes what it is asked for
            BakedModel old = keepsLooks(states) && !before.containsKey(location) ? models.get(location) : null;
            models.put(location, modern);
            if (old != null && old != modern) before.put(location, old);
            replaced++;
            String other = writtenBy.get(location);
            if (other != null && !other.equals(key.toString())) standing.remove(other);
            if (places.size() > 1) writtenBy.put(location, key.toString());
        }
        if (places.size() > 1 && !skipped) standing.put(key.toString(), new Standing(value, states, places));
        else standing.remove(key.toString());
    }

    /** What a name was given last, and the states and places it stood for then. */
    private record Standing(IBakedModel model, List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> states,
            List<net.minecraft.client.resources.model.ModelResourceLocation> places) {}

    /** The names of more than one place whose model stands at all of them; a name leaves when another one writes over a place of its. */
    private final Map<String, Standing> standing = new java.util.HashMap<>();
    /** The name that wrote a place last, for names of more than one place. */
    private final Map<net.minecraft.client.resources.model.ModelResourceLocation, String> writtenBy = new java.util.HashMap<>();

    /**
     * Whether this very model already stands at every place of the name. 1.12 kept one entry per name, so a mod that goes over a block's states and
     * puts the block's model under the name of each (thousands of states of two names) wrote one entry again; here a name may have hundreds of places.
     */
    private boolean standing(ModelResourceLocation key, IBakedModel value, BakedModel modern,
            List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> states, List<net.minecraft.client.resources.model.ModelResourceLocation> places) {
        Standing known = standing.get(key.toString());
        // the same lists, not equal ones: a state mapper that names other states later in the event gives new ones
        return known != null && known.model() == value && known.states() == states && known.places() == places && models.get(places.get(0)) == modern;
    }

    /** Whether the block of these states has states beyond its metadata that look like their metadata's state ({@link #keptLooks}). */
    private boolean keepsLooks(List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> states) {
        if (states.isEmpty()) return false;
        var names = named.get(states.get(0).getBlock());
        return names != null && lookalikes.computeIfAbsent(states.get(0).getBlock(),
                b -> names.keySet().stream().anyMatch(org.kylebeep.legacyconnector.v1_12_2.Assets1122::looksLikeItsMeta));
    }

    private final Map<legacyconnector.v1_12_2.net.minecraft.block.Block, Boolean> lookalikes = new java.util.IdentityHashMap<>();

    /** The models of metadata states a mod's own were put in place of, as baked. */
    private final Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> before = new java.util.HashMap<>();

    /**
     * The baked model of the states beyond the metadata that look like their metadata's state, where a mod put its own model in that state's place
     * only. 1.12 baked one model per variant, so those kept theirs (a mod's smart model is put under {@code render=auto} and draws the block's
     * item with the plain model of {@code render=front}, the same cube in the block's file).
     */
    Map<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState, BakedModel> keptLooks() {
        Map<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState, BakedModel> kept = new java.util.HashMap<>();
        if (before.isEmpty()) return kept;
        for (var byBlock : named.entrySet()) {
            var block = byBlock.getKey();
            if (!(block.mcc$modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block modern)) continue;
            for (var e : byBlock.getValue().entrySet()) {
                if (!org.kylebeep.legacyconnector.v1_12_2.Assets1122.looksLikeItsMeta(e.getKey())) continue;
                for (var state : e.getValue()) {
                    try {
                        var location = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(
                                org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(modern.stateForMeta(block.getMetaFromState(state) & 15)));
                        BakedModel look = before.get(location);
                        if (look != null) kept.put(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.canonical(state), look);
                    } catch (RuntimeException | LinkageError ex) {
                        // a block that cannot name the metadata of this state: it draws its metadata's model
                    }
                }
            }
        }
        return kept;
    }

    /** Every model put, by the legacy name it was put under (an item mesh may name a block state's model). */
    final Map<String, BakedModel> putByName = new java.util.HashMap<>();

    /** Per name of states beyond the metadata: the model they all have, so one put again is not written to each again. */
    private final Map<String, BakedModel> statesWritten = new java.util.HashMap<>();
    /** Per such name: the very object the mod put, which 1.12's registry gave back. */
    private final Map<String, IBakedModel> statesPut = new java.util.HashMap<>();
    /** Models put for block states beyond their metadata, by (canonical) legacy state. */
    final Map<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState, BakedModel> stateModels = new java.util.HashMap<>();
    /** Per variant name with states: whether the metadata holds none of them. Kept, since a mod may put a model for each of thousands of states of one name. */
    private final Map<String, Boolean> beyond = new java.util.HashMap<>();
    /** Per block: its state mapper's variant names and the states they stand for (the mapper as it answers during the event). */
    private final Map<legacyconnector.v1_12_2.net.minecraft.block.Block, Map<String, List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState>>> named =
            new java.util.IdentityHashMap<>();

    /** The legacy states of a mod block a variant name stands for (none for an inventory name or a name no block's mapper gives). */
    private List<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> statesNamed(ModelResourceLocation key) {
        String variant = key.getVariant();
        if (variant == null || variant.equals("inventory")) return List.of();
        try {
            var block = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.find(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(key.getNamespace(), key.getPath()));
            if (block == null || !(block.mcc$modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return List.of();
            var byName = named.get(block);
            if (byName == null) {
                byName = new java.util.HashMap<>();
                var mapper = legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$stateMapper(block);
                if (mapper == null) mapper = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.DefaultStateMapper();
                for (var e : legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.mcc$ownStateModels(mapper, block).entrySet()) {
                    byName.computeIfAbsent(e.getValue().toString(), k -> new ArrayList<>()).add(e.getKey());
                }
                // an empty answer (a mapper that names nothing yet) is not kept: it may name the states later in the event
                if (!byName.isEmpty()) named.put(block, byName);
            }
            return byName.getOrDefault(key.toString(), List.of());
        } catch (RuntimeException | LinkageError e) {
            return List.of();
        }
    }

    @Override
    public Set<ModelResourceLocation> getKeys() {
        Set<ModelResourceLocation> keys = new LinkedHashSet<>();
        for (String k : Models1122.allLocations().keySet()) keys.add(new ModelResourceLocation(k));
        // 1.12's registry also held the models item overrides name, at their location as an inventory variant
        for (String k : LoaderChildModel1122.overrideRegistryKeys()) keys.add(new ModelResourceLocation(k));
        return keys;
    }

    @Override
    public boolean containsKey(ModelResourceLocation key) {
        return getObject(key) != null;
    }

    @Override
    public Iterator<IBakedModel> iterator() {
        List<IBakedModel> values = new ArrayList<>();
        for (ModelResourceLocation key : getKeys()) {
            IBakedModel model = getObject(key);
            if (model != null) values.add(model);
        }
        return values.iterator();
    }
}
