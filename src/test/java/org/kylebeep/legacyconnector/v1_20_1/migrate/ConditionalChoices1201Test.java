package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.resource.DataConverter1201;

/** Forge's conditional recipe is the first branch whose conditions hold, under the id of its file. */
class ConditionalChoices1201Test {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("m", "sub/c");

    private static String branch(String mod, String result) {
        return "{\"conditions\":[{\"type\":\"forge:mod_loaded\",\"modid\":\"" + mod + "\"}],\"recipe\":{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"x:y\"},\"result\":\"x:"
                + result + "\"}}";
    }

    private static Map<ResourceLocation, JsonElement> files(String... branches) {
        String json = "{\"type\":\"forge:conditional\",\"recipes\":[" + String.join(",", branches) + "]}";
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        for (var out : DataConverter1201.convert("data/m/recipes/sub/c.json", json.getBytes(StandardCharsets.UTF_8), new DataConverter1201.Stats())) {
            files.put(ResourceLocation.fromNamespaceAndPath("m", out.path().substring("data/m/recipe/".length(), out.path().length() - 5)),
                    JsonParser.parseString(new String(out.data(), StandardCharsets.UTF_8)));
        }
        return files;
    }

    private static void choose(Map<ResourceLocation, JsonElement> files, String... mods) {
        ConditionalChoices1201.choose(files, file -> {
            for (JsonElement c : file.getAsJsonArray("neoforge:conditions")) {
                if (!Set.of(mods).contains(c.getAsJsonObject().get("modid").getAsString())) return false;
            }
            return true;
        });
    }

    private static String result(Map<ResourceLocation, JsonElement> files) {
        assertEquals(Set.of(FILE), files.keySet());
        JsonObject recipe = files.get(FILE).getAsJsonObject();
        assertEquals(Set.of("type", "ingredient", "result", "neoforge:conditions"), recipe.keySet());
        return recipe.getAsJsonObject("result").get("id").getAsString();
    }

    @Test
    void theSecondBranchGetsTheFilesId() {
        var files = files(branch("a", "one"), branch("b", "two"));
        assertEquals(2, files.size());
        choose(files, "b");
        assertEquals("x:two", result(files));
    }

    @Test
    void ofTwoBranchesThatHoldTheFirstIsTheRecipe() {
        var files = files(branch("a", "one"), branch("b", "two"), branch("c", "three"));
        choose(files, "b", "c");
        assertEquals("x:two", result(files));
    }

    @Test
    void withoutABranchThatHoldsTheFileIsSkippedByItsConditions() {
        var files = files(branch("a", "one"), branch("b", "two"));
        choose(files);
        assertEquals("x:one", result(files));
    }

    /** Forge had one file: a pack that replaces it replaces every branch. */
    @Test
    void aReplacedFileTakesItsBranchesWithIt() {
        var files = files(branch("a", "one"), branch("b", "two"));
        JsonObject other = JsonParser.parseString("{\"type\":\"minecraft:smelting\",\"ingredient\":{},\"result\":{\"id\":\"x:other\"},\"neoforge:conditions\":[]}").getAsJsonObject();
        files.put(FILE, other);
        choose(files, "b");
        assertEquals("x:other", result(files));
    }

    @Test
    void otherFilesStayAsTheyAre() {
        Map<ResourceLocation, JsonElement> files = files(branch("a", "one"));
        var before = Map.copyOf(files);
        choose(files, "b");
        assertEquals(before, files);
    }
}
