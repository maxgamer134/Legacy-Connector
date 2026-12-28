package org.kylebeep.legacyconnector.fabric.v1_20_1;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Fabric API's resource conditions as 1.20.1 had them: a predicate of the condition's JSON object, where 1.21.1 has a type with a codec. */
public final class FabricConditions {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final Map<Identifier, Predicate<JsonObject>> LEGACY = new ConcurrentHashMap<>();

    /** Fabric API 1.20.1's {@code CONDITION_ID_KEY}; 1.21.1's codec dispatches on the same key without a constant for it. */
    private static final String ID_KEY = "condition";

    private FabricConditions() {}

    private record Condition(Identifier id, JsonObject json) implements ResourceCondition {
        @Override
        public ResourceConditionType<?> getType() {
            return ResourceConditions.getConditionType(id);
        }

        @Override
        public boolean test(HolderLookup.Provider registries) {
            if (registries != null) MigrateContext.remember(registries);
            return LEGACY.get(id).test(json);
        }
    }

    public static void register(Identifier id, Predicate<JsonObject> condition) {
        ResourceConditions.register(ResourceConditionType.create(id, codec(id))); // throws for an id that is taken, as in 1.20.1
        LEGACY.put(id, java.util.Objects.requireNonNull(condition));
    }

    static MapCodec<ResourceCondition> codec(Identifier id) {
        return new JsonMapCodec<>(json -> new Condition(id, json), condition -> {
            JsonObject out = ((Condition) condition).json.deepCopy();
            out.remove(ID_KEY); // the type's codec writes it
            return out;
        });
    }

    /** The layer's condition over a file's old list, written by the loader's {@code DataConverter1201}: {@code {"condition": ..., "conditions": [...]}}. */
    public static final String IN_ORDER = "legacyconnector:in_order";

    /**
     * Fabric API 1.20.1 tested a file's conditions one after the other and looked a type up only when it was reached, so a list may name, behind
     * {@code fabric:all_mods_loaded}, a type of that other mod. 1.21.1 reads the whole list first and loads the file unconditionally when a type is unknown.
     */
    public static void registerInOrder() {
        if (LEGACY.containsKey(Identifier.parse(IN_ORDER))) return;
        register(Identifier.parse(IN_ORDER), json -> {
            try {
                return conditionsMatch(GsonHelper.getAsJsonArray(json, "conditions"), true);
            } catch (JsonParseException e) {
                LOGGER.error("[LegacyConnector] A data file's conditions cannot be read, it is left out: {}", e.getMessage());
                return false;
            }
        });
    }

    /** The condition of an id, or null. */
    public static Predicate<JsonObject> get(Identifier id) {
        Predicate<JsonObject> own = LEGACY.get(id);
        if (own != null) return own;
        // 1.21.1's codecs of these read everything inside at once
        switch (id.toString()) {
            case "fabric:and": return json -> conditionsMatch(GsonHelper.getAsJsonArray(json, "values"), true);
            case "fabric:or": return json -> conditionsMatch(GsonHelper.getAsJsonArray(json, "values"), false);
            case "fabric:not": return json -> !conditionMatches(GsonHelper.getAsJsonObject(json, "value"));
            default: break;
        }
        ResourceConditionType<?> type = ResourceConditions.getConditionType(id);
        return type == null ? null : json -> type.codec().codec().parse(JsonOps.INSTANCE, json).getOrThrow(JsonParseException::new).test(MigrateContext.provider());
    }

    public static boolean conditionMatches(JsonObject condition) {
        Identifier id = Identifier.parse(GsonHelper.getAsString(condition, ID_KEY));
        Predicate<JsonObject> found = get(id);
        if (found == null) throw new JsonParseException("Unknown recipe condition: " + id);
        return found.test(condition);
    }

    /** @param and whether all have to match, or one */
    public static boolean conditionsMatch(JsonArray conditions, boolean and) {
        for (JsonElement e : conditions) {
            if (!e.isJsonObject()) throw new JsonParseException("Invalid condition entry: " + e);
            if (conditionMatches(e.getAsJsonObject()) != and) return !and;
        }
        return and;
    }

    public static boolean objectMatchesConditions(JsonObject object) {
        JsonArray conditions = GsonHelper.getAsJsonArray(object, ResourceConditions.CONDITIONS_KEY, null);
        return conditions == null || conditionsMatch(conditions, true);
    }
}
