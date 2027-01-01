package legacyconnector.v1_12_2.net.minecraft.world.storage.loot;

import java.util.Collection;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition;

/** 1.12.2 loot pool entry: a weighted, named choice with conditions that adds stacks when picked. */
public abstract class LootEntry {
    protected final String entryName;
    protected final int weight;
    protected final int quality;
    protected final LootCondition[] conditions;

    protected LootEntry(int weight, int quality, LootCondition[] conditions, String entryName) {
        this.weight = weight;
        this.quality = quality;
        this.conditions = conditions == null ? new LootCondition[0] : conditions;
        this.entryName = entryName;
    }

    public int getEffectiveWeight(float luck) {
        return Math.max((int) Math.floor(weight + quality * luck), 0);
    }

    public String getEntryName() {
        return entryName;
    }

    public abstract void addLoot(Collection<ItemStack> stacks, Random rand, LootContext context);

    protected void serialize(com.google.gson.JsonObject json, com.google.gson.JsonSerializationContext context) {
    }

    /** Gson adapter for loot entries in table JSON (the vanilla "item", "loot_table" and "empty" types). */
    public static class Serializer implements com.google.gson.JsonDeserializer<LootEntry>, com.google.gson.JsonSerializer<LootEntry> {
        @Override
        public LootEntry deserialize(com.google.gson.JsonElement element, java.lang.reflect.Type type, com.google.gson.JsonDeserializationContext context) {
            var json = element.getAsJsonObject();
            // today's game writes its types with their namespace; 1.12's functions, conditions and properties are ResourceLocations and always took both forms
            String kind = json.has("type") ? org.apache.commons.lang3.StringUtils.removeStart(json.get("type").getAsString(), "minecraft:") : "item";
            int weight = json.has("weight") ? json.get("weight").getAsInt() : 1;
            int quality = json.has("quality") ? json.get("quality").getAsInt() : 0;
            // the entry's conditions and (for items) functions: without them every entry dropped every time as the plain item
            LootCondition[] conditions = json.has("conditions") ? context.deserialize(json.get("conditions"), LootCondition[].class) : new LootCondition[0];
            if (!kind.equals("item") && !kind.equals("loot_table") && !kind.equals("empty")) {
                throw new com.google.gson.JsonSyntaxException("Unknown loot entry type '" + kind + "'");
            }
            String name = legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.mcc$readsTable()
                    ? legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.readLootEntryName(json, kind)
                    : json.has("entryName") ? json.get("entryName").getAsString() : json.has("name") ? json.get("name").getAsString() : kind;
            switch (kind) {
                case "item": {
                    var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "name"));
                    legacyconnector.v1_12_2.net.minecraft.world.storage.loot.functions.LootFunction[] functions = json.has("functions")
                            ? context.deserialize(json.get("functions"), legacyconnector.v1_12_2.net.minecraft.world.storage.loot.functions.LootFunction[].class)
                            : new legacyconnector.v1_12_2.net.minecraft.world.storage.loot.functions.LootFunction[0];
                    return new LootEntryItem(item, weight, quality, functions, conditions, name);
                }
                case "loot_table":
                    return new LootEntryTable(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "name")), weight, quality, conditions,
                            name);
                default:
                    return new LootEntryEmpty(weight, quality, conditions, name);
            }
        }

        @Override
        public com.google.gson.JsonElement serialize(LootEntry entry, java.lang.reflect.Type type, com.google.gson.JsonSerializationContext context) {
            var json = new com.google.gson.JsonObject();
            if (entry instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.OpaqueNativeLootEntry today) return today.json();
            if (entry.entryName != null && !entry.entryName.startsWith("custom#")) json.addProperty("entryName", entry.entryName);
            json.addProperty("weight", entry.weight);
            json.addProperty("quality", entry.quality);
            if (entry.conditions.length > 0) json.add("conditions", context.serialize(entry.conditions));
            if (entry instanceof LootEntryItem) json.addProperty("type", "item");
            else if (entry instanceof LootEntryTable) json.addProperty("type", "loot_table");
            else if (entry instanceof LootEntryEmpty) json.addProperty("type", "empty");
            else throw new IllegalArgumentException("Don't know how to serialize " + entry);
            entry.serialize(json, context);
            return json;
        }
    }
}
