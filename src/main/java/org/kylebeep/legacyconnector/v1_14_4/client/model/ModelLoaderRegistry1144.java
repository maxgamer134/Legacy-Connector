package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_16_5.client.model.Models1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 28's {@code ModelLoaderRegistry}: loaders that are asked for each model by its name before its file is read. The game's bakery asks {@link #load} for
 * every model it has not read yet ({@code ModelBakeryLoaders1144Mixin}); the first loader that accepts the name makes the model. (Forge 28's
 * {@code ModelLoaderRegistry2}, loaders a model file names, is Forge 31's {@code ModelLoaderRegistry}.)
 */
public class ModelLoaderRegistry1144 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.14.4");
    private static final List<ICustomModelLoader1144> LOADERS = new CopyOnWriteArrayList<>();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    /** Names being loaded on this thread: a loader that asks for the model it is asked for gets the file. */
    private static final ThreadLocal<Set<ResourceLocation>> LOADING = ThreadLocal.withInitial(HashSet::new);
    /** Where {@code ForgeBlockstates1144} writes models with {@code custom} data. */
    private static final String CUSTOM_FILE = "block/legacyconnector_states/custom_";
    private static WeakReference<ModelBakery> prepared = new WeakReference<>(null);

    public static void registerLoader(ICustomModelLoader1144 loader) {
        LOADERS.add(loader);
    }

    /** The model a mod's loader makes for {@code location}, or null when none accepts it. */
    public static UnbakedModel load(ModelBakery bakery, ResourceLocation location) {
        if (LOADERS.isEmpty() || !LOADING.get().add(location)) return null;
        try {
            prepare(bakery);
            if (location.getPath().startsWith(CUSTOM_FILE)) return custom(bakery, location);
            ResourceLocation actual = getActualLocation(location);
            for (ICustomModelLoader1144 loader : LOADERS) {
                try {
                    if (!loader.accepts(actual)) continue;
                    UnbakedModel model = loader.loadModel(actual);
                    if (model != null) return model;
                } catch (Exception | LinkageError e) {
                    if (FAILED.add(loader.getClass().getName())) LOG.error("1.14.4 model loader {} failed on {} (logged once)", loader.getClass().getName(), actual, e);
                }
            }
            return null;
        } finally {
            LOADING.get().remove(location);
        }
    }

    /**
     * A model file the translator made of a Forge blockstate variant with {@code custom} data ({@code ForgeBlockstates1144}): the loader's model it names,
     * after its own {@code process(custom)} (and {@code retexture}); null, the file as it is, when that model has no such method or it failed.
     */
    private static UnbakedModel custom(ModelBakery bakery, ResourceLocation location) {
        try (java.io.Reader in = Minecraft.getInstance().getResourceManager().openAsReader(location.withPath(p -> "models/" + p + ".json"))) {
            JsonObject file = JsonParser.parseReader(in).getAsJsonObject();
            UnbakedModel base = Models1165.getModelOrMissing(bakery, ResourceLocation.parse(file.get("parent").getAsString()));
            UnbakedModel made = apply(base, "process", file.getAsJsonObject("legacyconnector_custom"));
            return made == null || !(file.get("textures") instanceof JsonObject textures) ? made : java.util.Objects.requireNonNullElse(apply(made, "retexture", textures), made);
        } catch (Exception | LinkageError e) {
            if (FAILED.add(location.getNamespace() + " custom")) LOG.error("1.14.4 model {} could not take its custom data (logged once per mod)", location, e);
            return null;
        }
    }

    /** Forge 28's {@code IUnbakedModel.process} and {@code retexture}, which the game's interface does not have: the mod's own method, if any. */
    private static UnbakedModel apply(UnbakedModel model, String method, JsonObject values) throws ReflectiveOperationException {
        ImmutableMap.Builder<String, String> map = ImmutableMap.builder();
        for (Map.Entry<String, JsonElement> e : values.entrySet()) map.put(e.getKey(), e.getValue().getAsString());
        try {
            Method own = Declared.publicMethod(model.getClass(), method, ImmutableMap.class);
            own.setAccessible(true);
            return (UnbakedModel) own.invoke(model, map.build());
        } catch (NoSuchMethodException none) {
            return null;
        }
    }

    /** Forge 28's loaders were reload listeners; they hear of a reload before the first model of its bakery. */
    private static void prepare(ModelBakery bakery) {
        synchronized (ModelLoaderRegistry1144.class) {
            if (prepared.get() == bakery) return;
            prepared = new WeakReference<>(bakery);
        }
        clearModelCache(Minecraft.getInstance().getResourceManager());
    }

    public static void clearModelCache(ResourceManager manager) {
        for (ICustomModelLoader1144 loader : LOADERS) {
            try {
                loader.onResourceManagerReload(manager, type -> true);
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(loader.getClass().getName() + " reload")) LOG.error("1.14.4 model loader {} failed to reload", loader.getClass().getName(), e);
            }
        }
    }

    /** {@code mod:block/x} to {@code mod:models/block/x}. */
    public static ResourceLocation getActualLocation(ResourceLocation location) {
        return location.getPath().startsWith("builtin/") || location.getPath().startsWith("models/") ? location : location.withPrefix("models/");
    }

    public static boolean loaded(ResourceLocation location) {
        ModelBakery bakery = Models1165.modelLoaderInstance();
        return bakery != null && bakery.unbakedCache.containsKey(location);
    }

    public static boolean isCustomModel(ResourceLocation location) {
        ResourceLocation actual = getActualLocation(location);
        for (ICustomModelLoader1144 loader : LOADERS) if (loader.accepts(actual)) return true;
        return false;
    }

    public static UnbakedModel getModel(ResourceLocation location) throws Exception {
        return Models1165.getModelOrMissing(Models1165.modelLoaderInstance(), location);
    }

    public static UnbakedModel getModelOrMissing(ResourceLocation location) {
        return Models1165.getModelOrMissing(Models1165.modelLoaderInstance(), location);
    }

    public static UnbakedModel getModelOrLogError(ResourceLocation location, String error) {
        try {
            return getModel(location);
        } catch (Exception e) {
            LOG.error(error, e);
            return getMissingModel();
        }
    }

    public static UnbakedModel getMissingModel() {
        return getModelOrMissing(ModelBakery.MISSING_MODEL_LOCATION);
    }

    /** {@code loadASM(file, parameters)}: the states of the file; the model does not move (Forge dropped these animations in 1.17). */
    public static org.kylebeep.legacyconnector.v1_16_5.client.IAnimationStateMachine1165 loadASM(ResourceLocation location, ImmutableMap<String, ?> customParameters) {
        return new StateMachine1144(location);
    }
}
