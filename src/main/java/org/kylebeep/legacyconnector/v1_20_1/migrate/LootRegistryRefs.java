package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Filters of a mod's own loot functions that name an entry its registry does not have (one an add-on that is not installed would register). The mod's 1.20.1
 * build looked the name up and went on without the filter; its 1.21.1 codec refuses the whole loot table. The filter is taken out of the JSON before it is
 * parsed. Rows are added by the {@code compat} package ({@link #add}).
 */
public final class LootRegistryRefs {
    private record Ref(String filter, String field, ResourceLocation registry) {}

    private static final Map<String, Ref> REFS = new ConcurrentHashMap<>();

    private LootRegistryRefs() {}

    /** Loot function {@code function}: its object {@code filter} names in {@code field} an entry of {@code registry}. */
    public static void add(String function, String filter, String field, String registry) {
        REFS.put(function, new Ref(filter, field, ResourceLocation.parse(registry)));
    }

    /** Takes the filters that name an absent entry out of {@code json} (a loot table, or any part of one). */
    public static void prune(JsonElement json) {
        if (REFS.isEmpty()) return;
        if (json instanceof JsonArray array) {
            for (JsonElement e : array) prune(e);
        } else if (json instanceof JsonObject o) {
            if (o.get("function") instanceof com.google.gson.JsonPrimitive p) {
                Ref ref = REFS.get(p.getAsString());
                if (ref != null && o.get(ref.filter) instanceof JsonObject filter && absent(filter.get(ref.field), ref.registry)) o.remove(ref.filter);
            }
            for (Map.Entry<String, JsonElement> e : o.entrySet()) prune(e.getValue());
        }
    }

    private static boolean absent(JsonElement name, ResourceLocation registry) {
        if (name == null || !name.isJsonPrimitive()) return false;
        Registry<?> entries = BuiltInRegistries.REGISTRY.get(registry); // null without the mod: its functions are unknown then too
        ResourceLocation id = ResourceLocation.tryParse(name.getAsString());
        return entries != null && id != null && !org.kylebeep.legacyconnector.core.host.HostRegistries.has(entries, id);
    }
}
