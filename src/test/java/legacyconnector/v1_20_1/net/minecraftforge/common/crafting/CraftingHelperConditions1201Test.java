package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat;
import org.junit.jupiter.api.Test;

/**
 * A recipe framework that loads recipe files itself (Forge 1.18-1.20) skipped a recipe whose conditions fail only when the file had Forge's
 * {@code conditions} key: it asks {@code json.has("conditions")} before testing them. The data converter writes them as {@code neoforge:conditions}, so
 * such a framework parsed every recipe of an absent mod ("Failed to parse recipe ... Item must not be minecraft:air"). The files it reads carry the
 * list under {@code conditions} too, with Forge's type names, and testing them reads those names as NeoForge's.
 */
class CraftingHelperConditions1201Test {
    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void recipeFilesAlsoCarryForgeConditions() {
        JsonObject recipe = json("{\"type\":\"minecraft:crafting_shapeless\",\"neoforge:conditions\":[{\"type\":\"neoforge:not\",\"value\":"
                + "{\"type\":\"neoforge:mod_loaded\",\"modid\":\"absent\"}}],\"ingredients\":[],\"result\":{\"id\":\"minecraft:stick\"}}");
        Map<Identifier, JsonElement> files = new HashMap<>();
        files.put(Identifier.withDefaultNamespace("r"), recipe);
        RecipeCompat.addLegacyResultKeys(files);
        JsonObject forge = recipe.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("forge:not", forge.get("type").getAsString());
        assertEquals("forge:mod_loaded", forge.getAsJsonObject("value").get("type").getAsString());
        // NeoForge's own key is untouched
        assertEquals("neoforge:not", recipe.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void aFileWithItsOwnConditionsKeepsThem() {
        JsonObject recipe = json("{\"conditions\":[{\"type\":\"forge:true\"}],\"neoforge:conditions\":[{\"type\":\"neoforge:false\"}]}");
        Map<Identifier, JsonElement> files = new HashMap<>();
        files.put(Identifier.withDefaultNamespace("r"), recipe);
        RecipeCompat.addLegacyResultKeys(files);
        assertEquals("forge:true", recipe.getAsJsonArray("conditions").get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void forgeConditionNamesAreReadAsNeoForges() {
        JsonElement modern = RecipeCompat.modernConditions(JsonParser.parseString(
                "[{\"type\":\"forge:not\",\"value\":{\"type\":\"forge:mod_loaded\",\"modid\":\"x\"}},{\"type\":\"mymod:custom\"}]"));
        assertEquals("neoforge:not", modern.getAsJsonArray().get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("neoforge:mod_loaded", modern.getAsJsonArray().get(0).getAsJsonObject().getAsJsonObject("value").get("type").getAsString());
        assertEquals("mymod:custom", modern.getAsJsonArray().get(1).getAsJsonObject().get("type").getAsString());
        // no conditions at all: the recipe stays, with or without a context
        assertTrue(CraftingHelper.processConditions(json("{}"), "conditions", null));
    }
}
