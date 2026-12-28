package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Player renderers 1.20.1 mods add by name. {@code EntityRenderers.createPlayerRenderers} answered a map keyed by "default" and "slim" then, and a mod's
 * mixin could put a renderer of its own in it; the 1.21.1 map is keyed by {@link PlayerSkin.Model}. A String key left in the game's map stops every
 * listener of {@code EntityRenderersEvent.AddLayers} that walks {@code getSkins()}, and with it the whole resource reload. So the named ones are kept
 * here, where the bridged calls of 1.20.1 mods find them, and the game's map holds models only.
 */
public final class NamedPlayerRenderers {
    private static volatile Map<String, Object> named = Map.of();

    private NamedPlayerRenderers() {
    }

    /** The map without its named entries, which replace the ones kept from the last reload; the same map when it has none. */
    public static <K, V> Map<K, V> split(Map<K, V> built) {
        Map<String, Object> names = new LinkedHashMap<>();
        Map<K, V> models = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) built).entrySet()) {   // the static key type is not what the map holds
            if (e.getKey() instanceof String name) names.put(name, e.getValue());
            else put(models, e);
        }
        named = names;
        return names.isEmpty() ? built : models;
    }

    @SuppressWarnings("unchecked")
    private static <K, V> void put(Map<K, V> to, Map.Entry<?, ?> e) {
        to.put((K) e.getKey(), (V) e.getValue());
    }

    /** Name to renderer, in the order the mods added them. */
    static Map<String, Object> all() {
        return named;
    }
}
