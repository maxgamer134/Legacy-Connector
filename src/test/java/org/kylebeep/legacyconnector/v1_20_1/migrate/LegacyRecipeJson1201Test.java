package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * A legacy recipe unifier's hook on RecipeManager.apply: it sees its own version's JSON, and what it changes comes back in 1.21.1's shape. The case is
 * a pack's gear unification: a lead gear recipe of one mod whose result the unifier points at the preferred mod's lead gear.
 */
class LegacyRecipeJson1201Test {
    private static Identifier id(String s) {
        return Identifier.parse(s);
    }

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    private static final String GEAR = "{\"type\":\"minecraft:crafting_shaped\",\"key\":{\"#\":{\"tag\":\"c:ingots/lead\"},\"i\":{\"tag\":\"c:nuggets/iron\"}},"
            + "\"pattern\":[\" # \",\"#i#\",\" # \"],\"result\":{\"id\":\"thermal:lead_gear\"}}";
    private static final String PLAIN = "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:stick\"}],"
            + "\"result\":{\"count\":2,\"id\":\"minecraft:torch\"}}";

    @Test
    void theHookSeesItsOwnShapeAndItsEditComesBackInTheNewOne() {
        Map<Identifier, JsonElement> real = new HashMap<>();
        real.put(id("thermal:parts/lead_gear"), json(GEAR));
        JsonObject plain = json(PLAIN);
        real.put(id("minecraft:torch_test"), plain);
        real.put(id("minecraft:gone"), json(PLAIN));

        Map<Identifier, JsonElement> view = LegacyRecipeJson1201.enter(real);
        assertNotSame(real, view);
        JsonObject gear = view.get(id("thermal:parts/lead_gear")).getAsJsonObject();
        assertEquals("thermal:lead_gear", gear.getAsJsonObject("result").get("item").getAsString(), "a 1.20.1 result names its item under \"item\"");
        assertEquals("thermal:lead_gear", gear.getAsJsonObject("result").get("id").getAsString(),
                "and keeps \"id\" beside it for a legacy mod whose own JSON said \"id\"");
        assertEquals("forge:ingots/lead", gear.getAsJsonObject("key").getAsJsonObject("#").get("tag").getAsString(), "Forge's tag, as the mod wrote it");
        assertEquals("thermal:lead_gear", real.get(id("thermal:parts/lead_gear")).getAsJsonObject().getAsJsonObject("result").get("id").getAsString(),
                "the real map is untouched while the hook runs");

        // what the unifier does: the preferred mod's gear in place of this one (in place), a recipe dropped, a recipe added
        gear.getAsJsonObject("result").addProperty("item", "alltheores:lead_gear");
        view.remove(id("minecraft:gone"));
        view.put(id("lctest:added"), json("{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"tag\":\"forge:ingots/lead\"}],"
                + "\"result\":{\"item\":\"alltheores:lead_gear\",\"count\":1}}"));
        LegacyRecipeJson1201.exit(view);

        JsonObject result = real.get(id("thermal:parts/lead_gear")).getAsJsonObject().getAsJsonObject("result");
        assertEquals("alltheores:lead_gear", result.get("id").getAsString(), "the unified result, in 1.21.1's shape");
        assertFalse(result.has("item"));
        assertEquals("c:ingots/lead", real.get(id("thermal:parts/lead_gear")).getAsJsonObject().getAsJsonObject("key").getAsJsonObject("#").get("tag")
                .getAsString());
        assertSame(plain, real.get(id("minecraft:torch_test")), "a recipe the hook left alone keeps its 1.21.1 JSON");
        assertFalse(real.containsKey(id("minecraft:gone")));
        JsonObject added = real.get(id("lctest:added")).getAsJsonObject();
        assertEquals("alltheores:lead_gear", added.getAsJsonObject("result").get("id").getAsString());
        assertEquals("c:ingots/lead", added.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("tag").getAsString());

        LegacyRecipeJson1201.exit(view); // a second return of the same hook changes nothing more
        assertEquals(3, real.size());
    }

    /**
     * The layer's alias puts "item" beside "id" in every result. The hook sees both (a codec it parses with may know only "id"); its edit of
     * "item" wins and the two keys stay equal.
     */
    @Test
    void anAliasedResultShowsBothKeysAndTheEditOfItemWins() {
        Map<Identifier, JsonElement> real = new HashMap<>();
        real.put(id("thermal:parts/lead_gear"), json("{\"type\":\"minecraft:crafting_shaped\",\"key\":{\"#\":{\"tag\":\"c:ingots/lead\"}},"
                + "\"pattern\":[\"#\"],\"result\":{\"id\":\"thermal:lead_gear\",\"count\":1,\"item\":\"thermal:lead_gear\"}}"));
        Map<Identifier, JsonElement> view = LegacyRecipeJson1201.enter(real);
        JsonObject result = view.get(id("thermal:parts/lead_gear")).getAsJsonObject().getAsJsonObject("result");
        assertEquals("thermal:lead_gear", result.get("id").getAsString(), "readable by a codec that knows only id");
        result.addProperty("item", "alltheores:lead_gear");
        LegacyRecipeJson1201.exit(view);
        JsonObject back = real.get(id("thermal:parts/lead_gear")).getAsJsonObject().getAsJsonObject("result");
        assertEquals("alltheores:lead_gear", back.get("id").getAsString());
        assertEquals("alltheores:lead_gear", back.get("item").getAsString());
    }

    /** The same aliased result, edited through "id" (a hook that builds stacks the 1.21.1 way): that edit wins and "item" follows. */
    @Test
    void anAliasedResultEditedThroughIdKeepsBothKeysEqual() {
        Map<Identifier, JsonElement> real = new HashMap<>();
        real.put(id("thermal:parts/lead_gear"), json("{\"type\":\"minecraft:crafting_shaped\",\"key\":{\"#\":{\"tag\":\"c:ingots/lead\"}},"
                + "\"pattern\":[\"#\"],\"result\":{\"id\":\"thermal:lead_gear\",\"count\":1,\"item\":\"thermal:lead_gear\"}}"));
        Map<Identifier, JsonElement> view = LegacyRecipeJson1201.enter(real);
        view.get(id("thermal:parts/lead_gear")).getAsJsonObject().getAsJsonObject("result").addProperty("id", "alltheores:lead_gear");
        LegacyRecipeJson1201.exit(view);
        JsonObject back = real.get(id("thermal:parts/lead_gear")).getAsJsonObject().getAsJsonObject("result");
        assertEquals("alltheores:lead_gear", back.get("id").getAsString());
        assertEquals("alltheores:lead_gear", back.get("item").getAsString());
    }

    /**
     * A hook whose mod reads tags under their converted names (a script mod whose literals the layer translates to c:) sees c: tags, so its
     * translated literal matches; another legacy hook still sees the forge: tag. Either way an edit comes back in the converted names.
     */
    @Test
    void aHookRegisteredForModernTagsSeesTheConvertedTags() {
        LegacyRecipeJson1201.modernTagsFor("com/example/scripts/");
        Map<Identifier, JsonElement> real = new HashMap<>();
        real.put(id("bees:centrifuge/comb"), json("{\"type\":\"bees:centrifuge\",\"outputs\":[{\"item\":{\"tag\":\"c:pollen\"},\"chance\":20}]}"));

        Map<Identifier, JsonElement> scripts = LegacyRecipeJson1201.enter(real, "com/example/scripts/mixin/RecipeManagerMixin");
        JsonObject seen = scripts.get(id("bees:centrifuge/comb")).getAsJsonObject().getAsJsonArray("outputs").get(0).getAsJsonObject();
        assertEquals("c:pollen", seen.getAsJsonObject("item").get("tag").getAsString());
        LegacyRecipeJson1201.exit(scripts);

        Map<Identifier, JsonElement> other = LegacyRecipeJson1201.enter(real, "com/example/unifier/mixin/RecipeManagerMixin");
        JsonObject legacy = other.get(id("bees:centrifuge/comb")).getAsJsonObject().getAsJsonArray("outputs").get(0).getAsJsonObject();
        assertEquals("forge:pollen", legacy.getAsJsonObject("item").get("tag").getAsString());
        LegacyRecipeJson1201.exit(other);
        assertEquals("c:pollen", real.get(id("bees:centrifuge/comb")).getAsJsonObject().getAsJsonArray("outputs").get(0).getAsJsonObject()
                .getAsJsonObject("item").get("tag").getAsString(), "untouched entries keep their 1.21.1 JSON");
    }

    @Test
    void ingredientsKeepTheirItemKeyAndUnmappedTagsStay() {
        JsonObject o = json("{\"ingredients\":[{\"item\":\"minecraft:stick\"},{\"tag\":\"minecraft:planks\"}],\"result\":{\"id\":\"minecraft:torch\","
                + "\"count\":4,\"components\":{}},\"output\":{\"id\":\"x:y\",\"type\":\"z\"}}");
        JsonObject legacy = LegacyRecipeJson1201.toLegacy(o).getAsJsonObject();
        assertEquals("minecraft:stick", legacy.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals("minecraft:planks", legacy.getAsJsonArray("ingredients").get(1).getAsJsonObject().get("tag").getAsString());
        assertEquals("minecraft:torch", legacy.getAsJsonObject("result").get("item").getAsString());
        assertTrue(legacy.getAsJsonObject("output").has("id"), "an object with other keys is not an item stack");
        assertSame(o.getAsJsonArray("ingredients"), legacy.getAsJsonArray("ingredients"), "unchanged parts are shared, not copied");
    }

    @Test
    void blockAndFluidReferencesKeepTheirIdKey() {
        // AE2's entropy recipes name blocks and fluids by {"id": ...}; renamed to "item", the hosted KubeJS's parse found no input and dropped them
        JsonObject o = json("{\"type\":\"ae2:entropy\",\"input\":{\"fluid\":{\"id\":\"minecraft:water\"}},\"mode\":\"cool\","
                + "\"output\":{\"block\":{\"id\":\"minecraft:ice\"},\"drops\":[{\"id\":\"minecraft:snowball\"}]}}");
        JsonObject legacy = LegacyRecipeJson1201.toLegacy(o).getAsJsonObject();
        assertEquals("minecraft:water", legacy.getAsJsonObject("input").getAsJsonObject("fluid").get("id").getAsString());
        assertEquals("minecraft:ice", legacy.getAsJsonObject("output").getAsJsonObject("block").get("id").getAsString());
        assertEquals("minecraft:snowball", legacy.getAsJsonObject("output").getAsJsonArray("drops").get(0).getAsJsonObject().get("item").getAsString(),
                "an item stack elsewhere in the same recipe still shows its 1.20.1 key");
    }

    @Test
    void aStackOfALegacyModThatSaidIdIsReadableUnderIdAndAnEditOfIdWins() {
        // Ad Astra 1.19.2's compressing output {"id": ..., "count": 1}, read by a codec that knows only "id"
        Map<Identifier, JsonElement> real = new HashMap<>();
        real.put(id("ad_astra:compressing/desh_plate"), json("{\"type\":\"ad_astra:compressing\",\"input\":{\"tag\":\"c:ingots/desh\"},"
                + "\"output\":{\"id\":\"ad_astra:desh_plate\",\"count\":1},\"cookTime\":200}"));
        Map<Identifier, JsonElement> view = LegacyRecipeJson1201.enter(real);
        JsonObject output = view.get(id("ad_astra:compressing/desh_plate")).getAsJsonObject().getAsJsonObject("output");
        assertEquals("ad_astra:desh_plate", output.get("id").getAsString());
        assertEquals("ad_astra:desh_plate", output.get("item").getAsString());

        output.addProperty("id", "lctest:plate"); // a hook that edits the key its mod uses
        LegacyRecipeJson1201.exit(view);
        JsonObject back = real.get(id("ad_astra:compressing/desh_plate")).getAsJsonObject().getAsJsonObject("output");
        assertEquals("lctest:plate", back.get("id").getAsString());
        assertFalse(back.has("item"));
    }

    @Test
    void aStackTheHookBuiltAnewUnderItemGoesBackUnderId() {
        // a unifier that replaces the output object with its own {"item": ..., "count": n}
        Map<Identifier, JsonElement> real = new HashMap<>();
        real.put(id("ad_astra:compressing/iron_plate"), json("{\"type\":\"ad_astra:compressing\",\"input\":{\"tag\":\"c:ingots/iron\"},"
                + "\"output\":{\"id\":\"ad_astra:iron_plate\",\"count\":1},\"cookTime\":200}"));
        Map<Identifier, JsonElement> view = LegacyRecipeJson1201.enter(real);
        view.get(id("ad_astra:compressing/iron_plate")).getAsJsonObject().add("output", json("{\"item\":\"lctest:iron_plate\",\"count\":1}"));
        LegacyRecipeJson1201.exit(view);
        JsonObject back = real.get(id("ad_astra:compressing/iron_plate")).getAsJsonObject().getAsJsonObject("output");
        assertEquals("lctest:iron_plate", back.get("id").getAsString());
        assertFalse(back.has("item"));
    }
}
