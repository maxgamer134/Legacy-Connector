package legacyconnector.v1_20_1.net.minecraftforge.client.model;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;

/**
 * Forge 1.18.2's model bakery statics (Forge 41 moved extra models to {@code ModelEvent.RegisterAdditional}). A special model is loaded as a
 * standalone model on every model load from then on; during the 1.18.2 {@code ModelRegistryEvent} (posted with {@code RegisterAdditional}) it goes
 * into the running event.
 *
 * <p>Forge 36 to 40 also handed mods the bakery itself ({@code ModelBakeEvent.getModelLoader()}, {@code ForgeModelBakery.instance()}): such an instance
 * wraps the game's {@link ModelBakery} and bakes through the baker of the bake in progress, or a baker of its own outside one.</p>
 */
public final class ForgeModelBakery {
    private static final Set<ResourceLocation> SPECIAL = new LinkedHashSet<>();
    private static ModelEvent.RegisterAdditional current;

    private final ModelBakery bakery;

    private ForgeModelBakery() {
        this(null);
    }

    private ForgeModelBakery(ModelBakery bakery) {
        this.bakery = bakery;
    }

    /** The bakery as Forge 36 to 40 handed it out (the game's model bakery when {@code bakery} is null). */
    public static ForgeModelBakery of(ModelBakery bakery) {
        return new ForgeModelBakery(bakery);
    }

    /** Forge 37 to 40 {@code ForgeModelBakery.instance()}: the bakery of the last model load. */
    public static ForgeModelBakery instance() {
        return new ForgeModelBakery(null);
    }

    /** The game's model bakery behind this instance (null before the first model load). */
    public ModelBakery bakery() {
        if (bakery != null) return bakery;
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.getModelManager() == null ? null : mc.getModelManager().getModelBakery();
    }

    private ModelBaker baker(ResourceLocation location) {
        ModelBaker inProgress = org.kylepitcock.legacyconnector.v1_19_2.client.model.Bakery1192.current();
        if (inProgress != null) return inProgress;
        ModelBakery b = bakery();
        if (b == null) throw new IllegalStateException("A legacy mod asked the model bakery for " + location + " before the first model load");
        return b.new ModelBakerImpl((id, material) -> material.sprite(), ModelResourceLocation.standalone(location));
    }

    /** {@code getModel(location)}: the unbaked model (the missing model when there is none). */
    public UnbakedModel getModel(ResourceLocation location) {
        return baker(location).getModel(location);
    }

    /** Forge 36 {@code getModelOrMissing(location)}. */
    public UnbakedModel getModelOrMissing(ResourceLocation location) {
        return getModel(location);
    }

    /** Forge 36 {@code getBakedModel(location, state, sprites)}. */
    public BakedModel getBakedModel(ResourceLocation location, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
        return baker(location).bake(location, state, sprites);
    }

    /** {@code bake(location, state)} with the atlases' sprites. */
    public BakedModel bake(ResourceLocation location, ModelState state) {
        ModelBaker baker = baker(location);
        return baker.bake(location, state, baker.getModelTextureGetter());
    }

    /** Forge 36 {@code ModelLoader.defaultModelGetter()}: unbaked models by name from the current bakery. */
    public static Function<ResourceLocation, UnbakedModel> defaultModelGetter() {
        return location -> instance().getModel(location);
    }

    /** Forge 36 {@code ModelLoader.getInventoryVariant(name)}: {@code name#inventory}. */
    public static org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation getInventoryVariant(String name) {
        return name.contains("#") ? new org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation(name)
                : new org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation(ResourceLocation.parse(name), "inventory");
    }

    public static synchronized void addSpecialModel(ResourceLocation model) {
        if (!SPECIAL.add(model)) return;
        // a model location with the inventory variant (Forge 36 mods passed those) side-loads the item model, as Forge loaded it
        if (current != null) org.kylepitcock.legacyconnector.v1_20_1.migrate.ModelLocationCompat.registerAdditional(current, model);
    }

    public static synchronized Set<ResourceLocation> getSpecialModels() {
        return Set.copyOf(SPECIAL);
    }

    /** Forge 40's sprite getter of baking: the material's sprite on its atlas. */
    public static Function<Material, TextureAtlasSprite> defaultTextureGetter() {
        return Material::sprite;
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
                for (ResourceLocation model : SPECIAL) org.kylepitcock.legacyconnector.v1_20_1.migrate.ModelLocationCompat.registerAdditional(event, model);
            }
        }
    }
}
