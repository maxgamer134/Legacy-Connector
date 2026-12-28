package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.junit.jupiter.api.Test;

/**
 * Recipes a mod's own pack serves ({@link PackPaths1201#content}): a pack filled at run time holds the JSON the mod's 1.20.1 code wrote; it is
 * converted as the loader converts the recipe files of a jar.
 */
class PackContentRecipes1201Test {
    private static IoSupplier<InputStream> file(String json) {
        return () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject read(IoSupplier<InputStream> in) throws Exception {
        try (InputStream s = in.get()) {
            return JsonParser.parseString(new String(s.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void aLegacyRecipeIsHandedOutInTheModernShape() throws Exception {
        String legacy = "{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"##\"],\"key\":{\"#\":{\"item\":\"minecraft:stick\"}},"
                + "\"result\":{\"item\":\"minecraft:ladder\",\"count\":3}}";
        JsonObject out = read(PackPaths1201.content(file(legacy), PackType.SERVER_DATA, Identifier.parse("mod:recipe/shaped/ladder.json")));
        JsonObject result = out.getAsJsonObject("result");
        assertEquals("minecraft:ladder", result.get("id").getAsString(), out.toString());
        assertFalse(result.has("item"), out.toString());
        assertEquals(3, result.get("count").getAsInt());
    }

    @Test
    void aSmeltingResultStringBecomesAnObject() throws Exception {
        String legacy = "{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"minecraft:iron_ore\"},\"result\":\"minecraft:iron_ingot\","
                + "\"experience\":0.7,\"cookingtime\":200}";
        JsonObject out = read(PackPaths1201.content(file(legacy), PackType.SERVER_DATA, Identifier.parse("mod:recipe/smelting/iron.json")));
        assertTrue(out.get("result").isJsonObject(), out.toString());
        assertEquals("minecraft:iron_ingot", out.getAsJsonObject("result").get("id").getAsString());
    }

    @Test
    void aModernRecipeStaysValid() throws Exception {
        String modern = "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:stick\"}],"
                + "\"result\":{\"id\":\"minecraft:ladder\",\"count\":1}}";
        JsonObject out = read(PackPaths1201.content(file(modern), PackType.SERVER_DATA, Identifier.parse("mod:recipe/ladder.json")));
        assertEquals("minecraft:ladder", out.getAsJsonObject("result").get("id").getAsString(), out.toString());
    }

    @Test
    void aLootTableTheModsPackServesIsInThe1211Shape() throws Exception {
        // a pack's kubejs/data table of its own version: a nested table entry names it with "name", which 1.21.1 reads as "value"
        String legacy = "{\"type\":\"minecraft:chest\",\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:loot_table\",\"weight\":25,"
                + "\"name\":\"mod:other\"}]}]}";
        JsonObject out = read(PackPaths1201.content(file(legacy), PackType.SERVER_DATA, Identifier.parse("mod:loot_table/chests/hill.json")));
        JsonObject entry = out.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
        assertEquals("mod:other", entry.get("value").getAsString(), out.toString());
        assertFalse(entry.has("name"), out.toString());
    }

    @Test
    void otherFilesAndClientResourcesAreUntouched() {
        IoSupplier<InputStream> in = file("{}");
        assertSame(in, PackPaths1201.content(in, PackType.SERVER_DATA, Identifier.parse("mod:worldgen/noise/x.json")));
        assertSame(in, PackPaths1201.content(in, PackType.CLIENT_RESOURCES, Identifier.parse("mod:recipe/x.json")));
    }
}
