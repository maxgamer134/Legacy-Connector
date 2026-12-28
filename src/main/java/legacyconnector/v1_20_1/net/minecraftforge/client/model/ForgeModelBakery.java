package legacyconnector.v1_20_1.net.minecraftforge.client.model;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.minecraft.client.Minecraft;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;

/**
 * Forge 1.18.2's model bakery statics (Forge 41 moved extra models to {@code ModelEvent.RegisterAdditional}). A special model is loaded as a
 * standalone model on every model load from then on; during the 1.18.2 {@code ModelRegistryEvent} (posted with {@code RegisterAdditional}) it goes
 * into the running event.
 *
 * <p>Forge 36 to 40 also handed mods the bakery itself ({@code ModelBakeEvent.getModelLoader()}, {@code ForgeModelBakery.instance()}): such an instance
 * wraps the game's {@link ModelBakery} and bakes through the baker of the bake in progress, or a baker of its own outside one.</p>
 */
public final class ForgeModelBakery {
    private static final Set<Identifier> SPECIAL = new LinkedHashSet<>();
    /**
     * Forge 1.18.2's {@code ModelBakery.MISSING_MODEL_LOCATION} ({@code builtin/missing#missing}): the key of the missing model in the baked model maps
     * (Balm hands it out as its fallback model). Built from its name, so this class's initialiser loads no bakery class.
     */
    public static final org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation MISSING_MODEL_LOCATION =
            new org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation(Identifier.withDefaultNamespace("builtin/missing"), "missing");
    private static ModelEvent.RegisterAdditional current;

    private final ModelBakery bakery;
    /**
     * {@code ModelBakery.resourceManager} of Forge 40's bakery, read directly by mods that widened it (Quark's tiny potato models list their files
     * with it): the game's resource manager when the bakery was handed out.
     */
    public final net.minecraft.server.packs.resources.ResourceManager resourceManager;

    private ForgeModelBakery() {
        this(null);
    }

    private ForgeModelBakery(ModelBakery bakery) {
        this.bakery = bakery;
        Minecraft mc = Minecraft.getInstance();
        this.resourceManager = mc == null ? null : mc.getResourceManager();
    }

    /**
     * Forge 40's bakery (a {@code ModelBakery}) held the resource manager it loaded models from; mods read it through an accessor mixin on
     * {@code ModelBakery} (Botania's {@code getResourceManager}), which reaches this through {@code AccessorCasts}. The game's resource manager.
     */
    public net.minecraft.server.packs.resources.ResourceManager getResourceManager() {
        return Minecraft.getInstance().getResourceManager();
    }

    /** The bakery as Forge 36 to 40 handed it out (the game's model bakery when {@code bakery} is null). */
    public static ForgeModelBakery of(ModelBakery bakery) {
        return new ForgeModelBakery(bakery);
    }

    /** Forge 37 to 40 {@code ForgeModelBakery.instance()}: the bakery of the last model load. */
    public static ForgeModelBakery instance() {
        return new ForgeModelBakery(null);
    }

    /** A value 1.18.2 code passes on as a {@code ModelBakery} (an upcast then): the game's bakery behind the stand-in, a bakery as it is. */
    public static ModelBakery toBakery(Object value) {
        if (value == null || value instanceof ModelBakery) return (ModelBakery) value;
        if (value instanceof ForgeModelBakery f) return f.bakery();
        throw new ClassCastException(value.getClass().getName() + " cannot be cast to " + ModelBakery.class.getName());
    }

    /** 1.18.2's downcast {@code (ForgeModelBakery) bakery}: the stand-in as it is, or one wrapping the game's bakery. */
    public static ForgeModelBakery fromBakery(Object value) {
        if (value == null || value instanceof ForgeModelBakery) return (ForgeModelBakery) value;
        if (value instanceof ModelBakery b) return of(b);
        throw new ClassCastException(value.getClass().getName() + " cannot be cast to " + ForgeModelBakery.class.getName());
    }

    private static volatile java.lang.ref.WeakReference<ModelBakery> latest = new java.lang.ref.WeakReference<>(null);

    /** A bakery that loads its models: {@code instance()} is it from here on, as Forge's was from its constructor on, not only when its models are baked. */
    public static void loading(ModelBakery bakery) {
        if (latest.get() != bakery) latest = new java.lang.ref.WeakReference<>(bakery);
    }

    /** The game's model bakery behind this instance (null before the first model load). */
    public ModelBakery bakery() {
        if (bakery != null) return bakery;
        ModelBakery loading = latest.get();
        if (loading != null) return loading;
        Minecraft mc = Minecraft.getInstance();
        try {
            return mc == null || mc.getModelManager() == null ? null : mc.getModelManager().getModelBakery();
        } catch (NullPointerException beforeTheFirstLoad) {
            return null; // NeoForge's getter refuses to answer null
        }
    }

    /**
     * Forge 1.18.2's {@code ModelBakery.getBakedTopLevelModels()} (the baked models by model location; FramedBlocks reads the camouflage models from it):
     * a live view of the bakery's map, keyed as 1.18.2 keyed it ({@code LegacyModelMap}); empty before the first model load.
     */
    public java.util.Map<Identifier, BakedModel> getBakedTopLevelModels() {
        ModelBakery b = bakery();
        return b == null ? java.util.Map.of() : new org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelMap(b.getBakedTopLevelModels());
    }

    /** Forge 36 to 40 {@code getSpriteMap()} (the bakery's {@code ModelBakery.getSpriteMap()}): the texture atlases, the model manager's since 1.19.3. */
    public net.minecraft.client.resources.model.AtlasSet getSpriteMap() {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.ClientGaps1192.getAtlasSet(bakery());
    }

    private ModelBaker baker(Identifier location) {
        ModelBaker inProgress = org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192.current();
        if (inProgress != null) return inProgress;
        ModelBakery b = bakery();
        if (b == null) throw new IllegalStateException("A legacy mod asked the model bakery for " + location + " before the first model load");
        return b.new ModelBakerImpl((id, material) -> material.sprite(), ModelResourceLocation.standalone(location));
    }

    /**
     * {@code getModel(location)}: the unbaked model (the missing model when there is none). Asked while a legacy model loader reads its file, before this
     * load's bakery exists: a model resolved through that bakery later ({@code DeferredUnbakedModel1201}), as Forge 36's loader read it on demand.
     */
    public UnbakedModel getModel(Identifier location) {
        if (org.kylebeep.legacyconnector.v1_20_1.DeferredUnbakedModel1201.reading()
                && org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192.current() == null) {
            return new org.kylebeep.legacyconnector.v1_20_1.DeferredUnbakedModel1201(location);
        }
        return baker(location).getModel(location);
    }

    /** Forge 36 {@code getModelOrMissing(location)}. */
    public UnbakedModel getModelOrMissing(Identifier location) {
        return getModel(location);
    }

    /** Forge 36 {@code getBakedModel(location, state, sprites)}. */
    public BakedModel getBakedModel(Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
        return baker(location).bake(location, state, sprites);
    }

    /** Forge 37 to 40 {@code bake(location, state, sprites)}: baked with the caller's sprites. */
    public BakedModel bake(Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
        return getBakedModel(location, state, sprites);
    }

    /** {@code bake(location, state)} with the atlases' sprites. */
    public BakedModel bake(Identifier location, ModelState state) {
        ModelBaker baker = baker(location);
        return baker.bake(location, state, baker.getModelTextureGetter());
    }

    /** Forge 36 {@code ModelLoader.defaultModelGetter()}: unbaked models by name from the current bakery. */
    public static Function<Identifier, UnbakedModel> defaultModelGetter() {
        return location -> instance().getModel(location);
    }

    /** Forge 36 {@code ModelLoader.getInventoryVariant(name)}: {@code name#inventory}. */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation getInventoryVariant(String name) {
        return name.contains("#") ? new org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation(name)
                : new org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation(Identifier.parse(name), "inventory");
    }

    public static synchronized void addSpecialModel(Identifier model) {
        if (!SPECIAL.add(model)) return;
        // a model location with the inventory variant (Forge 36 mods passed those) side-loads the item model, as Forge loaded it
        if (current != null) org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat.registerAdditional(current, model);
    }

    /**
     * The models mods asked for with {@link #addSpecialModel}, as Forge 36-40's live set: a mod that adds to it (Integrated Dynamics adds the sub-models
     * of its variable model while its geometry is read) asks for that model, as {@link #addSpecialModel} does. Iteration walks a snapshot.
     */
    public static Set<Identifier> specialModels() {
        return SPECIAL_VIEW;
    }

    private static final Set<Identifier> SPECIAL_VIEW = new java.util.AbstractSet<>() {
        @Override
        public java.util.Iterator<Identifier> iterator() {
            synchronized (ForgeModelBakery.class) {
                return java.util.List.copyOf(SPECIAL).iterator();
            }
        }

        @Override
        public int size() {
            synchronized (ForgeModelBakery.class) {
                return SPECIAL.size();
            }
        }

        @Override
        public boolean contains(Object o) {
            synchronized (ForgeModelBakery.class) {
                return SPECIAL.contains(o);
            }
        }

        @Override
        public boolean add(Identifier model) {
            synchronized (ForgeModelBakery.class) {
                if (SPECIAL.contains(model)) return false;
                addSpecialModel(model);
                return true;
            }
        }
    };

    /**
     * The models mods asked for with {@link #addSpecialModel} (static, as jars linked against this shim call it). Forge 37 to 40 had an instance method of
     * that name (Integrated Dynamics reads it on the bakery): a 1.18.2 jar's call goes to {@code ClientHooks1182.specialModels(bakery)}.
     */
    public static Set<Identifier> getSpecialModels() {
        return specialModels();
    }

    /**
     * Forge 36-40's sprite getter of baking: the material's sprite on its atlas. Asked inside a legacy model bake handler (IE bakes its OBJ models in
     * {@code ModelBakeEvent} with this getter), it is the bake's own getter: Forge 36-40 posted that event after the atlases were installed, 1.21.1's
     * {@code ModifyBakingResult} comes before ({@code material.sprite()} would throw "atlas is not initialized"). Elsewhere it looks up the installed atlas.
     */
    public static Function<SpriteId, TextureAtlasSprite> defaultTextureGetter() {
        Function<SpriteId, TextureAtlasSprite> bake = org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.current();
        return bake != null ? bake : org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures::sprite;
    }

    /** Runs {@code body} (the 1.18.2 event) with {@code event} open for special models, then registers every special model known. */
    public static void during(ModelEvent.RegisterAdditional event, Runnable body) {
        synchronized (ForgeModelBakery.class) {
            current = event;
        }
        try {
            body.run();
        } finally {
            synchronized (ForgeModelBakery.class) {
                current = null;
                for (Identifier model : SPECIAL) org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat.registerAdditional(event, model);
            }
        }
    }
}
