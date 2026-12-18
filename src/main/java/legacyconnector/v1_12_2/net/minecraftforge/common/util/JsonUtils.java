package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/** Forge's JSON helpers for recipe and loot files. */
public class JsonUtils {
    private static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /**
     * Forge 1.12.2 {@code JsonUtils.readNBT(json, key)}: returns {@code null} when {@code key} is absent, and accepts either a JSON object or a
     * JSON string containing SNBT ({@code "nbt": "{Damage:2}"}).
     */
    public static NBTTagCompound readNBT(com.google.gson.JsonObject json, String key) {
        if (json == null || !json.has(key)) return null;
        com.google.gson.JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) return null;
        try {
            String text = element.isJsonObject()
                    ? GSON.toJson(element)
                    : legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(element, key);
            return legacyconnector.v1_12_2.net.minecraft.nbt.JsonToNBT.getTagFromJson(text);
        } catch (legacyconnector.v1_12_2.net.minecraft.nbt.NBTException e) {
            throw new com.google.gson.JsonSyntaxException("Malformed NBT tag", e);
        }
    }
}
