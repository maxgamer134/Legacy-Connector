package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CritCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootSerializer;

/**
 * 1.16's {@code MatchTool.Serializer}, the JSON form of the "match tool" condition, which mods passed to a condition type of their own
 * ({@code new LootItemConditionType(new MatchTool.Serializer())}). 1.20.5 reads it through {@code MatchTool.CODEC}; this reads and writes the same
 * JSON through that codec (the layer builds the type's codec over it, {@code LootCompat.codec}).
 */
public class MatchToolSerializer1165 implements LegacyLootSerializer<LootItemCondition> {
    @Override
    public void serialize(JsonObject json, LootItemCondition value, JsonSerializationContext context) {
        if (!(value instanceof MatchTool tool)) return;
        JsonElement out = CritCompat.encode(MatchTool.MAP_CODEC.codec(), tool);
        if (out != null && out.isJsonObject()) out.getAsJsonObject().entrySet().forEach(e -> json.add(e.getKey(), e.getValue()));
    }

    @Override
    public LootItemCondition deserialize(JsonObject json, JsonDeserializationContext context) {
        MatchTool tool = CritCompat.decode(MatchTool.MAP_CODEC.codec(), json);
        if (tool == null) throw new com.google.gson.JsonSyntaxException("Invalid match_tool condition " + json);
        return tool;
    }
}
