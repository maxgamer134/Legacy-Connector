package org.kylebeep.legacyconnector.compat.kubejs.old;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;

/**
 * What old scripts change in data that KubeJS 2101 has no event for: loot tables, edited as the game reads their JSON (as KubeJS 6 did), and data files a
 * startup script asks for. No KubeJS type in here: Minecraft's loot loading calls it whether or not KubeJS is installed.
 */
public final class OldData {
    static final List<Consumer<Tables>> LOOT = new CopyOnWriteArrayList<>();
    static final Map<Identifier, JsonElement> STARTUP = new ConcurrentHashMap<>();
    static final Map<Identifier, JsonElement> ASSETS = new ConcurrentHashMap<>();

    private OldData() {
    }

    /** The loot tables of one reload, by today's id ({@code minecraft:blocks/stone}), as JSON in today's shape. */
    public static final class Tables {
        private final Map<Identifier, JsonElement> map;

        Tables(Map<Identifier, JsonElement> map) {
            this.map = map;
        }

        public JsonObject get(String id) {
            return map.get(Identifier.parse(id)) instanceof JsonObject o ? o.deepCopy() : null;
        }

        public void put(String id, JsonObject table) {
            map.put(Identifier.parse(id), table);
        }

        public void removeAll(String folder) {
            map.keySet().removeIf(k -> folder.isEmpty() || k.getPath().startsWith(folder + "/"));
        }

        public List<String> ids() {
            return map.keySet().stream().map(Identifier::toString).sorted().toList();
        }
    }

    /** The loot tables' JSON before the game parses it. */
    public static void loot(Map<Identifier, JsonElement> tables) {
        STARTUP.forEach((id, json) -> {
            if (id.getPath().startsWith("loot_table/")) tables.put(id.withPath(p -> p.substring("loot_table/".length(), p.length() - ".json".length())), json);
        });
        Tables t = new Tables(tables);
        for (Consumer<Tables> handler : LOOT) handler.accept(t);
    }
}
