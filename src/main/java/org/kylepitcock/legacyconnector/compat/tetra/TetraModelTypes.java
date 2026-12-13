package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.JsonElement;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC: the module model type {@code static} of older Tetra data, which add-ons still ship (Tetranomicon's scale wraps). Tetra 6
 * names that model (a texture at {@code location}, tinted) {@code tetra:grid_texture}, its default; it no longer knows {@code static} and its
 * whole improvement data failed to load. Here {@code static} reads as the default model. Tetra's classes are reached by name.
 */
public final class TetraModelTypes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tetra");
    private static final String LEGACY = "static";
    private static final String CURRENT = "tetra:grid_texture";

    private TetraModelTypes() {}

    @SuppressWarnings("unchecked")
    public static void register() {
        if (!net.neoforged.fml.ModList.get().isLoaded("tetra")) return;
        try {
            Class<?> registry = Class.forName("se.mickelus.tetra.module.model.ModuleModelRegistry", true, TetraModelTypes.class.getClassLoader());
            Field field = registry.getDeclaredField("deserializers");
            field.setAccessible(true);
            Map<String, Function<JsonElement, ?>> deserializers = (Map<String, Function<JsonElement, ?>>) field.get(null);
            if (deserializers.containsKey(LEGACY) || !deserializers.containsKey(CURRENT)) return;
            Method register = registry.getMethod("register", String.class, Function.class);
            Function<JsonElement, Object> alias = json -> {
                JsonElement current = json;
                if (json.isJsonObject()) {
                    var copy = json.getAsJsonObject().deepCopy();
                    copy.addProperty("type", CURRENT);
                    current = copy;
                }
                return deserializers.get(CURRENT).apply(current);
            };
            register.invoke(null, LEGACY, alias);
            LOG.info("Tetra module model type \"{}\" (older Tetra data) reads as {}", LEGACY, CURRENT);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not add Tetra's older module model type \"{}\": {}", LEGACY, e.toString());
        }
    }
}
