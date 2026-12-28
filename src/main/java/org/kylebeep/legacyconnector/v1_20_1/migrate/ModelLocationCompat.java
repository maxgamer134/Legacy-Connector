package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import net.minecraft.client.renderer.ItemModelShaper;
import net.minecraft.client.renderer.block.BlockModelShaper;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * The boundary between 1.20.1's model locations and 1.21.1's.
 *
 * <p>In Forge 1.20.1 {@code ModelResourceLocation extends Identifier} (path plus variant); in 1.21.1 it is an unrelated record ({@code id},
 * {@code variant}). Translated code sees {@link LegacyModelResourceLocation}, a Identifier subclass that carries the variant (the loader maps the class
 * name), so it keeps compiling-shape: model locations passed as ResourceLocations, kept in {@code Map<Identifier, ...>}, cast back and forth. Only calls into
 * the modern game convert (the call rewrite rows in {@code mc-calls.tsv} / {@code forge-call-rewrites.tsv} / {@code mc-fields.tsv} lead here).
 *
 * <p>Mapping, both directions:
 * <ul>
 *   <li>legacy key with a variant {@code ns:path#variant}  &lt;-&gt;  record {@code (ns:path, variant)};</li>
 *   <li>plain {@link Identifier} key  &lt;-&gt;  record {@code (id, "standalone")}: 1.21.1 registers models through
 *       {@code ModelEvent.RegisterAdditional} as {@code ModelResourceLocation.standalone(id)}; in 1.20.1 those were plain locations in the same map. A plain
 *       key that finds no standalone model falls back to the {@code "inventory"} variant for lookups (never for writes).</li>
 * </ul>
 * Maps handed out by the baking events are live views ({@link LegacyModelMap}): reads convert keys, writes go through to the real map.
 */
public final class ModelLocationCompat {
    private ModelLocationCompat() {}

    /**
     * Models a legacy mod side-loaded under a location WITH a variant: 1.21.1 only side-loads {@code standalone} ones ("Side-loaded models must use the
     * 'standalone' variant"). 1.20.1 loaded {@code models/item/<path>} for {@code ns:path#inventory}, so that model is registered as the standalone
     * {@code ns:item/path}, and the legacy record is remembered here so lookups of {@code ns:path#inventory} find it (when no real item owns that key).
     */
    private static final Map<ModelResourceLocation, ModelResourceLocation> SIDE_LOADED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<ModelResourceLocation, ModelResourceLocation> SIDE_LOADED_BACK = new java.util.concurrent.ConcurrentHashMap<>();

    /** The standalone record that holds the model a legacy mod side-loaded under {@code m}, or null. */
    static ModelResourceLocation sideLoaded(ModelResourceLocation m) {
        return m == null ? null : SIDE_LOADED.get(m);
    }

    /** The top-level model of the bakery a legacy model location names (a side-loaded one is kept under its standalone record), or null. */
    public static legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel topLevelModel(net.minecraft.client.resources.model.ModelBakery bakery, LegacyModelResourceLocation location) {
        ModelResourceLocation m = modern(location);
        legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel model = bakery.topLevelModels.get(m);
        ModelResourceLocation side = model == null ? sideLoaded(m) : null;
        return side == null ? model : bakery.topLevelModels.get(side);
    }

    /** {@code bakery.getBakedTopLevelModels()}: keyed by location up to 1.20.1; a live view. */
    public static Map<Identifier, BakedModel> bakedTopLevelModels(net.minecraft.client.resources.model.ModelBakery bakery) {
        return new LegacyModelMap(bakery.getBakedTopLevelModels());
    }

    /** A read of {@code bakery.topLevelModels}, keyed by location up to 1.20.1; writes put the record as key. */
    public static Map<Identifier, Object> topLevelModels(net.minecraft.client.resources.model.ModelBakery bakery) {
        return ModelMapView1201.of(bakery.topLevelModels);
    }

    /** The record for a key a legacy mod uses (a legacy model location, a plain location = standalone model, or already a record). */
    public static ModelResourceLocation modern(Object key) {
        if (key instanceof LegacyModelResourceLocation l) return new ModelResourceLocation(Identifier.fromNamespaceAndPath(l.getNamespace(), l.getPath()), l.getVariant());
        if (key instanceof ModelResourceLocation m) return m;
        if (key instanceof Identifier r) return ModelResourceLocation.standalone(plain(r));
        return null;
    }

    /** The record a write under a legacy mod's key goes to: a model the mod side-loaded under this name lives under its standalone record. */
    public static ModelResourceLocation written(Map<ModelResourceLocation, BakedModel> models, Object key) {
        ModelResourceLocation m = modern(key);
        ModelResourceLocation side = m == null || models.containsKey(m) ? null : sideLoaded(m);
        return side != null ? side : m;
    }

    private static Identifier plain(Identifier r) {
        return r.getClass() == Identifier.class ? r : Identifier.fromNamespaceAndPath(r.getNamespace(), r.getPath());
    }

    /** The key legacy code sees for a record: a plain location for a standalone model, a legacy model location otherwise. */
    public static Identifier legacy(ModelResourceLocation m) {
        if (m == null) return null;
        if (ModelResourceLocation.STANDALONE_VARIANT.equals(m.variant())) {
            ModelResourceLocation named = SIDE_LOADED_BACK.get(m);
            if (named != null) return new LegacyModelResourceLocation(named.id().getNamespace(), named.id().getPath(), named.variant());
            return m.id();
        }
        return new LegacyModelResourceLocation(m.id().getNamespace(), m.id().getPath(), m.variant());
    }

    /** The model location of a record in the legacy class (always one, also for standalone ones: it is what a call that returns a ModelResourceLocation hands out). */
    public static LegacyModelResourceLocation legacyLocation(ModelResourceLocation m) {
        return m == null ? null : new LegacyModelResourceLocation(m.id().getNamespace(), m.id().getPath(), m.variant());
    }

    /** A mixin handler's {@code getReturnValue()} of a game method returning a model location: the record as the legacy class, others as they are. */
    public static Object fromReturnValue(Object value) {
        return value instanceof ModelResourceLocation m ? legacyLocation(m) : value;
    }

    /** A mixin handler's {@code setReturnValue(value)} for a game method returning a model location: a legacy location as the record. */
    public static Object toReturnValue(Object value) {
        return value instanceof LegacyModelResourceLocation l ? modern(l) : value;
    }

    // ---- calls into the modern game -------------------------------------------------------------------------------------------------------

    /** {@code ModelEvent.ModifyBakingResult.getModels()} and {@code BakingCompleted.getModels()}. */
    public static Map<Identifier, BakedModel> models(ModelEvent.ModifyBakingResult event) {
        return new LegacyModelMap(event.getModels());
    }

    public static Map<Identifier, BakedModel> models(ModelEvent.BakingCompleted event) {
        // --- ATM8 client gaps: NeoForge hands out a read-only view; Forge 1.19.2/1.20.1 gave the model manager's own map, which mods added models to
        // (a cable's dynamic model): the bakery's top-level map is that map (ModelManager.bakedRegistry), so writes reach getModel as they did
        Map<ModelResourceLocation, BakedModel> live = event.getModelBakery() == null ? null : event.getModelBakery().getBakedTopLevelModels();
        BakedStateModels1201.bakeOpen();
        return new LegacyModelMap(live != null ? live : event.getModels(), BakedStateModels1201::markWritten);
    }

    /** {@code ModelEvent.RegisterAdditional.register(Identifier)}. */
    public static void registerAdditional(ModelEvent.RegisterAdditional event, Identifier model) {
        if (model instanceof LegacyModelResourceLocation l) {
            ModelResourceLocation named = modern(l);
            if (!"inventory".equals(l.getVariant())) {
                // a block state variant: 1.21.1 loads those with the block's states, so only one of a file without a block is left to load
                ModelBakeryCompat.askForBlockState(named);
                return;
            }
            ModelResourceLocation standalone = ModelResourceLocation.standalone(Identifier.fromNamespaceAndPath(l.getNamespace(), "item/" + l.getPath()));
            SIDE_LOADED.put(named, standalone);
            SIDE_LOADED_BACK.put(standalone, named);
            event.register(standalone);
            return;
        }
        event.register(modern(model));
    }

    /** {@code ModelManager.getModel(ModelResourceLocation)}. */
    public static BakedModel getModel(ModelManager manager, LegacyModelResourceLocation location) {
        ModelResourceLocation m = modern(location);
        BakedModel model = manager.getModel(m);
        ModelResourceLocation side = SIDE_LOADED.get(m);
        return side != null && model == manager.getMissingModel() ? manager.getModel(side) : model;
    }

    /** {@code ModelManager.getModel(Identifier)} (Forge): a standalone model, else the inventory variant of the location. */
    public static BakedModel getModel(ModelManager manager, Identifier id) {
        if (id instanceof LegacyModelResourceLocation l) return manager.getModel(modern(l));
        Identifier plain = plain(id);
        BakedModel standalone = manager.getModel(ModelResourceLocation.standalone(plain));
        if (standalone != null && standalone != manager.getMissingModel()) return standalone;
        return manager.getModel(ModelResourceLocation.inventory(plain));
    }

    public static LegacyModelResourceLocation stateToModelLocation(BlockState state) {
        return legacyLocation(BlockModelShaper.stateToModelLocation(state));
    }

    public static LegacyModelResourceLocation stateToModelLocation(Identifier id, BlockState state) {
        return legacyLocation(BlockModelShaper.stateToModelLocation(plain(id), state));
    }

    /** {@code ItemModelShaper.register(Item, ModelResourceLocation)}. */
    public static void registerItemModel(ItemModelShaper shaper, Item item, LegacyModelResourceLocation location) {
        shaper.register(item, modern(location));
    }

    /** Reads of the public static model-location constants of ItemRenderer ({@code TRIDENT_IN_HAND_MODEL}...): post step of the field rows. */
    public static LegacyModelResourceLocation constant(ModelResourceLocation m) {
        return m == null ? null : CONSTANTS.computeIfAbsent(m, ModelLocationCompat::legacyLocation);
    }

    /** A constant is one object: mods compare a location with {@code ModelBakery.MISSING_MODEL_LOCATION} by identity. */
    private static final Map<ModelResourceLocation, LegacyModelResourceLocation> CONSTANTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The location a 1.20.1 {@code ModelBakery.loadTopLevel(location)} hook got, at 1.21.1's {@code registerModel}: the missing model's comes first in both. */
    public static LegacyModelResourceLocation topLevel(ModelResourceLocation m) {
        return net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_VARIANT.equals(m) ? constant(m) : legacyLocation(m);
    }

    /**
     * {@code ModelBakery.unbakedCache} read by reflection (1.20.1 and older): the unbaked models by location, block state variants and item models
     * included (a model location was a location then). 1.21.1 keeps those in {@code topLevelModels}; a read-only view answers both.
     */
    public static Map<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> unbakedView(net.minecraft.client.resources.model.ModelBakery bakery) {
        Map<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> files = bakery.unbakedCache;
        Map<ModelResourceLocation, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel> top = bakery.topLevelModels;
        return new java.util.AbstractMap<>() {
            @Override
            public legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel get(Object key) {
                if (key instanceof LegacyModelResourceLocation || key instanceof ModelResourceLocation) return top.get(modern(key));
                return files.get(key);
            }

            @Override
            public boolean containsKey(Object key) {
                return get(key) != null;
            }

            @Override
            public java.util.Set<Entry<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel>> entrySet() {
                java.util.Set<Entry<Identifier, legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel>> all = new java.util.LinkedHashSet<>(files.entrySet());
                top.forEach((k, v) -> all.add(Map.entry(legacy(k), v)));
                return java.util.Collections.unmodifiableSet(all);
            }
        };
    }
}
