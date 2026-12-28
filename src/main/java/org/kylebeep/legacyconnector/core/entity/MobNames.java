package org.kylebeep.legacyconnector.core.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

/**
 * Names for the entities the old games did not have, in the form old mods expect: the old entity lists named a mob "Zombie" and a mod's
 * "modid.Name", and its text was {@code entity.<name>.name}. One of today's game goes by its path ("zoglin"), another mod's by "modid.path".
 */
public final class MobNames {
    private record Paths(int size, Map<String, Optional<EntityType<?>>> byPath) {}

    private static volatile Paths paths;

    private MobNames() {}

    public static String of(EntityType<?> type) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return Identifier.DEFAULT_NAMESPACE.equals(id.getNamespace()) ? id.getPath() : id.getNamespace() + "." + id.getPath();
    }

    /** The type an id, a name of {@link #of} or a path only one entity has stands for; null when there is none. */
    public static EntityType<?> type(String name) {
        if (name == null || name.isEmpty()) return null;
        if (name.indexOf(':') >= 0) return get(Identifier.tryParse(name));
        EntityType<?> found = get(Identifier.tryBuild(Identifier.DEFAULT_NAMESPACE, name));
        for (int dot = name.indexOf('.'); found == null && dot > 0; dot = name.indexOf('.', dot + 1)) {
            found = get(Identifier.tryBuild(name.substring(0, dot), name.substring(dot + 1)));
        }
        return found != null ? found : byPath().getOrDefault(name, Optional.empty()).orElse(null);
    }

    /** The present language key behind an old {@code entity.<name>.name}, or null. */
    public static String modernKey(String key) {
        if (key == null || !key.startsWith("entity.") || !key.endsWith(".name") || key.length() <= "entity..name".length()) return null;
        EntityType<?> type = type(key.substring("entity.".length(), key.length() - ".name".length()));
        return type == null ? null : type.getDescriptionId();
    }

    /** Never by {@code get}: the registry answers a pig for an id it does not know. */
    private static EntityType<?> get(Identifier id) {
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    private static Map<String, Optional<EntityType<?>>> byPath() {
        Paths known = paths;
        int size = BuiltInRegistries.ENTITY_TYPE.size();
        if (known == null || known.size() != size) {
            Map<String, Optional<EntityType<?>>> made = new HashMap<>();
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                made.merge(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath(), Optional.of(type), (a, b) -> Optional.empty());
            }
            paths = known = new Paths(size, made);
        }
        return known.byPath();
    }
}
