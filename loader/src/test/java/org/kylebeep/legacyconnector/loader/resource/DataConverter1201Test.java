package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tiny hand-written samples of the Forge 1.20.1 formats (shaped like real corpus files), converted to what NeoForge 1.21.1 reads. */
class DataConverter1201Test {
    private static JsonElement one(String path, String json, String expectedPath) {
        List<DataConverter1201.Out> outs = DataConverter1201.convert(path, json.getBytes(StandardCharsets.UTF_8), new DataConverter1201.Stats());
        assertEquals(1, outs.size());
        assertEquals(expectedPath, outs.get(0).path());
        return JsonParser.parseString(new String(outs.get(0).data(), StandardCharsets.UTF_8));
    }

    private static void same(String expected, JsonElement actual) {
        assertEquals(JsonParser.parseString(expected), actual);
    }

    /** Occultism: data/minecraft/loot_tables/empty.json. 1.20.1 kept the built-in empty table over it; 1.21.1 would register the id twice. */
    @Test
    void aPacksOwnMinecraftEmptyLootTableIsDropped() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        byte[] json = "{\"type\":\"minecraft:empty\",\"pools\":[]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(DataConverter1201.convert("data/minecraft/loot_tables/empty.json", json, stats).isEmpty());
        assertEquals(1, stats.total());
        assertEquals(1, DataConverter1201.convert("data/m/loot_tables/empty.json", json, new DataConverter1201.Stats()).size(), "a mod's own empty table stays");
    }

    /** Deep Aether's stormforged_upgrade_treasure: the "rolls" of a library's loot modifier are an int provider of the game (#768). */
    @Test
    void theNumberProvidersOfALootModifierLoseTheirWrapper() {
        JsonElement out = one("data/m/loot_modifiers/treasure.json", """
                {"type":"lib:add_dungeon_loot","conditions":[],"entries":[{"data":{"Count":1,"id":"m:template"},"weight":2}],
                 "rolls":{"type":"minecraft:uniform","value":{"max_inclusive":1,"min_inclusive":1}}}
                """, "data/m/loot_modifiers/treasure.json");
        same("{\"type\":\"minecraft:uniform\",\"max_inclusive\":1,\"min_inclusive\":1}", out.getAsJsonObject().get("rolls"));
        // a "value" that is none of a provider's is the mod's own
        String own = "{\"type\":\"uniform\",\"value\":{\"color\":3}}";
        same(own, one("data/m/skills/a.json", own, "data/m/skills/a.json"));
    }

    /** 1.20.1 read an override of anything but the game's own armour as no override at all; 1.21.1 drops the whole trim material (#768). */
    @Test
    void aTrimMaterialKeepsOnlyOverridesOfTheGamesArmour() {
        String head = "{\"asset_name\":\"a\",\"description\":{\"translate\":\"t\"},\"ingredient\":\"m:a\",\"item_model_index\":0.7";
        same(head + "}", one("data/m/trim_material/a.json", head + ",\"override_armor_materials\":{\"skyjade\":\"skyjade_darker\"}}", "data/m/trim_material/a.json"));
        String vanilla = head + ",\"override_armor_materials\":{\"iron\":\"iron_darker\"}}";
        same(vanilla, one("data/m/trim_material/b.json", vanilla, "data/m/trim_material/b.json"));
    }

    @Test
    void advancementCriteriaModifiersNameTheReplaceFlag() {
        JsonElement out = one("data/m/modifiers/advancements/husbandry/breed.json", """
                {"modifiers":[{"type":"criteria","config":{"criteria":{"m:bred":{"trigger":"m:bred"}},
                 "indexed_requirements":[{"index":0,"replace":false,"requirements":["m:bred"]}]}},
                 {"type":"criteria","config":{"criteria":{"m:x":{"trigger":"m:x"}},"requirements":[["m:x"]],"should_replace_requirements":true}},
                 {"type":"parent","config":"minecraft:story/root"}],
                 "priority":"normal","selector":"minecraft:husbandry/breed_an_animal"}
                """, "data/m/modifiers/advancements/husbandry/breed.json");
        var mods = out.getAsJsonObject().getAsJsonArray("modifiers");
        assertEquals(false, mods.get(0).getAsJsonObject().getAsJsonObject("config").get("should_replace_requirements").getAsBoolean());
        assertEquals(true, mods.get(1).getAsJsonObject().getAsJsonObject("config").get("should_replace_requirements").getAsBoolean());
        assertEquals("minecraft:story/root", mods.get(2).getAsJsonObject().get("config").getAsString());
        assertEquals(1, mods.get(0).getAsJsonObject().getAsJsonObject("config").getAsJsonArray("indexed_requirements").size());
    }

    @Test
    void recipesNestedInAModRecipeAreConverted() {
        JsonElement out = one("data/m/recipes/n.json", """
                {"type":"m:gog_alternation","base":{"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:stick"}],"result":{"item":"m:a"}},
                 "gog":{"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:stick"}],"result":{"count":2,"item":"m:b"}}}
                """, "data/m/recipe/n.json");
        assertEquals("m:a", out.getAsJsonObject().getAsJsonObject("base").getAsJsonObject("result").get("id").getAsString());
        assertEquals("m:b", out.getAsJsonObject().getAsJsonObject("gog").getAsJsonObject("result").get("id").getAsString());
    }

    /** Botania's water rod: a key of the mod's own fuzzy NBT type keeps its "nbt" (the mod's serializer reads it); a plain item key loses it. */
    @Test
    void aModIngredientTypeKeepsItsNbt() {
        JsonElement out = one("data/m/recipes/rod.json", """
                {"type":"minecraft:crafting_shaped","pattern":["B","T"],
                 "key":{"B":{"type":"m:fuzzy_nbt","item":"minecraft:potion","nbt":"{Potion:\\"minecraft:water\\"}"},
                        "T":{"item":"minecraft:stick","nbt":"{a:1b}"}},"result":{"item":"m:rod"}}
                """, "data/m/recipe/rod.json");
        JsonObject key = out.getAsJsonObject().getAsJsonObject("key");
        assertEquals("{Potion:\"minecraft:water\"}", key.getAsJsonObject("B").get("nbt").getAsString());
        assertFalse(key.getAsJsonObject("T").has("nbt"));
    }

    @Test
    void pathsBecomeSingular() {
        assertEquals("data/m/recipe/a.json", DataConverter1201.mapPath("data/m/recipes/a.json"));
        assertEquals("data/m/loot_table/blocks/a.json", DataConverter1201.mapPath("data/m/loot_tables/blocks/a.json"));
        assertEquals("data/m/advancement/recipes/x.json", DataConverter1201.mapPath("data/m/advancements/recipes/x.json"));
        assertEquals("data/m/structure/house.nbt", DataConverter1201.mapPath("data/m/structures/house.nbt"));
        assertEquals("data/m/tags/block/ores.json", DataConverter1201.mapPath("data/m/tags/blocks/ores.json"));
        assertEquals("data/m/tags/entity_type/x.json", DataConverter1201.mapPath("data/m/tags/entity_types/x.json"));
        // Forge 36's own tag folders of three vanilla registries
        assertEquals("data/m/tags/block_entity_type/x.json", DataConverter1201.mapPath("data/m/tags/tile_entity_types/x.json"));
        assertEquals("data/m/tags/potion/x.json", DataConverter1201.mapPath("data/m/tags/potions/x.json"));
        assertEquals("data/m/tags/enchantment/x.json", DataConverter1201.mapPath("data/m/tags/enchantments/x.json"));
        assertEquals("data/m/tags/worldgen/biome/x.json", DataConverter1201.mapPath("data/m/tags/worldgen/biome/x.json"));
        assertEquals("data/m/worldgen/biome/x.json", DataConverter1201.mapPath("data/m/worldgen/biome/x.json"));
        assertEquals("assets/m/models/block/x.json", DataConverter1201.mapPath("assets/m/models/block/x.json"));
    }

    @Test
    void modelNamingTheRenamedVanillaGrassTextureIsRepointed() {
        same("{\"parent\":\"minecraft:block/cross\",\"textures\":{\"cross\":\"minecraft:block/short_grass\",\"p\":\"block/short_grass\",\"own\":\"m:block/grass\",\"r\":\"#cross\"}}",
                one("assets/m/models/block/x.json",
                        "{\"parent\":\"minecraft:block/cross\",\"textures\":{\"cross\":\"minecraft:block/grass\",\"p\":\"block/grass\",\"own\":\"m:block/grass\",\"r\":\"#cross\"}}",
                        "assets/m/models/block/x.json"));
    }

    @Test
    void forgeWhiteAndThePlayerSkinAreRepointedAlsoInsideLoaderParts() {
        same("{\"textures\":{\"w\":\"neoforge:white\",\"s\":\"minecraft:entity/player/wide/steve\",\"own\":\"m:white\"},"
                        + "\"children\":{\"a\":{\"textures\":{\"w\":\"neoforge:white\"}}}}",
                one("assets/m/models/block/x.json",
                        "{\"textures\":{\"w\":\"forge:white\",\"s\":\"minecraft:entity/steve\",\"own\":\"m:white\"},"
                                + "\"children\":{\"a\":{\"textures\":{\"w\":\"forge:white\"}}}}",
                        "assets/m/models/block/x.json"));
        assertEquals("neoforge:white", DataConverter1201.renamedTexture("forge:white"));
        assertEquals("neoforge:item/mask/bucket_fluid", DataConverter1201.renamedTexture("forge:item/mask/bucket_fluid"));
        assertNull(DataConverter1201.renamedTexture("forge:block/unknown"));
        assertEquals("entity/player/wide/steve", DataConverter1201.renamedTexture("entity/steve"));
        assertNull(DataConverter1201.renamedTexture("m:block/grass"));
    }

    /** Shaped like a jar model with a solid cork and a translucent glass layer: Forge's multi-layer loader becomes NeoForge's composite. */
    @Test
    void multiLayerModelBecomesCompositeWithRenderTypes() {
        same("{\"parent\":\"m:block/jar\",\"loader\":\"neoforge:composite\",\"textures\":{\"particle\":\"m:blocks/side\"},"
                        + "\"children\":{\"solid\":{\"parent\":\"m:block/cork\",\"render_type\":\"minecraft:solid\"},"
                        + "\"translucent\":{\"parent\":\"m:block/glass\",\"textures\":{\"0\":\"m:blocks/side\"},\"render_type\":\"minecraft:translucent\"}}}",
                one("assets/m/models/block/jar_tinted.json",
                        "{\"parent\":\"m:block/jar\",\"loader\":\"forge:multi-layer\",\"layers\":{\"solid\":{\"parent\":\"m:block/cork\"},"
                                + "\"translucent\":{\"parent\":\"m:block/glass\",\"textures\":{\"0\":\"m:blocks/side\"}}},\"textures\":{\"particle\":\"m:blocks/side\"}}",
                        "assets/m/models/block/jar_tinted.json"));
    }

    /** Forge 36's multi-layer loader read only the chunk layer names: a "base" layer or stray "textures" under layers was never drawn. */
    @Test
    void multiLayerKeysThatAreNoChunkLayerAreLeftOut() {
        same("{\"parent\":\"m:block/ore\",\"loader\":\"neoforge:composite\",\"children\":{\"solid\":{\"parent\":\"m:block/stone\",\"render_type\":\"minecraft:solid\"},"
                        + "\"cutout\":{\"parent\":\"m:block/gem\",\"render_type\":\"minecraft:cutout\"}}}",
                one("assets/m/models/block/ore.json",
                        "{\"parent\":\"m:block/ore\",\"loader\":\"forge:multi-layer\",\"layers\":{\"base\":{\"parent\":\"m:block/stone\"},"
                                + "\"solid\":{\"parent\":\"m:block/stone\"},\"textures\":{\"0\":\"m:block/gem\"},\"cutout\":{\"parent\":\"m:block/gem\"}}}",
                        "assets/m/models/block/ore.json"));
    }

    /** A loot table guarded by a library's top-level global_conditions (mod_loaded of another mod) is guarded by NeoForge's conditions instead. */
    @Test
    void globalConditionsBecomeNeoForgeConditions() {
        JsonObject out = one("data/m/loot_tables/blocks/x.json",
                "{\"global_conditions\":[{\"modid\":\"other\",\"type\":\"forge:mod_loaded\"}],\"type\":\"minecraft:block\",\"pools\":[]}",
                "data/m/loot_table/blocks/x.json").getAsJsonObject();
        assertFalse(out.has("global_conditions"));
        JsonArray conds = out.getAsJsonArray("neoforge:conditions");
        assertEquals(1, conds.size());
        assertEquals("neoforge:mod_loaded", conds.get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("other", conds.get(0).getAsJsonObject().get("modid").getAsString());
    }

    /**
     * A loot table a library guards with a top-level conditions list (its own reload hook skipped the table when one failed, such as a disabled module):
     * NeoForge's conditions do it now. Pool conditions stay vanilla loot conditions.
     */
    @Test
    void topLevelLootTableConditionsBecomeNeoForgeConditions() {
        JsonObject out = one("data/m/loot_tables/chests/x.json",
                "{\"conditions\":[{\"type\":\"m:module\",\"module\":\"adventure\"}],\"pools\":[{\"rolls\":1,\"conditions\":[{\"condition\":"
                        + "\"minecraft:random_chance\",\"chance\":0.5}],\"entries\":[]}]}",
                "data/m/loot_table/chests/x.json").getAsJsonObject();
        assertFalse(out.has("conditions"));
        assertEquals("m:module", out.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(1, out.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("conditions").size());
    }

    /** A fishing table's location check on biomes 1.18 removed or renamed: 1.21.1 would fail the whole table on the removed id. */
    @Test
    void removedVanillaBiomesNeverMatchAndRenamedOnesGetTheirNewId() {
        JsonObject out = one("data/m/loot_tables/gameplay/fishing/deep.json", """
                {"type":"minecraft:fishing","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:cod"}],
                 "conditions":[{"condition":"minecraft:alternative","terms":[{"condition":"minecraft:location_check","predicate":{"biome":"minecraft:deep_warm_ocean"}}]},
                               {"condition":"minecraft:location_check","predicate":{"biomes":["minecraft:deep_lukewarm_ocean","minecraft:mountains",
                                "minecraft:desert_hills","m:own"]}}]}]}
                """, "data/m/loot_table/gameplay/fishing/deep.json").getAsJsonObject();
        JsonArray conds = out.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("conditions");
        JsonObject nested = conds.get(0).getAsJsonObject().getAsJsonArray("terms").get(0).getAsJsonObject();
        assertEquals(new JsonArray(), nested.getAsJsonObject("predicate").get("biomes"), nested.toString());
        JsonArray kept = conds.get(1).getAsJsonObject().getAsJsonObject("predicate").getAsJsonArray("biomes");
        assertEquals("[\"minecraft:deep_lukewarm_ocean\",\"minecraft:windswept_hills\",\"m:own\"]", kept.toString());
    }

    @Test
    void forgeFoldersMoveToNeoForge() {
        assertEquals("data/m/neoforge/biome_modifier/x.json", DataConverter1201.mapPath("data/m/forge/biome_modifier/x.json"));
        assertEquals("data/neoforge/loot_modifiers/global_loot_modifiers.json", DataConverter1201.mapPath("data/forge/loot_modifiers/global_loot_modifiers.json"));
        assertEquals("data/c/tags/item/ingots/iron.json", DataConverter1201.mapPath("data/forge/tags/items/ingots/iron.json"));
        assertEquals("data/c/tags/block/glass_blocks/colorless.json", DataConverter1201.mapPath("data/forge/tags/blocks/glass/colorless.json"));
        assertEquals("data/c/tags/worldgen/biome/is_hot/overworld.json", DataConverter1201.mapPath("data/forge/tags/worldgen/biome/is_hot/overworld.json"));
    }

    @Test
    void advancementWithEmptyRequirementsAndNumericStatePredicateLoads() {
        JsonElement r = one("data/m/advancements/a.json", """
                {"criteria":{"x":{"trigger":"minecraft:item_used_on_block","conditions":{"location":[{"condition":"minecraft:location_check",
                "predicate":{"block":{"blocks":["m:forge"],"state":{"material":0,"lit":true}}}}]}}},"requirements":[]}""",
                "data/m/advancement/a.json");
        org.junit.jupiter.api.Assertions.assertFalse(r.getAsJsonObject().has("requirements"));
        org.junit.jupiter.api.Assertions.assertTrue(r.toString().contains("\"material\":\"0\",\"lit\":\"true\""), r.toString());
    }

    @Test
    void modShapelessWrapperResultIsConverted() {
        JsonElement r = one("data/m/recipes/k.json", """
                {"type":"m:special_key","category":"misc","ingredients":[{"item":"m:key"},{"tag":"forge:ingots/iron"}],
                 "result":{"item":"m:key","nbt":"{enchant:true}"}}""", "data/m/recipe/k.json");
        assertTrue(r.getAsJsonObject().getAsJsonObject("result").has("id"));
        assertEquals("c:ingots/iron", r.getAsJsonObject().getAsJsonArray("ingredients").get(1).getAsJsonObject().get("tag").getAsString());
    }

    @Test
    void shapedRecipe() {
        JsonElement r = one("data/m/recipes/a.json", """
                {"type":"minecraft:crafting_shaped","category":"misc","pattern":["#"],"key":{"#":{"tag":"forge:ingots/iron"}},
                 "result":{"item":"m:thing","count":2},"conditions":[{"type":"forge:mod_loaded","modid":"x"}]}""", "data/m/recipe/a.json");
        same("""
                {"type":"minecraft:crafting_shaped","category":"misc","pattern":["#"],"key":{"#":{"tag":"c:ingots/iron"}},
                 "result":{"id":"m:thing","count":2},"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"x"}]}""", r);
    }

    /**
     * A recipe a mod's own pack serves that is already in 1.21.1's shape (the layer's vanilla recipe builders write their results that way at run time)
     * passes through unchanged.
     */
    @Test
    void aRecipeAlreadyInTheNewShapeIsLeftAlone() {
        String shaped = """
                {"type":"minecraft:crafting_shaped","category":"building","key":{"#":{"item":"minecraft:oak_planks"}},"pattern":["#  ","## ","###"],
                 "result":{"count":4,"id":"minecraft:oak_stairs"},"show_notification":true}""";
        same(shaped, one("data/m/recipes/stairs.json", shaped, "data/m/recipe/stairs.json"));
        String blasting = """
                {"type":"minecraft:blasting","category":"misc","cookingtime":100,"experience":0.15,"ingredient":{"item":"minecraft:oak_log"},
                 "result":{"count":1,"id":"minecraft:charcoal"}}""";
        same(blasting, one("data/m/recipes/charcoal.json", blasting, "data/m/recipe/charcoal.json"));
    }

    @Test
    void smeltingAndStonecuttingResults() {
        same("{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"a:b\"},\"result\":{\"id\":\"c:d\"}}",
                one("data/m/recipes/s.json", "{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"a:b\"},\"result\":\"c:d\"}", "data/m/recipe/s.json"));
        same("{\"type\":\"minecraft:stonecutting\",\"ingredient\":{\"item\":\"a:b\"},\"result\":{\"id\":\"c:d\",\"count\":2}}",
                one("data/m/recipes/s.json", "{\"type\":\"minecraft:stonecutting\",\"ingredient\":{\"item\":\"a:b\"},\"result\":\"c:d\",\"count\":2}", "data/m/recipe/s.json"));
    }

    /** Forge's default ingredient type written out ({@code minecraft:item}): NeoForge's ingredient codec has no type of that name. */
    @Test
    void theVanillaIngredientTypeIsLeftOutOfRecipesTheGameReads() {
        String typed = "{\"type\":\"minecraft:item\",\"item\":\"a:b\"}", plain = "{\"item\":\"a:b\"}", result = "\"result\":{\"id\":\"c:d\"}";
        for (String recipe : List.of("{\"type\":\"minecraft:smelting\",\"ingredient\":%s," + result + "}",
                "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[%1$s,[%1$s,{\"tag\":\"x:y\"}]]," + result + "}",
                "{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"a\"],\"key\":{\"a\":%s}," + result + "}")) {
            same(recipe.formatted(plain), one("data/m/recipes/t.json", recipe.formatted(typed), "data/m/recipe/t.json"));
        }
        // a mod's own recipe type reads its JSON itself
        String own = "{\"type\":\"m:press\",\"input\":" + typed + "}";
        same(own, one("data/m/recipes/u.json", own, "data/m/recipe/u.json"));
    }

    /** Forge read an array inside an ingredient as more alternatives; the list of a shapeless recipe stays a list of ingredients. */
    @Test
    void anArrayInsideAnIngredientIsMoreAlternatives() {
        String alternatives = "[{\"item\":\"a:a\"},[{\"item\":\"a:b\"},[{\"item\":\"a:c\"}]]]", flat = "[{\"item\":\"a:a\"},{\"item\":\"a:b\"},{\"item\":\"a:c\"}]";
        same("{\"type\":\"minecraft:smelting\",\"ingredient\":" + flat + ",\"result\":{\"id\":\"c:d\"}}", one("data/m/recipes/s.json",
                "{\"type\":\"minecraft:smelting\",\"ingredient\":" + alternatives + ",\"result\":{\"item\":\"c:d\"}}", "data/m/recipe/s.json"));
        same("{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[" + flat + ",{\"item\":\"a:d\"},[{\"item\":\"a:e\"}]],\"result\":{\"id\":\"c:d\"}}",
                one("data/m/recipes/l.json", "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[" + alternatives
                        + ",{\"item\":\"a:d\"},[{\"item\":\"a:e\"}]],\"result\":{\"item\":\"c:d\"}}", "data/m/recipe/l.json"));
    }

    @Test
    void nbtInResultsBecomesComponentsWhereKnown() {
        JsonElement r = one("data/m/recipes/p.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:glass_bottle"}],
                 "result":{"item":"minecraft:potion","nbt":"{Potion:\\"minecraft:water\\"}"}}""", "data/m/recipe/p.json");
        same("""
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:glass_bottle"}],
                 "result":{"id":"minecraft:potion","components":{"minecraft:potion_contents":{"potion":"minecraft:water"}}}}""", r);
    }

    @Test
    void patchouliGuideKeepsItsBookIdAndExistingConditions() {
        var before = DataConverter1201.nativeBuild;
        DataConverter1201.nativeBuild = "patchouli"::equals;
        try {
            patchouliGuideAsComponent();
        } finally {
            DataConverter1201.nativeBuild = before;
        }
    }

    @Test
    void patchouliGuideStaysCustomDataWhenTheLegacyBuildIsHosted() {
        var before = DataConverter1201.nativeBuild;
        DataConverter1201.nativeBuild = id -> false;
        try {
            same("""
                    {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:book"}],
                     "result":{"id":"patchouli:guide_book","components":{"minecraft:custom_data":"{\\"patchouli:book\\":\\"m:guide\\"}"}},
                     "neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"patchouli"}]}""",
                    one("data/m/recipes/guide.json", """
                            {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:book"}],
                             "result":{"item":"patchouli:guide_book","nbt":{"patchouli:book":"m:guide"}}}""", "data/m/recipe/guide.json"));
        } finally {
            DataConverter1201.nativeBuild = before;
        }
    }

    private static void patchouliGuideAsComponent() {
        same("""
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:book"}],
                 "result":{"id":"patchouli:guide_book","components":{"patchouli:book":"m:guide"}},
                 "neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"other"},
                                        {"type":"neoforge:mod_loaded","modid":"patchouli"}]}""",
                one("data/m/recipes/guide.json", """
                        {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:book"}],
                         "result":{"item":"patchouli:guide_book","nbt":{"patchouli:book":"m:guide"}},
                         "conditions":[{"type":"forge:mod_loaded","modid":"other"}]}""", "data/m/recipe/guide.json"));
    }

    @Test
    void patchouliPotionStacksBecomeComponentArguments() {
        withNativePatchouli(DataConverter1201Test::patchouliPotionStacks);
    }

    /** A hosted legacy Patchouli parses the stack strings it was written with: the {Potion:...} tag stays. */
    @Test
    void patchouliPotionStacksStayForAHostedLegacyPatchouli() {
        var before = DataConverter1201.nativeBuild;
        DataConverter1201.nativeBuild = id -> false;
        try {
            String path = "data/m/patchouli_books/guide/en_us/entries/potion.json";
            String legacy = "{\"icon\":\"minecraft:potion{Potion:'m:drink'}\"}";
            same(legacy, one(path, legacy, path));
        } finally {
            DataConverter1201.nativeBuild = before;
        }
    }

    private static void withNativePatchouli(Runnable check) {
        var before = DataConverter1201.nativeBuild;
        DataConverter1201.nativeBuild = "patchouli"::equals;
        try {
            check.run();
        } finally {
            DataConverter1201.nativeBuild = before;
        }
    }

    private static void patchouliPotionStacks() {
        String path = "assets/m/patchouli_books/guide/en_us/entries/potion.json";
        same("""
                {"icon":"minecraft:potion[minecraft:potion_contents={potion:\\\"m:drink\\\"}]",
                 "pages":[{"type":"patchouli:spotlight","item":"minecraft:splash_potion[minecraft:potion_contents={potion:\\\"m:drink\\\"}]",
                           "text":"Example: minecraft:potion{Potion:'m:drink'}"}]}""",
                one(path, """
                        {"icon":"minecraft:potion{\\\"Potion\\\":\\\"m:drink\\\"}",
                         "pages":[{"type":"patchouli:spotlight","item":"minecraft:splash_potion{Potion:'m:drink'}",
                                   "text":"Example: minecraft:potion{Potion:'m:drink'}"}]}""", path));
    }

    @Test
    void patchouliPotionStackListsConvertEachStack() {
        withNativePatchouli(DataConverter1201Test::patchouliPotionStackLists);
    }

    private static void patchouliPotionStackLists() {
        String path = "assets/m/patchouli_books/guide/en_us/entries/potions.json";
        same("""
                {"pages":[{"type":"patchouli:spotlight",
                           "item":"minecraft:potion[minecraft:potion_contents={potion:\\"m:a\\"}],minecraft:apple,minecraft:potion[minecraft:potion_contents={potion:\\"m:b\\"}]",
                           "text":"Brew it, minecraft:potion{Potion:'m:a'}"}]}""",
                one(path, """
                        {"pages":[{"type":"patchouli:spotlight",
                                   "item":"minecraft:potion{Potion:\\"m:a\\"},minecraft:apple,minecraft:potion{Potion:\\"m:b\\"}",
                                   "text":"Brew it, minecraft:potion{Potion:'m:a'}"}]}""", path));
    }

    /** Patchouli 1.21.1 still parses {@code id{nbt}} for an entity; a component form there (or anywhere else that is no stack) empties the whole book. */
    @Test
    void patchouliFieldsThatAreNoStackStayAsTheyAre() {
        withNativePatchouli(() -> {
            String json = """
                    {"name":"m:entry{a:1}","category":"m:cat","advancement":"m:adv","flag":"mod:x{a:1}","icon":"minecraft:stick",
                     "pages":[{"type":"patchouli:entity","entity":"minecraft:armor_stand{ArmorItems:[{id:'m:boots',Count:1b},{id:'m:legs',Count:1b}],NoBasePlate:1b}"},
                              {"type":"patchouli:entity","entity":"m:keeper","text":"m:keeper{a:1}"},
                              {"type":"m:sacrifice","entity":"m:cat{variant:all_black}"},
                              {"type":"patchouli:multiblock","multiblock_id":"m:altar{a:1}","multiblock":{"mapping":{"A":"minecraft:chest[facing=north]{Lock:1b}"},"pattern":[["A","0"]]}},
                              {"type":"patchouli:crafting","recipe":"m:r{a:1}","recipe2":"m:s"},
                              {"type":"patchouli:link","url":"https://example.org/a{b:1}","link_text":"m:l{a:1}"},
                              {"type":"patchouli:quest","trigger":"m:adv{a:1}"}]}""";
            for (String path : new String[] {"assets/m/patchouli_books/guide/en_us/entries/mob.json", "data/m/patchouli_books/guide/en_us/entries/mob.json"}) {
                same(json, one(path, json, path));
            }
        });
    }

    /** The count stood before the tag and stands after the components now; extra_recipe_mappings has its stacks in the keys. */
    @Test
    void patchouliStacksWithACountAndRecipeMappingKeysConvert() {
        String path = "assets/m/patchouli_books/guide/en_us/entries/cards.json";
        withNativePatchouli(() -> same("""
                {"icon":"m:card[minecraft:custom_data={Reversed:1b}]#1","extra_recipe_mappings":{"m:jar[minecraft:custom_data={Drowned:1b}]":2,"m:plain":0},
                 "pages":[{"type":"spotlight","item":"minecraft:potion[minecraft:potion_contents={potion:\\"m:drink\\"}]#3"},
                          {"type":"spotlight","item":"tag:m:cards,m:card[minecraft:custom_data={Reversed:1b}]#2,m:empty"},
                          {"type":"m:show","input1":"m:card[minecraft:custom_data={Reversed:1b}]"}]}""",
                one(path, """
                        {"icon":"m:card#1{Reversed:1b}","extra_recipe_mappings":{"m:jar{Drowned: 1b}":2,"m:plain":0},
                         "pages":[{"type":"spotlight","item":"minecraft:potion#3{Potion:'m:drink'}"},
                                  {"type":"spotlight","item":"tag:m:cards, m:card#2{Reversed:1b},m:empty{}"},
                                  {"type":"m:show","input1":"m:card{Reversed:1b}"}]}""", path)));
    }

    @Test
    void modRecipeTypesKeepTheirFormat() {
        same("{\"type\":\"othermod:milling\",\"ingredients\":[{\"item\":\"a:b\"}],\"results\":[{\"item\":\"c:d\"}],\"neoforge:conditions\":[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"x\"}]}",
                one("data/m/recipes/s.json", "{\"type\":\"othermod:milling\",\"ingredients\":[{\"item\":\"a:b\"}],\"results\":[{\"item\":\"c:d\"}],\"conditions\":[{\"type\":\"forge:mod_loaded\",\"modid\":\"x\"}]}", "data/m/recipe/s.json"));
    }

    /** A predicate compares the saved string; the game saves a plain name as "Name" now, not as an object. */
    @Test
    void aNameInAnEntityPredicateIsInTheFormTheGameSaves() {
        java.util.function.UnaryOperator<String> converted = snbt -> {
            JsonObject pig = new JsonObject();
            pig.addProperty("type", "minecraft:pig");
            pig.addProperty("nbt", snbt);
            JsonObject kill = JsonParser.parseString("{\"criteria\":{\"k\":{\"trigger\":\"minecraft:player_killed_entity\",\"conditions\":{\"entity\":{}}}}}").getAsJsonObject();
            kill.getAsJsonObject("criteria").getAsJsonObject("k").getAsJsonObject("conditions").add("entity", pig);
            return entityNbt(one("data/m/advancements/k.json", kill.toString(), "data/m/advancement/k.json"));
        };
        assertEquals("{CustomName:\"\\\"Target\\\"\"}", converted.apply("{CustomName:'{\"text\":\"Target\"}'}"));
        assertEquals("{Passengers:[{CustomName:\"\\\"A\\\"\"}],Age:1}", converted.apply("{Passengers:[{CustomName:'{\"text\":\"A\"}'}],Age:1}"));
        for (String same : new String[] {"{CustomName:'{\"text\":\"T\",\"color\":\"red\"}'}", "{CustomName:'{\"translate\":\"a\"}'}", "{mine:'{\"text\":\"T\"}'}", "{Age:1}"})
            assertEquals(same, converted.apply(same));
    }

    /** The {@code nbt} string of the entity a converted criterion names, wherever the conversion put the predicate. */
    private static String entityNbt(JsonElement e) {
        if (e instanceof JsonObject o) {
            if (o.has("nbt") && o.get("nbt").isJsonPrimitive()) return o.get("nbt").getAsString();
            for (var x : o.entrySet()) {
                String found = entityNbt(x.getValue());
                if (found != null) return found;
            }
        } else if (e instanceof com.google.gson.JsonArray a) {
            for (JsonElement x : a) {
                String found = entityNbt(x);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test
    void conditionalRecipeBecomesOneRecipePerBranch() {
        String json = """
                {"type":"forge:conditional","recipes":[
                 {"conditions":[{"type":"forge:mod_loaded","modid":"a"}],"recipe":{"type":"minecraft:smelting","ingredient":{"item":"x:y"},"result":"x:z"}},
                 {"conditions":[{"type":"forge:not","value":{"type":"forge:mod_loaded","modid":"a"}}],"recipe":{"type":"minecraft:smelting","ingredient":{"item":"x:y"},"result":"x:w"}}]}""";
        List<DataConverter1201.Out> outs = DataConverter1201.convert("data/m/recipes/c.json", json.getBytes(StandardCharsets.UTF_8), new DataConverter1201.Stats());
        assertEquals(2, outs.size());
        assertEquals("data/m/recipe/c.json", outs.get(0).path());
        assertEquals("data/m/recipe/c_alt1.json", outs.get(1).path());
        String second = new String(outs.get(1).data(), StandardCharsets.UTF_8);
        assertTrue(second.contains("\"neoforge:not\"") && second.contains("\"id\":\"x:w\"") && second.contains("neoforge:conditions"), second);
    }

    /** Forge's RecipeManager skipped the whole file when its own conditions did not hold; its advancements asked the branches only. */
    @Test
    void theConditionsOfAConditionalRecipeFileHoldForEveryBranch() {
        String json = """
                {"type":"forge:conditional","conditions":[{"type":"forge:mod_loaded","modid":"a"}],"recipes":[
                 {"conditions":[{"type":"forge:true"}],"recipe":{"type":"m:ore","ingredient":{"item":"a:b"}}},
                 {"conditions":[{"type":"forge:mod_loaded","modid":"c"}],"recipe":{"type":"m:ore","ingredient":{"item":"a:d"}}}]}""";
        List<DataConverter1201.Out> outs = DataConverter1201.convert("data/m/recipes/c.json", json.getBytes(StandardCharsets.UTF_8), new DataConverter1201.Stats());
        assertEquals(2, outs.size());
        same("[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"a\"},{\"type\":\"neoforge:true\"}]", conditions(outs.get(0)));
        same("[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"a\"},{\"type\":\"neoforge:mod_loaded\",\"modid\":\"c\"}]", conditions(outs.get(1)));
        String advancement = """
                {"conditions":[{"type":"forge:mod_loaded","modid":"a"}],"advancements":[
                 {"conditions":[{"type":"forge:true"}],"advancement":{"criteria":{"x":{"trigger":"minecraft:tick"}}}}]}""";
        outs = DataConverter1201.convert("data/m/advancements/c.json", advancement.getBytes(StandardCharsets.UTF_8), new DataConverter1201.Stats());
        same("[{\"type\":\"neoforge:true\"}]", conditions(outs.get(0)));
    }

    private static JsonElement conditions(DataConverter1201.Out out) {
        return JsonParser.parseString(new String(out.data(), StandardCharsets.UTF_8)).getAsJsonObject().get("neoforge:conditions");
    }

    /**
     * A mod's own shears-only match_tool (1.16 "item", now "items"; or 1.20 "items") also takes NeoForge's shears_dig ability, as NeoForge gave vanilla's
     * tables; a match_tool with more than the item stays as it is.
     */
    @Test
    void shearsOnlyMatchToolAlsoTakesTheShearsAbility() {
        JsonElement r = one("data/m/loot_tables/blocks/leaves.json", """
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:alternatives","children":[
                  {"type":"minecraft:item","name":"m:leaves","conditions":[{"condition":"minecraft:match_tool","predicate":{"item":"minecraft:shears"}}]},
                  {"type":"minecraft:item","name":"m:vine","conditions":[{"condition":"match_tool","predicate":{"items":["shears"]}}]},
                  {"type":"minecraft:item","name":"m:sapling","conditions":[{"condition":"minecraft:inverted","term":
                    {"condition":"minecraft:match_tool","predicate":{"items":["minecraft:shears"],"count":{"min":1}}}}]}]}]}]}""",
                "data/m/loot_table/blocks/leaves.json");
        String any = "{\"condition\":\"minecraft:any_of\",\"terms\":[%s,{\"condition\":\"neoforge:can_item_perform_ability\",\"ability\":\"shears_dig\"}]}";
        same("""
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:alternatives","children":[
                  {"type":"minecraft:item","name":"m:leaves","conditions":[%s]},
                  {"type":"minecraft:item","name":"m:vine","conditions":[%s]},
                  {"type":"minecraft:item","name":"m:sapling","conditions":[{"condition":"minecraft:inverted","term":
                    {"condition":"minecraft:match_tool","predicate":{"items":["minecraft:shears"],"count":{"min":1}}}}]}]}]}]}""".formatted(
                any.formatted("{\"condition\":\"minecraft:match_tool\",\"predicate\":{\"items\":\"minecraft:shears\"}}"),
                any.formatted("{\"condition\":\"match_tool\",\"predicate\":{\"items\":[\"shears\"]}}")), r);
    }

    /** 1.16's single "item" of an item predicate is 1.17's "items": 1.21.1 ignores the old key, and a predicate without items matches anything. */
    @Test
    void sixteenItemPredicateItemBecomesItems() {
        JsonElement r = one("data/m/loot_tables/blocks/ore.json", """
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:ore",
                  "conditions":[{"condition":"minecraft:match_tool","predicate":{"item":"m:hammer","enchantments":[{"enchantment":"minecraft:silk_touch","levels":{"min":1}}]}}]}]}]}""",
                "data/m/loot_table/blocks/ore.json");
        same("""
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:ore",
                  "conditions":[{"condition":"minecraft:match_tool","predicate":{"items":"m:hammer",
                    "predicates":{"minecraft:enchantments":[{"enchantments":"minecraft:silk_touch","levels":{"min":1}}]}}}]}]}]}""", r);
    }

    /** 1.16 location predicates in loot: "biome", "feature", a block's "block" and a fluid's "tag" are 1.17+ holder sets (1.21.1 ignored the old keys). */
    @Test
    void sixteenLocationPredicateKeys() {
        JsonElement r = one("data/m/loot_tables/gameplay/fishing/junk.json", """
                {"type":"minecraft:fishing","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:a","conditions":[
                  {"condition":"minecraft:location_check","predicate":{"biome":"minecraft:deep_frozen_ocean"}},
                  {"condition":"minecraft:location_check","predicate":{"feature":"Village","block":{"block":"m:b","state":{"half":"upper"}},"fluid":{"tag":"minecraft:water"}}},
                  {"condition":"minecraft:location_check","predicate":{"feature":"m:tower"}}]}]}]}""",
                "data/m/loot_table/gameplay/fishing/junk.json");
        same("""
                {"type":"minecraft:fishing","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:a","conditions":[
                  {"condition":"minecraft:location_check","predicate":{"biomes":"minecraft:deep_frozen_ocean"}},
                  {"condition":"minecraft:location_check","predicate":{"block":{"state":{"half":"upper"},"blocks":"m:b"},"fluid":{"fluids":"#minecraft:water"},"structures":"#minecraft:village"}},
                  {"condition":"minecraft:location_check","predicate":{"structures":"m:tower"}}]}]}]}""", r);
    }

    /**
     * A vanilla biome 1.21.1 does not have (a pre-1.18 name) matched nothing on 1.20.1; on 1.21.1 it fails the whole table, so it becomes an empty
     * biome list. Existing vanilla biomes and mod biomes stay.
     */
    @Test
    void absentVanillaBiomeMatchesNothingInsteadOfFailingTheTable() {
        JsonElement r = one("data/m/loot_tables/gameplay/fishing/deep.json", """
                {"type":"minecraft:fishing","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:a","conditions":[{"condition":"minecraft:any_of","terms":[
                  {"condition":"minecraft:location_check","predicate":{"biome":"minecraft:deep_warm_ocean"}},
                  {"condition":"minecraft:location_check","predicate":{"biome":"minecraft:warm_ocean"}},
                  {"condition":"minecraft:location_check","predicate":{"biome":"m:reef"}}]}]}]}]}""",
                "data/m/loot_table/gameplay/fishing/deep.json");
        same("""
                {"type":"minecraft:fishing","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:a","conditions":[{"condition":"minecraft:any_of","terms":[
                  {"condition":"minecraft:location_check","predicate":{"biomes":[]}},
                  {"condition":"minecraft:location_check","predicate":{"biomes":"minecraft:warm_ocean"}},
                  {"condition":"minecraft:location_check","predicate":{"biomes":"m:reef"}}]}]}]}]}""", r);
    }

    /** 1.16 entity predicates: "player", "fishing_hook" and "catType" are type_specific sub-predicates; a game mode is a list. */
    @Test
    void sixteenEntityPredicateKeys() {
        JsonElement r = one("data/m/advancements/a.json", """
                {"criteria":{"a":{"trigger":"minecraft:tick","conditions":{"player":{"player":{"gamemode":"survival","stats":[{"type":"minecraft:used","stat":"m:x","value":{"min":115}}]}}}},
                  "b":{"trigger":"minecraft:fishing_rod_hooked","conditions":{"entity":{"fishing_hook":{"in_open_water":true}}}},
                  "c":{"trigger":"minecraft:tame_animal","conditions":{"entity":{"catType":"minecraft:textures/entity/cat/black.png"}}}}}""",
                "data/m/advancement/a.json");
        JsonObject crit = r.getAsJsonObject().getAsJsonObject("criteria");
        same("""
                {"type_specific":{"gamemode":["survival"],"stats":[{"type":"minecraft:used","stat":"m:x","value":{"min":115}}],"type":"minecraft:player"}}""",
                crit.getAsJsonObject("a").getAsJsonObject("conditions").get("player"));
        same("""
                {"type_specific":{"in_open_water":true,"type":"minecraft:fishing_hook"}}""", crit.getAsJsonObject("b").getAsJsonObject("conditions").get("entity"));
        same("""
                {"type_specific":{"type":"minecraft:cat","variant":"minecraft:black"}}""", crit.getAsJsonObject("c").getAsJsonObject("conditions").get("entity"));
    }

    /** 1.16 damage source flags ("is_projectile"...) are 1.19.4's damage type tags; "is_magic" is the witch's resistance tag, "bypasses_magic" the effects one. */
    @Test
    void sixteenDamageSourceFlags() {
        JsonElement r = one("data/m/advancements/d.json", """
                {"criteria":{"a":{"trigger":"minecraft:player_hurt_entity","conditions":{"damage":{"type":{"is_projectile":true,"is_magic":false,
                  "direct_entity":{"type":"m:trident"}}}}}}}""", "data/m/advancement/d.json");
        same("""
                {"direct_entity":{"type":"m:trident"},"tags":[{"id":"minecraft:is_projectile","expected":true},{"id":"minecraft:witch_resistant_to","expected":false}]}""",
                r.getAsJsonObject().getAsJsonObject("criteria").getAsJsonObject("a").getAsJsonObject("conditions").getAsJsonObject("damage").get("type"));
    }

    /** An item predicate of a type a mod registered with Forge (its own fields): kept whole as the layer's sub-predicate, which asks the mod's factory. */
    @Test
    void customItemPredicateTypeIsKeptForItsFactory() {
        JsonElement r = one("data/m/advancements/c.json", """
                {"criteria":{"a":{"trigger":"minecraft:inventory_changed","conditions":{"items":[{"type":"m:tool","materials":["m:iron"],"item":"m:pick"}]}}}}""",
                "data/m/advancement/c.json");
        same("""
                [{"predicates":{"legacyconnector:legacy_item_predicate":{"type":"m:tool","materials":["m:iron"],"item":"m:pick"}}}]""",
                r.getAsJsonObject().getAsJsonObject("criteria").getAsJsonObject("a").getAsJsonObject("conditions").get("items"));
    }

    @Test
    void lootTableFunctionsAndConditions() {
        JsonElement r = one("data/m/loot_tables/blocks/b.json", """
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[
                  {"type":"minecraft:item","name":"m:b","conditions":[{"condition":"minecraft:match_tool","predicate":{"enchantments":[{"enchantment":"minecraft:silk_touch","levels":{"min":1}}]}}],
                   "functions":[{"function":"minecraft:looting_enchant","count":{"min":0,"max":1}},{"function":"minecraft:set_nbt","tag":"{Potion:\\"minecraft:water\\"}"},
                                {"function":"minecraft:copy_nbt","source":"block_entity","ops":[]},{"function":"minecraft:enchant_with_levels","levels":30,"treasure":false}]},
                  {"type":"minecraft:loot_table","name":"m:other","conditions":[{"condition":"minecraft:random_chance_with_looting","chance":0.1,"looting_multiplier":0.05},
                                                                           {"condition":"forge:can_tool_perform_action","action":"shears_dig"}]}]}]}""", "data/m/loot_table/blocks/b.json");
        same("""
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[
                  {"type":"minecraft:item","name":"m:b","conditions":[{"condition":"minecraft:match_tool","predicate":{"predicates":{"minecraft:enchantments":[{"enchantments":"minecraft:silk_touch","levels":{"min":1}}]}}}],
                   "functions":[{"function":"minecraft:enchanted_count_increase","count":{"min":0,"max":1},"enchantment":"minecraft:looting"},{"function":"minecraft:set_potion","id":"minecraft:water"},
                                {"function":"legacyconnector:copy_nbt","source":"block_entity","ops":[]},{"function":"minecraft:enchant_with_levels","levels":30,"options":"#minecraft:in_enchanting_table"}]},
                  {"type":"minecraft:loot_table","value":"m:other","conditions":[{"condition":"minecraft:random_chance_with_enchanted_bonus","unenchanted_chance":0.1,
                      "enchanted_chance":{"type":"minecraft:linear","base":0.15000000000000002,"per_level_above_first":0.05},"enchantment":"minecraft:looting"},
                                                                           {"condition":"neoforge:can_item_perform_ability","ability":"shears_dig"}]}]}]}""", r);
    }

    @Test
    void setAttributesIsTheLayersFunctionWithTheOldModifiers() {
        JsonElement r = one("data/m/loot_tables/a.json", """
                {"pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:s","functions":[{"function":"minecraft:set_attributes","modifiers":[
                 {"name":"Power Up","attribute":"generic.attack_damage","operation":"multiply_base","amount":0.5,"slot":"mainhand",
                  "id":"2AD3F246-FEE1-4E67-B886-69FD380BB150"}]}]}]}]}""", "data/m/loot_table/a.json");
        JsonObject f = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject()
                .getAsJsonArray("functions").get(0).getAsJsonObject();
        assertEquals("legacyconnector:old_attributes", f.get("function").getAsString());
        JsonObject m = f.getAsJsonArray("modifiers").get(0).getAsJsonObject();
        assertEquals("2AD3F246-FEE1-4E67-B886-69FD380BB150", m.get("id").getAsString());
        assertEquals("multiply_base", m.get("operation").getAsString());
    }

    @Test
    void enchantFunctionsNameTheSetTheyDrewFrom() {
        JsonElement r = one("data/m/loot_tables/e.json", """
                {"pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:s","functions":[
                 {"function":"minecraft:enchant_with_levels","levels":5},{"function":"enchant_with_levels","levels":5,"treasure":true},
                 {"function":"minecraft:enchant_with_levels","levels":5,"options":["m:x"]},
                 {"function":"minecraft:enchant_randomly"},{"function":"minecraft:enchant_randomly","enchantments":[]}]}]}]}""", "data/m/loot_table/e.json");
        JsonArray f = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions");
        assertEquals("#minecraft:in_enchanting_table", f.get(0).getAsJsonObject().get("options").getAsString());
        assertEquals("#minecraft:on_random_loot", f.get(1).getAsJsonObject().get("options").getAsString());
        assertEquals("[\"m:x\"]", f.get(2).getAsJsonObject().get("options").toString());
        assertEquals("#minecraft:on_random_loot", f.get(3).getAsJsonObject().get("options").getAsString());
        assertEquals("#minecraft:on_random_loot", f.get(4).getAsJsonObject().get("options").getAsString());
    }

    @Test
    void advancementIconAndPredicates() {
        JsonElement r = one("data/m/advancements/a.json", """
                {"display":{"icon":{"item":"m:x","nbt":"{Foo:1}"},"title":"t"},
                 "criteria":{"c":{"trigger":"minecraft:inventory_changed","conditions":{"items":[{"tag":"forge:ingots/iron"},{"items":["m:x"],"nbt":"{A:1}"}]}}},
                 "conditions":[{"type":"forge:mod_loaded","modid":"x"}]}""", "data/m/advancement/a.json");
        same("""
                {"display":{"icon":{"id":"m:x","components":{"minecraft:custom_data":"{Foo:1}"}},"title":"t"},
                 "criteria":{"c":{"trigger":"minecraft:inventory_changed","conditions":{"items":[{"items":"#c:ingots/iron"},{"items":["m:x"],"predicates":{"minecraft:custom_data":"{A:1}"}}]}}},
                 "neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"x"}]}""", r);
    }

    @Test
    void advancementLocationBiomePredicateIsPluralizedFor1211() {
        String source = """
                {"criteria":{"a":{"trigger":"minecraft:location","conditions":{"player":[{"condition":"minecraft:entity_properties",
                  "entity":"this","predicate":{"location":{"biome":"prehistoricfauna:chinle_flats"}}}]}}},
                 "requirements":[["a"]]}
                """;
        JsonElement converted = one("data/prehistoricfauna/advancements/x.json", source, "data/prehistoricfauna/advancement/x.json");
        JsonObject location = converted.getAsJsonObject().getAsJsonObject("criteria").getAsJsonObject("a").getAsJsonObject("conditions")
                .getAsJsonArray("player").get(0).getAsJsonObject().getAsJsonObject("predicate").getAsJsonObject("location");
        assertEquals("prehistoricfauna:chinle_flats", location.get("biomes").getAsString());
        assertTrue(!location.has("biome"), converted.toString());
    }

    @Test
    void advancementLocationStructurePredicateIsPluralizedFor1211() {
        String source = """
                {
                  "criteria": {
                    "find_crash_site": {
                      "trigger": "minecraft:location",
                      "conditions": {
                        "player": [
                          {
                            "condition": "minecraft:entity_properties",
                            "entity": "this",
                            "predicate": {
                              "location": {
                                "structure": "alienevo:crash_site"
                              }
                            }
                          }
                        ]
                      }
                    }
                  },
                  "requirements": [["find_crash_site"]]
                }
                """;
        JsonElement converted = one(
                "data/alienevo/advancements/discover_ship.json",
                source,
                "data/alienevo/advancement/discover_ship.json");
        JsonObject location = converted.getAsJsonObject()
                .getAsJsonObject("criteria")
                .getAsJsonObject("find_crash_site")
                .getAsJsonObject("conditions")
                .getAsJsonArray("player")
                .get(0).getAsJsonObject()
                .getAsJsonObject("predicate")
                .getAsJsonObject("location");
        assertEquals("alienevo:crash_site", location.get("structures").getAsString());
        assertTrue(!location.has("structure"), converted.toString());

        List<DataConverter1201.Out> secondPass = DataConverter1201.convert(
                "data/alienevo/advancement/discover_ship.json",
                converted.toString().getBytes(StandardCharsets.UTF_8),
                new DataConverter1201.Stats());
        assertEquals(1, secondPass.size());
        assertEquals(converted, JsonParser.parseString(
                new String(secondPass.get(0).data(), StandardCharsets.UTF_8)));
    }

    @Test
    void tagsAndRenamedIds() {
        JsonElement r = one("data/forge/tags/blocks/glass.json", "{\"replace\":false,\"values\":[\"minecraft:glass\",\"#forge:glass/colorless\",\"minecraft:grass\"]}", "data/c/tags/block/glass_blocks.json");
        // a tag other mods and NeoForge fill too: an entry of this mod that names nothing must not take theirs with it
        same("{\"replace\":false,\"values\":[{\"id\":\"minecraft:glass\",\"required\":false},{\"id\":\"#c:glass_blocks/colorless\",\"required\":false},"
                + "{\"id\":\"minecraft:short_grass\",\"required\":false}]}", r);
    }

    @Test
    void additionsToNeoForgesOwnTagsAreOptional() {
        JsonElement r = one("data/neoforge/tags/blocks/needs_gold_tool.json", "{\"replace\":false,\"values\":[\"minecraft:glass\",\"gone:block\"]}",
                "data/neoforge/tags/block/needs_gold_tool.json");
        same("{\"replace\":false,\"values\":[{\"id\":\"minecraft:glass\",\"required\":false},{\"id\":\"gone:block\",\"required\":false}]}", r);
    }

    @Test
    void stringRequiredInTagEntriesBecomesBoolean() {
        JsonElement r = one("data/m/tags/entity_types/x.json", "{\"replace\":false,\"values\":[\"minecraft:pig\",{\"id\":\"minecraft:camel\",\"required\":\"false\"}]}",
                "data/m/tags/entity_type/x.json");
        same("{\"replace\":false,\"values\":[\"minecraft:pig\",{\"id\":\"minecraft:camel\",\"required\":false}]}", r);
    }

    @Test
    void biomeModifier() {
        JsonElement r = one("data/m/forge/biome_modifier/ore.json", "{\"type\":\"forge:add_features\",\"biomes\":\"#forge:is_overworld\",\"features\":\"m:ore\",\"step\":\"underground_ores\"}",
                "data/m/neoforge/biome_modifier/ore.json");
        same("{\"type\":\"neoforge:add_features\",\"biomes\":\"#c:is_overworld\",\"features\":\"m:ore\",\"step\":\"underground_ores\"}", r);
    }

    @Test
    void modelLoadersAndData() {
        JsonElement r = one("assets/m/models/item/x.json", "{\"loader\":\"forge:bucket\",\"parent\":\"forge:item/default\",\"fluid\":\"minecraft:water\"}", "assets/m/models/item/x.json");
        same("{\"loader\":\"neoforge:fluid_container\",\"parent\":\"neoforge:item/default\",\"fluid\":\"minecraft:water\"}", r);
        same("{\"textures\":{},\"neoforge_data\":{\"color\":1}}", one("assets/m/models/item/y.json", "{\"textures\":{},\"forge_data\":{\"color\":1}}", "assets/m/models/item/y.json"));
    }

    @Test
    void dimensionTypeGetsTheSpawnLightFields() {
        String s = one("data/m/dimension_type/d.json", "{\"ultrawarm\":false}", "data/m/dimension_type/d.json").toString();
        assertTrue(s.contains("monster_spawn_light_level") && s.contains("monster_spawn_block_light_limit"), s);
    }

    @Test
    void setContentsWithoutATypeGetsTheContainerComponent() {
        String s = one("data/m/loot_tables/blocks/b.json", "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"m:b\","
                + "\"functions\":[{\"function\":\"minecraft:set_contents\",\"entries\":[{\"type\":\"minecraft:dynamic\",\"name\":\"minecraft:contents\"}]}]}]}]}",
                "data/m/loot_table/blocks/b.json").toString();
        assertTrue(s.contains("\"component\":\"minecraft:container\""), s);
    }

    @Test
    void setLootTableWithoutATypeGetsTheChest() {
        String s = one("data/m/loot_tables/chests/c.json", "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:chest\","
                + "\"functions\":[{\"function\":\"minecraft:set_loot_table\",\"name\":\"minecraft:chests/end_city_treasure\"}]}]}]}",
                "data/m/loot_table/chests/c.json").toString();
        assertTrue(s.contains("\"type\":\"minecraft:chest\"") && s.contains("\"name\":\"minecraft:chests/end_city_treasure\""), s);
    }

    @Test
    void lootModifierWithoutATypeNamesItsOwnId() {
        String s = one("data/m/loot_modifiers/fiery_pick.json", "{\"conditions\":[]}", "data/m/loot_modifiers/fiery_pick.json").toString();
        assertTrue(s.contains("\"type\":\"m:fiery_pick\""), s);
    }

    @Test
    void oldDimensionTypeGetsHeightAndATagInfiniburn() {
        JsonObject o = one("data/m/dimension_type/d.json", "{\"logical_height\":128,\"infiniburn\":\"minecraft:infiniburn_overworld\"}", "data/m/dimension_type/d.json")
                .getAsJsonObject();
        assertEquals(0, o.get("min_y").getAsInt());
        assertEquals(256, o.get("height").getAsInt());
        assertEquals(128, o.get("logical_height").getAsInt());
        assertEquals("#minecraft:infiniburn_overworld", o.get("infiniburn").getAsString());
    }

    @Test
    void aDimensionsInlineTypeGetsTheSameFields() {
        JsonObject o = one("data/m/dimension/d.json", "{\"type\":{\"name\":\"m:d\",\"logical_height\":256,\"infiniburn\":\"minecraft:infiniburn_overworld\"},"
                + "\"generator\":{\"type\":\"minecraft:debug\"}}", "data/m/dimension/d.json").getAsJsonObject().getAsJsonObject("type");
        assertEquals(256, o.get("height").getAsInt());
        assertEquals("#minecraft:infiniburn_overworld", o.get("infiniburn").getAsString());
        assertEquals(0, o.get("monster_spawn_block_light_limit").getAsInt());
        assertTrue(o.has("monster_spawn_light_level"));
    }

    @Test
    void aDimensionsInlineTypeBecomesATypeFileOfTheDimensionsId() {
        Map<String, byte[]> m = new java.util.LinkedHashMap<>();
        m.put("data/m/dimension/d.json", ("{\"type\":{\"name\":\"m:d\",\"logical_height\":256,\"infiniburn\":\"minecraft:infiniburn_overworld\"},"
                + "\"generator\":{\"type\":\"minecraft:debug\"}}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = DataConverter1201.inlineDimensionTypes(m, stats);
        JsonObject dim = JsonParser.parseString(new String(out.get("data/m/dimension/d.json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("m:d", dim.get("type").getAsString());
        JsonObject type = JsonParser.parseString(new String(out.get("data/m/dimension_type/d.json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertFalse(type.has("name"));
        assertEquals(256, type.get("logical_height").getAsInt());
        assertEquals(1, stats.counts.get("dimension_type_inline_extracted"));
    }

    @Test
    void lenientJsonIsAccepted() {
        JsonElement r = one("data/m/recipes/l.json", "{\"type\":\"minecraft:smelting\", // comment\n \"ingredient\":{\"item\":\"a:b\"},\"result\":\"c:d\"}", "data/m/recipe/l.json");
        assertEquals("c:d", r.getAsJsonObject().getAsJsonObject("result").get("id").getAsString());
    }

    @Test
    void unparsableFilesAreKept() {
        byte[] junk = "{not json".getBytes(StandardCharsets.UTF_8);
        List<DataConverter1201.Out> outs = DataConverter1201.convert("data/m/recipes/j.json", junk, new DataConverter1201.Stats());
        assertEquals("data/m/recipe/j.json", outs.get(0).path());
    }

    @Test
    void itemModifiersMigrateLegacyFunctionIdsAndSetLoreMode() {
        JsonElement r = one("data/alienevo/item_modifiers/example.json", """
                [
                  {"function":"minecraft:set_nbt","tag":"{storedBasePrimaryScore:-1}"},
                  {"function":"minecraft:set_lore","lore":[{"text":"a"}]},
                  {"function":"minecraft:set_lore","replace":true,"lore":[{"text":"b"}]},
                  {"function":"minecraft:set_lore","replace":false,"lore":[{"text":"c"}]}
                ]
                """, "data/alienevo/item_modifier/example.json");
        String q = String.valueOf((char)34);
        assertTrue(r.toString().contains("minecraft:set_custom_data"), r.toString());
        assertTrue(r.toString().contains(q + "mode" + q + ":" + q + "append" + q), r.toString());
        assertTrue(r.toString().contains(q + "mode" + q + ":" + q + "replace_all" + q), r.toString());
        assertTrue(!r.toString().contains(q + "replace" + q + ":"), r.toString());
    }

    @Test
    void singleObjectItemModifierIsWrappedAsOneFunctionAndMigrated() {
        JsonElement r = one("data/alienevo/item_modifiers/prototype_omnitrix.json", """
                {"function":"minecraft:set_nbt","tag":"{storedBasePrimaryScore:-1}"}
                """, "data/alienevo/item_modifier/prototype_omnitrix.json");
        String quote = String.valueOf((char)34);
        assertTrue(r.isJsonArray(), r.toString());
        assertEquals(1, r.getAsJsonArray().size());
        assertTrue(r.toString().contains("minecraft:set_custom_data"), r.toString());
        assertTrue(r.toString().contains(quote + "function" + quote), r.toString());
    }

    @Test
    void palladiumAttributeIdsAreMigratedInPowerJson() {
        JsonElement r = one("data/alienevo/palladium/powers/example.json", """
                {"attribute":"forge:step_height_addition","other":{"attribute":"forge:entity_gravity"},
                 "swim":{"attribute":"forge:swim_speed"},"legacy":"minecraft:grass"}
                """, "data/alienevo/palladium/powers/example.json");
        same("""
                {"attribute":"legacyconnector:step_height_addition","other":{"attribute":"minecraft:generic.gravity"},
                 "swim":{"attribute":"neoforge:swim_speed"},"legacy":"minecraft:short_grass"}
                """, r);
    }

    @Test
    void forge1192ReachAttributeIdsAreMigrated() {
        JsonElement r = one("data/m/affixes/lengthy.json", """
                {"type":"m:attribute","attribute":"forge:reach_distance","other":{"attribute":"forge:attack_range"}}
                """, "data/m/affixes/lengthy.json");
        same("""
                {"type":"m:attribute","attribute":"minecraft:player.block_interaction_range","other":{"attribute":"minecraft:player.entity_interaction_range"}}
                """, r);
    }

    @Test
    void forgeAttributeIdsAsMapKeysAreMigrated() {
        JsonElement r = one("data/m/m/spell_properties/a.json", """
                {"attributes":{"forge:reach_distance":[{"amount":5.0,"operation":"addition"}],"m:own":[]}}
                """, "data/m/m/spell_properties/a.json");
        same("""
                {"attributes":{"minecraft:player.block_interaction_range":[{"amount":5.0,"operation":"addition"}],"m:own":[]}}
                """, r);
    }

    @Test
    void unwrapsSingleComponentArraysOnlyForPalladiumNameChangeAbilities() {
        JsonElement migrated = one("data/alienevo_aliens/palladium/powers/example.json", """
                {"abilities":{
                  "name_change":{"type":"palladium:name_change","name":[{"nbt":"KubeJSPersistentData.alienevo_34","entity":"@s"}]},
                  "ordinary":{"type":"palladium:command","name":[{"text":"leave array alone"}]},
                  "multi":{"type":"palladium:name_change","name":[{"text":"A"},{"text":"B"}]}
                }}
                """, "data/alienevo_aliens/palladium/powers/example.json");
        JsonObject abilities = migrated.getAsJsonObject().getAsJsonObject("abilities");
        assertTrue(abilities.getAsJsonObject("name_change").get("name").isJsonObject(), migrated.toString());
        assertTrue(abilities.getAsJsonObject("ordinary").get("name").isJsonArray(), migrated.toString());
        assertEquals(2, abilities.getAsJsonObject("multi").getAsJsonObject().get("name").getAsJsonArray().size());
    }

    @Test
    void translatesOldParticleCommandsEmbeddedInPowerJson() {
        JsonElement r = one("data/alienevo/palladium/powers/example.json", """
                {"commands":["particle block stone ~ ~ ~ 1 0.5 1 0 30 normal",
                             "execute at @s run particle minecraft:dust 0.7 1 18000000 2 ~ ~ ~ 1 1 1 0 10"]}
                """, "data/alienevo/palladium/powers/example.json");
        JsonArray commands = r.getAsJsonObject().getAsJsonArray("commands");
        String blockCommand = commands.get(0).getAsString();
        String dustCommand = commands.get(1).getAsString();
        String quote = String.valueOf((char)34);
        assertTrue(blockCommand.contains("minecraft:block{block_state:" + quote + "minecraft:stone" + quote + "}"), blockCommand);
        assertTrue(dustCommand.contains("minecraft:dust{color:[0.7,1.0,18000000.0],scale:2.0}"), dustCommand);
    }

    @Test
    void translatesLegacyEntityStatusEffectAndItemStackNbtInsidePowerCommands() {
        JsonElement r = one("data/alienevo_aliens/palladium/powers/example.json", """
                {"commands":[
                  "summon wolf ~ ~1 ~2 {ActiveEffects:[{Id:14,Amplifier:1,Duration:20000000,ShowParticles:0b}]}",
                  "summon piglin ~ ~1 ~2 {ArmorItems:[{},{},{},{id:oak_button,Count:1}]}"
                ]}
                """, "data/alienevo_aliens/palladium/powers/example.json");
        JsonArray commands = r.getAsJsonObject().getAsJsonArray("commands");
        String effectsCommand = commands.get(0).getAsString();
        String armorCommand = commands.get(1).getAsString();
        String quote = String.valueOf((char)34);
        assertTrue(effectsCommand.contains("active_effects:[{id:" + quote + "minecraft:invisibility" + quote
                + ",amplifier:1,duration:20000000,show_particles:0b}]"), effectsCommand);
        assertTrue(armorCommand.contains("ArmorItems:[{},{},{},{id:" + quote + "minecraft:oak_button" + quote
                + ",count:1}]"), armorCommand);
    }

    @Test
    void nestedBareIntProvidersBecomeFlat() {
        JsonElement converted = one("data/m/worldgen/configured_feature/tree.json", """
                {"config":{"radius":{"type":"uniform","value":{"min_inclusive":0,"max_inclusive":3}},
                            "branch_count":{"type":"minecraft:uniform","value":{"min_inclusive":1,"max_inclusive":3}}}}
                """, "data/m/worldgen/configured_feature/tree.json");
        JsonObject config = converted.getAsJsonObject().getAsJsonObject("config");
        same("{\"type\":\"uniform\",\"min_inclusive\":0,\"max_inclusive\":3}", config.get("radius"));
        same("{\"type\":\"minecraft:uniform\",\"min_inclusive\":1,\"max_inclusive\":3}", config.get("branch_count"));
    }

    @Test
    void spawnEntriesWithoutMobsAreLeftOutAndZeroMinimumsBecomeOne() {
        JsonElement converted = one("data/m/worldgen/structure/monument.json", """
                {"type":"minecraft:jigsaw","spawn_overrides":{"monster":{"bounding_box":"piece","spawns":[
                  {"type":"minecraft:guardian","weight":1,"minCount":0,"maxCount":0},
                  {"type":"minecraft:drowned","weight":20,"minCount":0,"maxCount":3},
                  {"type":"minecraft:zombie","weight":1,"minCount":0,"maxCount":1},
                  {"type":"minecraft:husk","weight":5,"minCount":2,"maxCount":4}]}}}
                """, "data/m/worldgen/structure/monument.json");
        JsonArray spawns = converted.getAsJsonObject().getAsJsonObject("spawn_overrides").getAsJsonObject("monster").getAsJsonArray("spawns");
        // min 0 -> 1: weight times max / (max + 1), rounded, at least 1 (20 * 3/4 = 15; 1 * 1/2 = 0.5 -> 1); an entry with min >= 1 is unchanged
        same("[{\"type\":\"minecraft:drowned\",\"weight\":15,\"minCount\":1,\"maxCount\":3},"
                + "{\"type\":\"minecraft:zombie\",\"weight\":1,\"minCount\":1,\"maxCount\":1},"
                + "{\"type\":\"minecraft:husk\",\"weight\":5,\"minCount\":2,\"maxCount\":4}]", spawns);
    }

    /** Alex's Caves: moved to the monster list no cap counted the mobs, whose type says cave_creature (issue 519). */
    @Test
    void aBiomesListOfAModsOwnMobCategoryStaysUnderThatCategory() {
        String spawners = "{\"monster\":[],\"m:cave_creature\":[{\"type\":\"m:a\",\"maxCount\":5,\"minCount\":3,\"weight\":6}],\"end_creature\":[]}";
        same(spawners, one("data/m/worldgen/biome/caves.json", "{\"has_precipitation\":false,\"temperature\":0.5,\"downfall\":0.5,\"effects\":{},\"spawners\":" + spawners
                + ",\"spawn_costs\":{},\"carvers\":{},\"features\":[]}", "data/m/worldgen/biome/caves.json").getAsJsonObject().get("spawners"));
    }

    private static JsonElement convertedSpawners(String spawners) {
        return one("data/m/forge/biome_modifier/spawns.json", "{\"type\":\"forge:add_spawns\",\"biomes\":\"#m:has\",\"spawners\":" + spawners + "}",
                "data/m/neoforge/biome_modifier/spawns.json").getAsJsonObject().get("spawners");
    }

    @Test
    void aBiomeModifiersSingleSpawnEntryWithAZeroMinimumIsConverted() {
        same("{\"type\":\"m:ocean\",\"weight\":8,\"minCount\":1,\"maxCount\":4}",
                convertedSpawners("{\"type\":\"m:ocean\",\"weight\":10,\"minCount\":0,\"maxCount\":4}"));
    }

    @Test
    void aBiomeModifiersListOfSpawnEntriesIsConverted() {
        same("[{\"type\":\"m:b\",\"weight\":1,\"minCount\":1,\"maxCount\":1},{\"type\":\"m:c\",\"weight\":5,\"minCount\":2,\"maxCount\":4}]",
                convertedSpawners("[{\"type\":\"m:a\",\"weight\":3,\"minCount\":0,\"maxCount\":0},{\"type\":\"m:b\",\"weight\":2,\"minCount\":0,\"maxCount\":1},"
                        + "{\"type\":\"m:c\",\"weight\":5,\"minCount\":2,\"maxCount\":4}]"));
    }

    @Test
    void aBiomeModifiersSingleEntryWithoutMobsAddsNothing() {
        same("[]", convertedSpawners("{\"type\":\"m:ocean\",\"weight\":2,\"minCount\":0,\"maxCount\":0}"));
    }

    @Test
    void worldgenForgeConditionsMoveToNeoForgeAndMergeWithoutLoss() {
        JsonElement migrated = one("data/palladium/worldgen/structure/example.json", """
                {
                  "type":"minecraft:jigsaw",
                  "forge:conditions":[{"type":"palladium:feature_flag_enabled","feature_flag":"example/legacy"}],
                  "neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"example"}]
                }
                """, "data/palladium/worldgen/structure/example.json");

        // a mod's own type behind another condition: both in the condition that reads them in order
        JsonArray outer = migrated.getAsJsonObject().getAsJsonArray("neoforge:conditions");
        assertEquals(1, outer.size());
        assertEquals("legacyconnector:in_order", outer.get(0).getAsJsonObject().get("type").getAsString());
        JsonArray conditions = outer.get(0).getAsJsonObject().getAsJsonArray("conditions");
        assertEquals(2, conditions.size());
        assertEquals("neoforge:mod_loaded", conditions.get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("palladium:feature_flag_enabled", conditions.get(1).getAsJsonObject().get("type").getAsString());
        assertTrue(!migrated.getAsJsonObject().has("forge:conditions"), migrated.toString());
    }

    @Test
    void worldgenForgeConditionsMoveWhenNoModernKeyExists() {
        JsonElement migrated = one("data/palladium/worldgen/structure/example.json", """
                {
                  "type":"minecraft:jigsaw",
                  "forge:conditions":[{"type":"palladium:feature_flag_enabled","feature_flag":"example"}]
                }
                """, "data/palladium/worldgen/structure/example.json");

        assertTrue(migrated.getAsJsonObject().has("neoforge:conditions"), migrated.toString());
        assertTrue(!migrated.getAsJsonObject().has("forge:conditions"), migrated.toString());
    }

    @Test
    void templatePoolForgeConditionsMoveToNeoForge() {
        JsonElement migrated = one("data/palladium/worldgen/template_pool/example.json", """
                {
                  "name":"palladium:example",
                  "fallback":"minecraft:empty",
                  "elements":[],
                  "forge:conditions":[{"type":"palladium:feature_flag_enabled","feature_flag":"example"}]
                }
                """, "data/palladium/worldgen/template_pool/example.json");

        assertTrue(migrated.getAsJsonObject().has("neoforge:conditions"), migrated.toString());
        assertTrue(!migrated.getAsJsonObject().has("forge:conditions"), migrated.toString());
    }

    @Test
    void packMcmeta() {
        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("pack.mcmeta", "{\"pack\":{\"description\":\"d\",\"pack_format\":15,\"forge:data_pack_format\":12}}".getBytes(StandardCharsets.UTF_8));
        in.put("data/m/recipes/a.json", "{}".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = DataConverter1201.convertAll(in, new DataConverter1201.Stats());
        String s = new String(out.get("pack.mcmeta"), StandardCharsets.UTF_8);
        assertTrue(s.contains("\"pack_format\":48") && s.contains("supported_formats") && !s.contains("forge:"), s);
        assertTrue(out.containsKey("data/m/recipe/a.json"));
    }

    // ---- Create 0.5 recipe JSON to Create 6 (CreateRecipes1201) --------------------------------------------------------------------

    @Test
    void createProcessingRecipeUsesCreateSixKeys() {
        JsonElement r = one("data/m/recipes/mix.json", """
                {"type":"create:mixing","heatRequirement":"heated","processingTime":100,
                 "ingredients":[{"item":"minecraft:sugar"},{"fluid":"minecraft:water","amount":250},{"fluidTag":"forge:milk","amount":100}],
                 "results":[{"item":"m:out","count":2,"chance":0.5},{"fluid":"minecraft:lava","amount":50}]}""", "data/m/recipe/mix.json");
        JsonObject o = r.getAsJsonObject();
        same("\"heated\"", o.get("heat_requirement"));
        same("100", o.get("processing_time"));
        same("{\"type\":\"neoforge:single\",\"amount\":250,\"fluid\":\"minecraft:water\"}", o.getAsJsonArray("ingredients").get(1));
        same("{\"type\":\"neoforge:tag\",\"amount\":100,\"tag\":\"c:milk\"}", o.getAsJsonArray("ingredients").get(2));
        same("{\"id\":\"m:out\",\"count\":2,\"chance\":0.5}", o.getAsJsonArray("results").get(0));
        same("{\"id\":\"minecraft:lava\",\"amount\":50}", o.getAsJsonArray("results").get(1));
    }

    @Test
    void theDataOfACreateRecipesFluidIsKept() {
        JsonObject o = one("data/m/recipes/brew.json", """
                {"type":"create:mixing",
                 "ingredients":[{"fluid":"create:potion","nbt":{"Bottle":"SPLASH","Potion":"minecraft:swiftness"},"amount":250},
                                {"fluid":"m:goo","nbt":"{level:3}","amount":10},{"fluid":"minecraft:water","nbt":{},"amount":5}],
                 "results":[{"fluid":"create:potion","amount":50,"nbt":{"Bottle":"REGULAR","Potion":"minecraft:healing"}},{"fluid":"m:goo","amount":7,"nbt":{"level":4}}]}""",
                "data/m/recipe/brew.json").getAsJsonObject();
        var in = o.getAsJsonArray("ingredients");
        same("{\"type\":\"legacyconnector:old_fluid_data\",\"amount\":250,\"fluids\":\"create:potion\",\"components\":{\"minecraft:potion_contents\":{\"potion\":\"minecraft:swiftness\"},\"create:potion_fluid_bottle_type\":\"splash\"}}", in.get(0));
        same("{\"type\":\"legacyconnector:old_fluid_data\",\"amount\":10,\"fluids\":\"m:goo\",\"components\":{\"minecraft:custom_data\":\"{level:3}\"}}", in.get(1));
        same("{\"type\":\"neoforge:single\",\"amount\":5,\"fluid\":\"minecraft:water\"}", in.get(2));
        var out = o.getAsJsonArray("results");
        same("{\"id\":\"create:potion\",\"amount\":50,\"components\":{\"minecraft:potion_contents\":{\"potion\":\"minecraft:healing\"},\"create:potion_fluid_bottle_type\":\"regular\"}}", out.get(0));
        same("{\"id\":\"m:goo\",\"amount\":7,\"components\":{\"minecraft:custom_data\":\"{level:4}\"}}", out.get(1));
    }

    @Test
    void createMechanicalCraftingAcceptsMirroredAndHasAnIdResult() {
        JsonObject o = one("data/m/recipes/mc.json", """
                {"type":"create:mechanical_crafting","pattern":["A","B"],"key":{"A":{"item":"minecraft:stick"},"B":{"item":"m:x"}},"result":{"item":"m:match","count":4}}""", "data/m/recipe/mc.json").getAsJsonObject();
        assertTrue(o.get("accept_mirrored").getAsBoolean());
        same("{\"id\":\"m:match\",\"count\":4}", o.get("result"));
    }

    // ---- the original of a reshaped recipe of a mod's type, for a hosted legacy serializer (DataConverter1201.ORIGINAL_KEY) ------------

    @Test
    void reshapedModRecipeKeepsItsOriginalForAHostedSerializer() {
        JsonObject o = one("data/m/recipes/cut.json", """
                {"type":"create:cutting","conditions":[{"type":"forge:mod_loaded","modid":"m"}],"ingredients":[{"tag":"forge:ingots/iron"}],
                 "processingTime":50,"results":[{"item":"m:out"}]}""", "data/m/recipe/cut.json").getAsJsonObject();
        same("{\"id\":\"m:out\"}", o.getAsJsonArray("results").get(0));
        JsonObject original = o.getAsJsonObject(DataConverter1201.ORIGINAL_KEY);
        // the hosted mod's own shape, with the same value mappings (tags) and without the conditions the recipe itself carries
        same("""
                {"type":"create:cutting","ingredients":[{"tag":"c:ingots/iron"}],"processingTime":50,"results":[{"item":"m:out"}]}""", original);
        assertTrue(o.has("neoforge:conditions"));
    }

    @Test
    void sequencedAssemblyAndModShapedWrapperKeepTheirOriginal() {
        JsonObject seq = one("data/m/recipes/seq.json", """
                {"type":"create:sequenced_assembly","ingredient":{"item":"m:a"},"transitionalItem":{"item":"m:t"},"loops":1,
                 "results":[{"item":"m:b"}],"sequence":[{"type":"create:pressing","ingredients":[{"item":"m:t"}],"results":[{"item":"m:t"}]}]}""",
                "data/m/recipe/seq.json").getAsJsonObject();
        assertTrue(seq.has("transitional_item"));
        same("{\"item\":\"m:t\"}", seq.getAsJsonObject(DataConverter1201.ORIGINAL_KEY).get("transitionalItem"));
        JsonObject shaped = one("data/m/recipes/s.json", """
                {"type":"m:special_shaped","pattern":["A"],"key":{"A":{"item":"m:a"}},"result":{"item":"m:b","count":2}}""", "data/m/recipe/s.json").getAsJsonObject();
        same("{\"id\":\"m:b\",\"count\":2}", shaped.get("result"));
        same("{\"item\":\"m:b\",\"count\":2}", shaped.getAsJsonObject(DataConverter1201.ORIGINAL_KEY).get("result"));
    }

    @Test
    void modSingleItemRecipeGetsTheStonecuttingResult() {
        JsonObject o = one("data/m/recipes/w.json", """
                {"type":"m:woodcutting","ingredient":{"tag":"minecraft:oak_logs"},"result":"minecraft:oak_stairs","count":2}""", "data/m/recipe/w.json").getAsJsonObject();
        same("{\"id\":\"minecraft:oak_stairs\",\"count\":2}", o.get("result"));
        assertFalse(o.has("count"));
        same("\"minecraft:oak_stairs\"", o.getAsJsonObject(DataConverter1201.ORIGINAL_KEY).get("result"));
    }

    @Test
    void vanillaAndUnchangedModRecipesKeepNoOriginal() {
        JsonObject vanilla = one("data/m/recipes/v.json", """
                {"type":"minecraft:crafting_shaped","pattern":["A"],"key":{"A":{"item":"m:a"}},"result":{"item":"m:b"}}""", "data/m/recipe/v.json").getAsJsonObject();
        assertFalse(vanilla.has(DataConverter1201.ORIGINAL_KEY));
        JsonObject own = one("data/m/recipes/o.json", """
                {"type":"m:own","input":"m:a","output":"m:b","time":20}""", "data/m/recipe/o.json").getAsJsonObject();
        assertFalse(own.has(DataConverter1201.ORIGINAL_KEY));
    }

    // ---- structured item NBT to data components (ItemComponents1201), entity targets, convention tags --------------------------------

    @Test
    void recipeResultNbtBecomesEveryComponentMinecraftOwns() {
        JsonElement r = one("data/m/recipes/x.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:stick"}],
                 "result":{"item":"minecraft:diamond_sword","count":1,"nbt":"{Damage:5,RepairCost:2,Unbreakable:1b,CustomModelData:7,HideFlags:3,display:{Name:'{\\"text\\":\\"Blade\\"}',Lore:['{\\"text\\":\\"a\\"}','plain'],color:255},Enchantments:[{id:\\"minecraft:sharpness\\",lvl:3s}],mymod:{level:4b}}"}}""",
                "data/m/recipe/x.json");
        JsonObject comps = r.getAsJsonObject().getAsJsonObject("result").getAsJsonObject("components");
        assertEquals(5, comps.get("minecraft:damage").getAsInt());
        assertEquals(2, comps.get("minecraft:repair_cost").getAsInt());
        assertEquals(7, comps.get("minecraft:custom_model_data").getAsInt());
        // HideFlags 3: enchantments (1) and attribute modifiers (2) hidden; there are no attribute modifiers to hide
        same("{\"levels\":{\"minecraft:sharpness\":3},\"show_in_tooltip\":false}", comps.get("minecraft:enchantments"));
        // the flat component codec of 1.21.1: strings holding the component's JSON
        same("\"{\\\"text\\\":\\\"Blade\\\"}\"", comps.get("minecraft:custom_name"));
        same("[\"{\\\"text\\\":\\\"a\\\"}\",\"\\\"plain\\\"\"]", comps.get("minecraft:lore"));
        same("{\"rgb\":255}", comps.get("minecraft:dyed_color"));
        same("{}", comps.get("minecraft:unbreakable"));
        assertEquals("{mymod:{level:4b}}", comps.get("minecraft:custom_data").getAsString());
    }

    @Test
    void attributeModifiersBannerPatternsStoredEnchantmentsAndHiddenFlags() {
        JsonElement r = one("data/m/recipes/y.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:stick"}],
                 "result":{"item":"minecraft:white_banner","nbt":"{BlockEntityTag:{Patterns:[{Pattern:\\"bs\\",Color:14}]},HideFlags:32,AttributeModifiers:[{AttributeName:\\"generic.attackDamage\\",Name:\\"n\\",Amount:2.5d,Operation:0,UUID:[I;1,2,3,4],Slot:\\"mainhand\\"}]}"}}""",
                "data/m/recipe/y.json");
        JsonObject comps = r.getAsJsonObject().getAsJsonObject("result").getAsJsonObject("components");
        same("[{\"color\":\"red\",\"pattern\":\"minecraft:stripe_bottom\"}]", comps.get("minecraft:banner_patterns"));
        same("{}", comps.get("minecraft:hide_additional_tooltip"));
        JsonObject modifier = comps.getAsJsonArray("minecraft:attribute_modifiers").get(0).getAsJsonObject();
        assertEquals("minecraft:generic.attack_damage", modifier.get("type").getAsString());
        assertEquals("add_value", modifier.get("operation").getAsString());
        assertEquals("mainhand", modifier.get("slot").getAsString());
        assertEquals(2.5, modifier.get("amount").getAsDouble());
        assertEquals("legacy:00000001-0000-0002-0000-000300000004", modifier.get("id").getAsString());

        JsonElement book = one("data/m/recipes/z.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:stick"}],
                 "result":{"item":"minecraft:enchanted_book","nbt":"{StoredEnchantments:[{id:\\"minecraft:mending\\",lvl:1s}]}"}}""", "data/m/recipe/z.json");
        same("{\"minecraft:stored_enchantments\":{\"levels\":{\"minecraft:mending\":1}}}",
                book.getAsJsonObject().getAsJsonObject("result").get("components"));
    }

    @Test
    void nbtThatCannotBeCarriedOverStaysInTheCustomData() {
        // Trim has no exact form here, a bad Name type is refused: both stay readable in custom_data instead of vanishing
        JsonElement r = one("data/m/recipes/w.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:stick"}],
                 "result":{"item":"minecraft:iron_chestplate","nbt":"{Trim:{material:\\"minecraft:gold\\"},Damage:2}"}}""", "data/m/recipe/w.json");
        JsonObject comps = r.getAsJsonObject().getAsJsonObject("result").getAsJsonObject("components");
        assertEquals(2, comps.get("minecraft:damage").getAsInt());
        assertEquals("{Trim:{material:\"minecraft:gold\"}}", comps.get("minecraft:custom_data").getAsString());
    }

    @Test
    void aStrictNbtIngredientKeepsItsWholeTag() {
        JsonElement r = one("data/m/recipes/i.json", """
                {"type":"minecraft:crafting_shapeless","ingredients":[
                  {"type":"forge:nbt","item":"minecraft:potion","nbt":"{Potion:\\"minecraft:healing\\"}"},
                  {"type":"forge:strict_nbt","item":"m:x","nbt":"{Damage:3,extra:1}"},
                  {"type":"forge:nbt","item":"m:x"}],
                 "result":{"item":"minecraft:stick"}}""", "data/m/recipe/i.json");
        JsonArray ing = r.getAsJsonObject().getAsJsonArray("ingredients");
        // compared as a whole in the game: more in the stack's tag is another tag
        same("{\"type\":\"neoforge:nbt\",\"item\":\"minecraft:potion\",\"nbt\":\"{Potion:\\\"minecraft:healing\\\"}\"}", ing.get(0));
        // no tag asks for a stack without one, not for any
        same("{\"type\":\"neoforge:nbt\",\"item\":\"m:x\"}", ing.get(2));
        same("{\"type\":\"neoforge:components\",\"items\":\"m:x\",\"components\":{\"minecraft:damage\":3,\"minecraft:custom_data\":\"{extra:1}\"},\"strict\":true}", ing.get(1));
    }

    @Test
    void anNbtIngredientWithKeysOfAModIsNotCutDownToItsItem() {
        String mine = "{\"type\":\"forge:partial_nbt\",\"item\":\"m:x\",\"nbt\":\"{energy:{type:1}}\"}", object = "{\"type\":\"forge:partial_nbt\",\"items\":[\"m:x\",\"m:y\"],\"nbt\":{\"energy\":1}}",
                strict = "{\"type\":\"forge:nbt\",\"item\":\"m:x\",\"nbt\":\"{energy:1}\"}";
        JsonArray ing = one("data/m/recipes/j.json", "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[" + mine + "," + object + "," + strict
                + ",{\"type\":\"forge:partial_nbt\",\"item\":\"m:x\",\"nbt\":\"{Damage:3}\"},{\"type\":\"forge:partial_nbt\",\"item\":\"m:x\",\"nbt\":\"{Damage:0}\"},{\"type\":\"forge:partial_nbt\",\"item\":\"m:x\"}],\"result\":{\"item\":\"minecraft:stick\"}}", "data/m/recipe/j.json")
                .getAsJsonObject().getAsJsonArray("ingredients");
        // the types under the name the mapping of Forge's ids gives them; the layer registers both
        same(mine.replace("forge:", "neoforge:"), ing.get(0));
        same(object.replace("forge:", "neoforge:"), ing.get(1));
        same(strict.replace("forge:", "neoforge:"), ing.get(2));
        same("{\"type\":\"neoforge:components\",\"items\":\"m:x\",\"components\":{\"minecraft:damage\":3},\"strict\":false}", ing.get(3));
        // an undamaged tool, not any
        same("{\"type\":\"neoforge:partial_nbt\",\"item\":\"m:x\",\"nbt\":\"{Damage:0}\"}", ing.get(4));
        assertTrue(!ing.get(5).toString().contains("nbt"), ing.get(5).toString());
    }

    @Test
    void setNbtSplitsIntoComponentsAndCustomDataByTheItemInScope() {
        JsonElement r = one("data/m/loot_tables/blocks/b.json", """
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:diamond_pickaxe",
                  "functions":[{"function":"minecraft:set_nbt","tag":"{Damage:7,Enchantments:[{id:\\"minecraft:efficiency\\",lvl:2s}],Owner:\\"x\\"}"}]}]}]}""",
                "data/m/loot_table/blocks/b.json");
        JsonArray fns = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions");
        assertEquals(2, fns.size(), fns.toString());
        assertEquals("minecraft:set_components", fns.get(0).getAsJsonObject().get("function").getAsString());
        same("{\"minecraft:damage\":7,\"minecraft:enchantments\":{\"levels\":{\"minecraft:efficiency\":2}}}", fns.get(0).getAsJsonObject().get("components"));
        assertEquals("minecraft:set_custom_data", fns.get(1).getAsJsonObject().get("function").getAsString());
        assertEquals("{Owner:\"x\"}", fns.get(1).getAsJsonObject().get("tag").getAsString());
    }

    @Test
    void setNbtWithConditionsKeepsOneFunctionAndAPotionOnAnUnknownItemStaysCustomData() {
        JsonElement r = one("data/m/loot_tables/blocks/c.json", """
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:thing",
                  "functions":[{"function":"minecraft:set_nbt","tag":"{display:{Name:'\\"X\\"'},mod:1}","conditions":[{"condition":"minecraft:survives_explosion"}]},
                               {"function":"minecraft:set_nbt","tag":"{Potion:\\"minecraft:water\\",mod:2}"}]}]}]}""", "data/m/loot_table/blocks/c.json");
        JsonArray fns = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions");
        assertEquals(2, fns.size(), fns.toString());
        JsonObject first = fns.get(0).getAsJsonObject();
        assertEquals("minecraft:set_components", first.get("function").getAsString());
        assertEquals("{mod:1}", first.getAsJsonObject("components").get("minecraft:custom_data").getAsString());
        assertEquals("minecraft:survives_explosion", first.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString());
        // m:thing is not Minecraft's: Potion is the mod's own key there
        assertEquals("minecraft:set_custom_data", fns.get(1).getAsJsonObject().get("function").getAsString());
    }

    @Test
    void itemModifierSetNbtIsSplitInsideTheFunctionList() {
        JsonElement r = one("data/m/item_modifiers/s.json", """
                [{"function":"minecraft:set_nbt","tag":"{CustomModelData:3,k:1}"},{"function":"minecraft:set_count","count":2}]""", "data/m/item_modifier/s.json");
        JsonArray a = r.getAsJsonArray();
        assertEquals(3, a.size(), a.toString());
        assertEquals("minecraft:set_components", a.get(0).getAsJsonObject().get("function").getAsString());
        assertEquals(3, a.get(0).getAsJsonObject().getAsJsonObject("components").get("minecraft:custom_model_data").getAsInt());
        assertEquals("minecraft:set_custom_data", a.get(1).getAsJsonObject().get("function").getAsString());
        assertEquals("minecraft:set_count", a.get(2).getAsJsonObject().get("function").getAsString());
    }

    @Test
    void advancementIconKeepsItsModelNumberAndCustomData() {
        JsonElement r = one("data/m/advancements/i.json", """
                {"display":{"icon":{"item":"m:x","nbt":"{CustomModelData:2,Foo:1}"},"title":"t"},"criteria":{}}""", "data/m/advancement/i.json");
        JsonObject icon = r.getAsJsonObject().getAsJsonObject("display").getAsJsonObject("icon");
        assertEquals("m:x", icon.get("id").getAsString());
        assertEquals(2, icon.getAsJsonObject("components").get("minecraft:custom_model_data").getAsInt());
        assertEquals("{Foo:1}", icon.getAsJsonObject("components").get("minecraft:custom_data").getAsString());
    }

    @Test
    void itemPredicateNbtOfPotionEnchantmentsAndDamageBecomesSubPredicates() {
        JsonElement r = one("data/m/advancements/p.json", """
                {"criteria":{"c":{"trigger":"minecraft:inventory_changed","conditions":{"items":[
                  {"items":["minecraft:potion"],"nbt":"{Potion:\\"minecraft:healing\\"}"},
                  {"items":["minecraft:diamond_sword"],"nbt":"{Damage:0,Enchantments:[{id:\\"minecraft:sharpness\\",lvl:5s}],mod:1}"},
                  {"items":["minecraft:stick"],"nbt":"{display:{Name:'\\"X\\"'}}"}]}}}}""", "data/m/advancement/p.json");
        JsonArray items = r.getAsJsonObject().getAsJsonObject("criteria").getAsJsonObject("c").getAsJsonObject("conditions").getAsJsonArray("items");
        same("{\"items\":[\"minecraft:potion\"],\"predicates\":{\"minecraft:potion_contents\":\"minecraft:healing\"}}", items.get(0));
        same("{\"items\":[\"minecraft:diamond_sword\"],\"predicates\":{\"minecraft:enchantments\":[{\"enchantments\":\"minecraft:sharpness\",\"levels\":{\"min\":5,\"max\":5}}],\"minecraft:custom_data\":\"{mod:1}\"}}", items.get(1));
        // a name has no sub-predicate and is no custom data: the layer compares the old tag, as 1.20.1 did
        assertEquals("{display:{Name:\"\\\"X\\\"\"}}", items.get(2).getAsJsonObject().getAsJsonObject("predicates").get("legacyconnector:old_tag").getAsString());
    }

    private static JsonArray lootFunctions(String functions) {
        return one("data/m/loot_tables/blocks/o.json", "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:alternatives\",\"children\":[{\"type\":\"minecraft:item\",\"name\":\"m:b\",\"functions\":"
                + functions + "}]}]}]}", "data/m/loot_table/blocks/o.json").getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0)
                .getAsJsonObject().getAsJsonArray("children").get(0).getAsJsonObject().getAsJsonArray("functions");
    }

    /** RFTools Power, Iron Furnaces, Botania: the contents of a machine go into the dropped stack's BlockEntityTag. */
    @Test
    void copyNbtInsideAlternativesKeepsItsOperationsAndWritesTheOldTag() {
        String ops = "\"ops\":[{\"source\":\"Items\",\"target\":\"BlockEntityTag.Items\",\"op\":\"replace\"},{\"source\":\"Log\",\"target\":\"Log\",\"op\":\"append\"},"
                + "{\"source\":\"Info\",\"target\":\"{}\",\"op\":\"merge\"}]";
        same("[{\"function\":\"legacyconnector:copy_nbt\",\"source\":\"block_entity\"," + ops + "},{\"function\":\"legacyconnector:copy_nbt\",\"source\":\"attacker\"," + ops + "}]",
                lootFunctions("[{\"function\":\"copy_nbt\",\"source\":\"block_entity\"," + ops + "},{\"function\":\"minecraft:copy_nbt\",\"source\":\"killer\"," + ops + "}]"));
    }

    @Test
    void setNbtWithAPlacedBlocksDataIsLeftForTheOldTag() {
        String set = "[{\"function\":\"minecraft:set_nbt\",\"tag\":\"{BlockEntityTag:{EntityID:\\\"m:bane\\\"},display:{Name:'\\\"X\\\"'},own:1}\",\"conditions\":[{\"condition\":\"minecraft:killed_by_player\"}]}]";
        same(set.replace("minecraft:set_nbt", "legacyconnector:set_nbt"), lootFunctions(set));
        same("[{\"function\":\"minecraft:set_custom_data\",\"tag\":\"{own:1}\"}]", lootFunctions("[{\"function\":\"minecraft:set_nbt\",\"tag\":\"{own:1}\"}]"));
    }

    @Test
    void recipeResultWithAPlacedBlocksDataIsMarkedForTheRuntime() {
        JsonObject result = one("data/m/recipes/t.json", "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"m:a\"}],"
                + "\"result\":{\"item\":\"m:trampoline\",\"nbt\":\"{BlockEntityTag:{Color:15}}\"}}", "data/m/recipe/t.json").getAsJsonObject().getAsJsonObject("result");
        assertEquals("{BlockEntityTag:{Color:15},\"legacyconnector:old_tag\":1b}", result.getAsJsonObject("components").get("minecraft:custom_data").getAsString());
    }

    @Test
    void itemPredicateOnAPlacedBlocksDataComparesTheOldTag() {
        JsonElement r = one("data/m/advancements/t.json", "{\"criteria\":{\"c\":{\"trigger\":\"minecraft:inventory_changed\",\"conditions\":{\"items\":["
                + "{\"item\":\"m:trophy\",\"nbt\":\"{BlockEntityTag:{EntityID:\\\"m:bane\\\"}}\"},{\"item\":\"m:own\",\"nbt\":\"{own:1}\"}]}}}}", "data/m/advancement/t.json");
        JsonArray items = r.getAsJsonObject().getAsJsonObject("criteria").getAsJsonObject("c").getAsJsonObject("conditions").getAsJsonArray("items");
        assertEquals("{BlockEntityTag:{EntityID:\"m:bane\"}}", items.get(0).getAsJsonObject().getAsJsonObject("predicates").get("legacyconnector:old_tag").getAsString());
        assertTrue(items.get(1).getAsJsonObject().getAsJsonObject("predicates").has("minecraft:custom_data"));
    }

    @Test
    void killerTargetsAreRenamedInLootConditionsFunctionsAndPredicates() {
        JsonElement r = one("data/m/loot_tables/entities/e.json", """
                {"type":"minecraft:entity","pools":[{"rolls":1,"conditions":[{"condition":"minecraft:entity_properties","entity":"killer","predicate":{}},
                  {"condition":"minecraft:entity_properties","entity":"direct_killer","predicate":{}},{"condition":"minecraft:entity_properties","entity":"killer_player","predicate":{}},
                  {"condition":"minecraft:entity_scores","entity":"this","scores":{}}],
                  "entries":[{"type":"minecraft:item","name":"minecraft:bone","functions":[{"function":"minecraft:set_name","entity":"killer","name":"x"}]}]}]}""",
                "data/m/loot_table/entities/e.json");
        JsonObject pool = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject();
        assertEquals("attacker", pool.getAsJsonArray("conditions").get(0).getAsJsonObject().get("entity").getAsString());
        assertEquals("direct_attacker", pool.getAsJsonArray("conditions").get(1).getAsJsonObject().get("entity").getAsString());
        assertEquals("attacking_player", pool.getAsJsonArray("conditions").get(2).getAsJsonObject().get("entity").getAsString());
        assertEquals("this", pool.getAsJsonArray("conditions").get(3).getAsJsonObject().get("entity").getAsString());
        assertEquals("attacker", pool.getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions").get(0).getAsJsonObject().get("entity").getAsString());

        JsonElement predicate = one("data/m/predicates/k.json", "{\"condition\":\"minecraft:entity_properties\",\"entity\":\"killer_player\",\"predicate\":{}}", "data/m/predicate/k.json");
        assertEquals("attacking_player", predicate.getAsJsonObject().get("entity").getAsString());
    }

    @Test
    void conventionTagPairsComeFromNeoForgesOwnTagDefinitions() {
        assertEquals("c:bricks/normal", DataConverter1201.mapTag("forge:ingots/brick"));
        assertEquals("#c:bricks/nether", DataConverter1201.mapTag("#forge:ingots/nether_brick"));
        assertEquals("c:glass_blocks/cheap", DataConverter1201.mapTag("forge:glass_silica"));
        assertEquals("c:glass_blocks/colorless", DataConverter1201.mapTag("forge:glass_colorless"));
        assertEquals("c:sandstone/blocks", DataConverter1201.mapTag("forge:sandstone"));
        assertEquals("c:relocation_not_supported", DataConverter1201.mapTag("forge:immovable"));
        assertEquals("c:tools/brush", DataConverter1201.mapTag("forge:tools/brushes"));
        assertEquals("c:is_dense_vegetation/overworld", DataConverter1201.mapTag("forge:is_dense/overworld"));
        assertEquals("c:is_aquatic", DataConverter1201.mapTag("forge:is_water"));
        // the segment rules still apply to the rest, and the pairs agree with them where both know a tag
        assertEquals("c:stones", DataConverter1201.mapTag("forge:stone"));
        assertEquals("c:cobblestones/mossy", DataConverter1201.mapTag("forge:cobblestone/mossy"));
        assertEquals("c:ingots/iron", DataConverter1201.mapTag("forge:ingots/iron"));
        assertEquals("data/c/tags/item/bricks/normal.json", DataConverter1201.mapPath("data/forge/tags/items/ingots/brick.json"));
        assertEquals("data/c/tags/worldgen/biome/is_dense_vegetation.json", DataConverter1201.mapPath("data/forge/tags/worldgen/biome/is_dense.json"));
        assertEquals("data/c/tags/worldgen/biome/is_cold.json", DataConverter1201.mapPath("data/forge/tags/worldgen/biome/is_cold.json"));
    }

    /** The whole paths a script's template tag under a category may name ({@code `#forge:ingots/${m}`}): only those the category rule does not give. */
    @Test
    void wholePathsUnderACategoryAreTheOnesItsRuleDoesNotGive() {
        Map<String, String> ingots = DataConverter1201.tagPathsUnder("ingots/");
        assertEquals("bricks/normal", ingots.get("ingots/brick"));
        assertEquals("bricks/nether", ingots.get("ingots/nether_brick"));
        assertEquals(2, ingots.size(), ingots.toString());
        assertTrue(DataConverter1201.tagPathsUnder("ores/").isEmpty());
        // the segment rule gives cobblestone/mossy -> cobblestones/mossy: not listed
        assertFalse(DataConverter1201.tagPathsUnder("cobblestone/").containsKey("cobblestone/mossy"));
    }

    @Test
    void everyPairTargetIsAConventionTagNeoForgeShips() throws Exception {
        java.util.Set<String> known = new java.util.HashSet<>();
        try (var in = DataConverter1201Test.class.getResourceAsStream("/legacyconnector/forward/1.20.1/c-tags.txt")) {
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) if (!l.isBlank()) known.add(l.trim());
        }
        int rows = 0;
        try (var in = DataConverter1201Test.class.getResourceAsStream("/legacyconnector/forward/1.20.1/forge-c-tag-pairs.tsv")) {
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] a = l.split("\t");
                assertEquals(2, a.length, l);
                rows++;
                boolean found = false;
                for (String registry : List.of("item", "block", "fluid", "worldgen/biome")) found |= known.contains(registry + "/" + a[1]);
                assertTrue(found, "no c: tag " + a[1]);
            }
        }
        assertTrue(rows >= 40, "rows: " + rows);
    }

    @Test
    void camelCaseAndHorseAttributeIdsAreMigrated() {
        JsonElement r = one("data/m/loot_tables/blocks/a.json", """
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:stick","functions":[
                  {"function":"minecraft:set_attributes","modifiers":[{"attribute":"generic.maxHealth","amount":1,"operation":"addition","name":"a","slot":"mainhand"},
                                                                       {"attribute":"horse.jump_strength","amount":1,"operation":"addition","name":"b","slot":"mainhand"}]}]}]}]}""",
                "data/m/loot_table/blocks/a.json");
        JsonArray mods = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject()
                .getAsJsonArray("functions").get(0).getAsJsonObject().getAsJsonArray("modifiers");
        assertEquals("minecraft:generic.max_health", mods.get(0).getAsJsonObject().get("attribute").getAsString());
        assertEquals("minecraft:generic.jump_strength", mods.get(1).getAsJsonObject().get("attribute").getAsString());
    }

    @Test
    void snbtRoundTripKeepsTypes() {
        Snbt1201.Compound c = Snbt1201.parseCompound("{a:1b,b:2s,c:3,d:4L,e:1.5f,f:2.5d,g:\"x\\\"y\",h:[1,2],i:[I;1,2],j:{k:true},'q r':1}");
        assertEquals("{a:1b,b:2s,c:3,d:4L,e:1.5f,f:2.5d,g:\"x\\\"y\",h:[1,2],i:[I;1,2],j:{k:1b},\"q r\":1}", Snbt1201.write(c));
        assertEquals(null, Snbt1201.parseCompound("{a:1"));
        assertEquals(null, Snbt1201.parseCompound("[1,2]"));
        // a JSON object is SNBT too (Forge accepted it as the nbt of a result)
        Snbt1201.Compound json = Snbt1201.parseField(JsonParser.parseString("{\"Damage\":3,\"display\":{\"Name\":\"\\\"n\\\"\"}}"));
        assertEquals(3L, ((Snbt1201.Num) json.get("Damage")).asLong());
    }

    @Test
    void enchantRandomlyBareAndRenamedIds() {
        // shape of a zombie dungeon chest: bare ids, one of them renamed since 1.20.1
        JsonElement r = one("data/m/loot_tables/chests/z.json", """
                {"type":"minecraft:chest","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:iron_sword","functions":[
                  {"function":"minecraft:enchant_randomly","enchantments":["sweeping","minecraft:fire_aspect","smite"]}]}]}]}""",
                "data/m/loot_table/chests/z.json");
        JsonObject f = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject()
                .getAsJsonArray("functions").get(0).getAsJsonObject();
        assertEquals(JsonParser.parseString("[\"minecraft:sweeping_edge\",\"minecraft:fire_aspect\",\"minecraft:smite\"]"), f.get("options"));
        assertEquals(new com.google.gson.JsonPrimitive(false), f.get("only_compatible")); // a listed enchantment went on any item
    }

    @Test
    void enchantRandomlyWithoutAListTakesTheDiscoverableOnes() {
        for (String list : new String[] {"", ",\"enchantments\":[]"}) {
            JsonElement r = one("data/m/loot_tables/chests/y.json", "{\"type\":\"minecraft:chest\",\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\","
                    + "\"name\":\"minecraft:book\",\"functions\":[{\"function\":\"minecraft:enchant_randomly\"" + list + "}]}]}]}", "data/m/loot_table/chests/y.json");
            same("{\"function\":\"minecraft:enchant_randomly\",\"options\":\"#minecraft:on_random_loot\"}", r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject()
                    .getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions").get(0));
        }
    }

    @Test
    void unknownVanillaPotionBecomesWaterAndBareIdsAreNamespaced() {
        assertEquals("minecraft:water", ItemComponents1201.potionId("minecraft:levitation"));
        assertEquals("minecraft:strong_healing", ItemComponents1201.potionId("strong_healing"));
        assertEquals("mod:brew", ItemComponents1201.potionId("mod:brew"));
        JsonElement r = one("data/m/loot_tables/chests/p.json", """
                {"type":"minecraft:chest","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:potion","functions":[
                  {"function":"minecraft:set_nbt","tag":"{Potion:\\"minecraft:levitation\\"}"}]}]}]}""", "data/m/loot_table/chests/p.json");
        JsonObject f = r.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject()
                .getAsJsonArray("functions").get(0).getAsJsonObject();
        assertEquals("minecraft:water", f.get("id").getAsString());
    }

    @Test
    void lootEntryWithoutTypeDoesNotCrash() {
        one("data/m/loot_tables/chests/n.json", """
                {"pools":[{"rolls":1,"entries":[{"name":"minecraft:stone","functions":[{"function":"minecraft:set_nbt","tag":"{a:1}"}]}]}]}""",
                "data/m/loot_table/chests/n.json");
    }

    @Test
    void emptyConditionalRecipeIsDropped() {
        List<DataConverter1201.Out> outs = DataConverter1201.convert("data/m/recipes/e.json",
                "{\"type\":\"forge:conditional\",\"recipes\":[]}".getBytes(StandardCharsets.UTF_8), new DataConverter1201.Stats());
        assertTrue(outs.isEmpty());
    }

    @Test
    void advancementMatchToolConditionTag() {
        // shape of a rat cage advancement: a match_tool loot condition inside a trigger's location conditions
        JsonElement r = one("data/m/advancements/a.json", """
                {"criteria":{"c":{"trigger":"minecraft:item_used_on_block","conditions":{"location":[
                  {"condition":"minecraft:match_tool","predicate":{"tag":"m:hammocks"}}]}}}}""", "data/m/advancement/a.json");
        JsonObject pred = r.getAsJsonObject().getAsJsonObject("criteria").getAsJsonObject("c").getAsJsonObject("conditions")
                .getAsJsonArray("location").get(0).getAsJsonObject().getAsJsonObject("predicate");
        assertEquals("#m:hammocks", pred.get("items").getAsString());
        assertTrue(!pred.has("tag"));
    }

    @Test
    void nbtIngredientInsideAModRecipeTypeKeepsItsNbt() {
        JsonElement r = one("data/m/recipes/jar.json", """
                {"type":"m:soul_jar_recipe","input":{"type":"forge:partial_nbt","item":"m:soul_jar","nbt":"{Type:\\"m:pig\\"}"},"output":{"item":"m:x"}}""", "data/m/recipe/jar.json");
        JsonObject in = r.getAsJsonObject().getAsJsonObject("input");
        same("{\"type\":\"neoforge:partial_nbt\",\"item\":\"m:soul_jar\",\"nbt\":\"{Type:\\\"m:pig\\\"}\"}", in);
        assertEquals("m:x", r.getAsJsonObject().getAsJsonObject("output").get("item").getAsString());
    }

    @Test
    void biomeParticleOptionsGetTheirTypedFields() {
        JsonElement fallingDust = one("data/m/worldgen/biome/a.json",
                "{\"effects\":{\"particle\":{\"options\":{\"type\":\"minecraft:falling_dust\",\"value\":{\"Name\":\"minecraft:sand\",\"Properties\":{}}},\"probability\":0.005}}}", "data/m/worldgen/biome/a.json");
        same("{\"effects\":{\"particle\":{\"options\":{\"type\":\"minecraft:falling_dust\",\"block_state\":{\"Name\":\"minecraft:sand\",\"Properties\":{}}},\"probability\":0.005}}}", fallingDust);
        JsonElement transition = one("data/m/worldgen/biome/b.json",
                "{\"effects\":{\"particle\":{\"options\":{\"type\":\"minecraft:dust_color_transition\",\"fromColor\":[1.0,0.5,0.0],\"toColor\":[0.0,0.0,1.0],\"scale\":1.0},\"probability\":0.1}}}", "data/m/worldgen/biome/b.json");
        same("{\"effects\":{\"particle\":{\"options\":{\"type\":\"minecraft:dust_color_transition\",\"from_color\":[1.0,0.5,0.0],\"to_color\":[0.0,0.0,1.0],\"scale\":1.0},\"probability\":0.1}}}", transition);
        JsonElement item = one("data/m/worldgen/biome/c.json",
                "{\"effects\":{\"particle\":{\"options\":{\"type\":\"item\",\"value\":{\"id\":\"minecraft:snowball\",\"Count\":1}},\"probability\":0.1}}}", "data/m/worldgen/biome/c.json");
        same("{\"effects\":{\"particle\":{\"options\":{\"type\":\"item\",\"item\":{\"id\":\"minecraft:snowball\",\"count\":1}},\"probability\":0.1}}}", item);
    }

    @Test
    void numberProvidersWithoutNamespaceAndTrapezoidsAreFlattened() {
        JsonElement carver = one("data/m/worldgen/configured_carver/c.json",
                "{\"type\":\"minecraft:canyon\",\"config\":{\"radius\":{\"type\":\"uniform\",\"value\":{\"min_inclusive\":1,\"max_inclusive\":3}},"
                        + "\"thickness\":{\"type\":\"minecraft:trapezoid\",\"value\":{\"min\":0,\"max\":8,\"plateau\":2}}}}", "data/m/worldgen/configured_carver/c.json");
        same("{\"type\":\"minecraft:canyon\",\"config\":{\"radius\":{\"type\":\"uniform\",\"min_inclusive\":1,\"max_inclusive\":3},"
                + "\"thickness\":{\"type\":\"minecraft:trapezoid\",\"min\":0,\"max\":8,\"plateau\":2}}}", carver);
    }

    @Test
    void overlaysOfTheNewestDeclaredFormatAreMergedIntoThePack() {
        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("pack.mcmeta", ("{\"pack\":{\"pack_format\":15,\"supported_formats\":[15,41]},\"overlays\":{\"entries\":["
                + "{\"formats\":[18,41],\"directory\":\"o-18\"},{\"formats\":41,\"directory\":\"o-41\"},{\"formats\":[60,70],\"directory\":\"o-60\"}]}}").getBytes(StandardCharsets.UTF_8));
        in.put("data/m/worldgen/biome/a.json", "{\"base\":true}".getBytes(StandardCharsets.UTF_8));
        in.put("o-18/data/m/worldgen/biome/a.json", "{\"o18\":true}".getBytes(StandardCharsets.UTF_8));
        in.put("o-41/data/m/worldgen/biome/a.json", "{\"o41\":true}".getBytes(StandardCharsets.UTF_8));
        in.put("o-41/data/m/worldgen/biome/b.json", "{\"o41b\":true}".getBytes(StandardCharsets.UTF_8));
        in.put("o-60/data/m/worldgen/biome/c.json", "{\"o60\":true}".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = DataConverter1201.convertAll(in, new DataConverter1201.Stats());
        assertEquals("{\"o41\":true}", new String(out.get("data/m/worldgen/biome/a.json"), StandardCharsets.UTF_8));
        assertTrue(out.containsKey("data/m/worldgen/biome/b.json"));
        assertTrue(!out.containsKey("data/m/worldgen/biome/c.json"));
        assertTrue(out.keySet().stream().noneMatch(k -> k.startsWith("o-")), out.keySet().toString());
        assertTrue(!new String(out.get("pack.mcmeta"), StandardCharsets.UTF_8).contains("overlays"));
    }

    @Test
    void additionsToVanillaTagsAreOptionalSoOneMissingObjectKeepsTheVanillaEntries() {
        JsonElement out = one("data/minecraft/tags/blocks/doors.json", "{\"replace\":false,\"values\":[\"m:door\",\"#m:more\"]}", "data/minecraft/tags/block/doors.json");
        same("{\"replace\":false,\"values\":[{\"id\":\"m:door\",\"required\":false},{\"id\":\"#m:more\",\"required\":false}]}", out);
        // a mod's own tag keeps plain entries
        same("{\"replace\":false,\"values\":[\"m:door\"]}", one("data/m/tags/blocks/mine.json", "{\"replace\":false,\"values\":[\"m:door\"]}", "data/m/tags/block/mine.json"));
    }
    /**
     * A c: tag that included the Forge tag of the same name, next to that Forge tag: after the rename both are c:claws, merged, and the entry naming the tag
     * itself goes (1.21.1's tag sorter recurses without end on it). The other entries stay.
     */
    @Test
    void tagThatNamesItselfAfterTheRenameLosesThatEntry() {
        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("data/c/tags/items/claws.json", "{\"replace\":false,\"values\":[\"#forge:claws\",{\"id\":\"#c:claws\",\"required\":false},\"m:claw\"]}".getBytes(StandardCharsets.UTF_8));
        in.put("data/forge/tags/items/claws.json", "{\"values\":[\"m:big_claw\"]}".getBytes(StandardCharsets.UTF_8));
        in.put("data/m/tags/worldgen/biome/hot.json", "{\"values\":[\"#m:hot\",\"minecraft:desert\"]}".getBytes(StandardCharsets.UTF_8));

        Map<String, byte[]> out = DataConverter1201.convertAll(in, new DataConverter1201.Stats());

        JsonArray claws = JsonParser.parseString(new String(out.get("data/c/tags/item/claws.json"), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("values");
        String text = claws.toString();
        assertTrue(!text.contains("#c:claws") && !text.contains("#forge:claws"), text);
        assertTrue(text.contains("m:claw") && text.contains("m:big_claw"), text);
        String hot = new String(out.get("data/m/tags/worldgen/biome/hot.json"), StandardCharsets.UTF_8);
        assertTrue(!hot.contains("#m:hot") && hot.contains("minecraft:desert"), hot);
    }

    @Test
    void aPackInsideTheJarLosesTheColourNames1201Ignored() {
        String mcmeta = "{\"pack\":{\"pack_format\":15,\"description\":[{\"text\":\"Tweaks\",\"color\":\"grey\"},"
                + "{\"text\":\" ok\",\"color\":\"gold\",\"extra\":[{\"text\":\"!\",\"color\":\"#12AB34\"}]}]}}";
        java.util.Map<String, byte[]> in = new java.util.LinkedHashMap<>();
        in.put("resourcepacks/tweaks/pack.mcmeta", mcmeta.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        java.util.Map<String, byte[]> out = DataConverter1201.convertAll(in, new DataConverter1201.Stats());
        com.google.gson.JsonObject pack = com.google.gson.JsonParser.parseString(new String(out.get("resourcepacks/tweaks/pack.mcmeta"),
                java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("pack");
        com.google.gson.JsonArray description = pack.getAsJsonArray("description");
        org.junit.jupiter.api.Assertions.assertFalse(description.get(0).getAsJsonObject().has("color"), "an unknown colour name goes");
        org.junit.jupiter.api.Assertions.assertEquals("gold", description.get(1).getAsJsonObject().get("color").getAsString());
        org.junit.jupiter.api.Assertions.assertEquals("#12AB34",
                description.get(1).getAsJsonObject().getAsJsonArray("extra").get(0).getAsJsonObject().get("color").getAsString());

        byte[] clean = "{\"pack\":{\"pack_format\":15,\"description\":\"plain\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        org.junit.jupiter.api.Assertions.assertSame(clean, DataConverter1201.packDescription(clean), "an unchanged pack keeps its bytes");
    }

    /** Alex's Caves "Yellow Brick Road": a steppingOn block tag inside a loot-condition player list; the old "tag" key made the predicate match every block (granted on join, #519). */
    @Test
    void advancementSteppingOnBlockTagInPlayerConditionListIsConverted() {
        JsonElement r = one("data/m/advancements/a.json", """
                {"criteria":{"c":{"trigger":"minecraft:location","conditions":{"player":[{"condition":"minecraft:entity_properties","entity":"this",
                 "predicate":{"stepping_on":{"block":{"tag":"m:rock_candies"}}}}]}}}}""", "data/m/advancement/a.json");
        String out = r.toString();
        assertTrue(out.contains("\"blocks\":\"#m:rock_candies\""), out);
        assertFalse(out.contains("\"tag\""), out);
    }

    /** Lithostitched modifiers: the whole mod predicate (any_of, not, nested all_of) is the file's NeoForge condition (ATM9: ctov's byg and croptopia add-ons). */
    @Test
    void lithostitchedPredicatesBecomeConditions() {
        String path = "data/ctov/lithostitched/worldgen_modifier/byg/beach.json";
        JsonObject o = one(path, "{\"type\":\"lithostitched:add_structure_set_entries\",\"predicate\":{\"type\":\"lithostitched:all_of\",\"predicates\":["
                + "{\"type\":\"lithostitched:mod_loaded\",\"mod_id\":\"ctov\"},{\"type\":\"lithostitched:any_of\",\"predicates\":["
                + "{\"type\":\"lithostitched:mod_loaded\",\"mod_id\":\"byg\"},{\"type\":\"lithostitched:not\",\"predicate\":"
                + "{\"type\":\"lithostitched:mod_loaded\",\"mod_id\":\"terralith\"}}]}]}}", path).getAsJsonObject();
        same("[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"ctov\"},{\"type\":\"neoforge:or\",\"values\":[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"byg\"},"
                + "{\"type\":\"neoforge:not\",\"value\":{\"type\":\"neoforge:mod_loaded\",\"modid\":\"terralith\"}}]}]", o.get("neoforge:conditions"));
        assertTrue(o.has("predicate"), "the mod's own predicate stays");
    }

    /** An unknown predicate kind: dropped inside all_of (the rest stays required), no condition when it is an alternative or the only predicate. */
    @Test
    void lithostitchedUnknownPredicateKinds() {
        String path = "data/m/lithostitched/worldgen_modifier/x.json";
        JsonObject a = one(path, "{\"predicate\":{\"type\":\"lithostitched:all_of\",\"predicates\":[{\"type\":\"lithostitched:mod_loaded\",\"mod_id\":\"a\"},"
                + "{\"type\":\"other:kind\"}]}}", path).getAsJsonObject();
        same("[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"a\"}]", a.get("neoforge:conditions"));
        JsonObject b = one(path, "{\"predicate\":{\"type\":\"lithostitched:any_of\",\"predicates\":[{\"type\":\"lithostitched:mod_loaded\",\"mod_id\":\"a\"},"
                + "{\"type\":\"other:kind\"}]}}", path).getAsJsonObject();
        assertTrue(!b.has("neoforge:conditions"));
        JsonObject c = one(path, "{\"predicate\":{\"type\":\"lithostitched:true\"}}", path).getAsJsonObject();
        assertTrue(!c.has("neoforge:conditions"));
    }

    /**
     * 1.21 has no minecraft:music_discs (jukebox songs); NeoForge keeps the discs in c:music_discs, which a legacy read of the old tag reaches. The discs a
     * jar's data adds to the old tag are added there too, never replacing NeoForge's own entries, merged with the jar's own c:music_discs file.
     */
    @Test
    void discsAddedToTheRemovedVanillaTagAlsoJoinTheConventionTag() {
        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("data/minecraft/tags/items/music_discs.json", "{\"replace\":true,\"values\":[\"m:disc_a\"]}".getBytes(StandardCharsets.UTF_8));
        in.put("data/forge/tags/items/music_discs.json", "{\"values\":[\"m:disc_b\"]}".getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = DataConverter1201.convertAll(in, stats);

        JsonObject c = JsonParser.parseString(new String(out.get("data/c/tags/item/music_discs.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertFalse(c.has("replace") && c.get("replace").getAsBoolean(), "the convention tag keeps NeoForge's discs: " + c);
        List<String> values = new java.util.ArrayList<>();
        for (JsonElement v : c.getAsJsonArray("values")) values.add(v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString());
        assertTrue(values.contains("m:disc_a") && values.contains("m:disc_b"), "both the old tag's disc and the jar's own convention entry: " + values);
        assertTrue(out.containsKey("data/minecraft/tags/item/music_discs.json"), "the old tag file stays (a key built under its name reads the convention tag)");

        Map<String, byte[]> none = DataConverter1201.convertAll(Map.of("data/m/tags/items/other.json", "{\"values\":[]}".getBytes(StandardCharsets.UTF_8)), new DataConverter1201.Stats());
        assertFalse(none.containsKey("data/c/tags/item/music_discs.json"), "no old tag, no copy");
    }

    /**
     * ATM9 census: Caupona's cooking recipes key their conditions by item tag ({"type": "forge:raw_beef"}, a tag the jar ships). Read as a Forge id it
     * became "neoforge:raw_beef" and the recipe failed to parse ("null"). A type naming a forge: tag the jar ships is that tag in its converted name;
     * a Forge id (here a condition) stays a NeoForge id.
     */
    @Test
    void aTypeNamingATagTheJarShipsIsThatTag() {
        Map<String, byte[]> in = new LinkedHashMap<>();
        in.put("data/forge/tags/items/raw_beef.json", "{\"values\":[\"minecraft:beef\"]}".getBytes(StandardCharsets.UTF_8));
        in.put("data/caupona/recipes/cooking/goulash.json", ("{\"type\":\"caupona:cooking\",\"allow\":[{\"type\":\"forge:raw_beef\",\"cond\":\"mainly\"},"
                + "{\"type\":\"caupona:vegetables\",\"cond\":\"contains\"}],\"conditions\":[{\"type\":\"forge:mod_loaded\",\"modid\":\"caupona\"}],"
                + "\"output\":\"caupona:goulash\"}").getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = DataConverter1201.convertAll(in, new DataConverter1201.Stats());
        JsonObject recipe = JsonParser.parseString(new String(out.get("data/caupona/recipe/cooking/goulash.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        String tag = "c:" + DataConverter1201.conventionTagPath("raw_beef");
        assertEquals(tag, recipe.getAsJsonArray("allow").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("caupona:vegetables", recipe.getAsJsonArray("allow").get(1).getAsJsonObject().get("type").getAsString());
        assertEquals("neoforge:mod_loaded", recipe.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("type").getAsString());
        // the converted tag file is where that name points
        assertTrue(out.containsKey("data/c/tags/item/" + DataConverter1201.conventionTagPath("raw_beef") + ".json"), out.keySet().toString());
        // outside convertAll (a single file) nothing is known about the jar: the old reading
        String single = new String(DataConverter1201.convert("data/caupona/recipes/cooking/goulash.json", in.get("data/caupona/recipes/cooking/goulash.json"),
                new DataConverter1201.Stats()).get(0).data(), StandardCharsets.UTF_8);
        assertTrue(single.contains("neoforge:raw_beef"), single);
    }

    /** Ids and tags that versions after 1.13.2 renamed: recipes, references to tags, and a mod's file for a vanilla tag or loot table. */
    @Test
    void renamedVanillaIdsAndTags() {
        java.util.Map<String, byte[]> in = new java.util.LinkedHashMap<>();
        in.put("data/m/recipes/a.json", ("{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:rose_red\"},{\"item\":\"minecraft:dandelion_yellow\"},"
                + "{\"tag\":\"minecraft:carpets\"},{\"tag\":\"minecraft:tools\"}],\"result\":{\"item\":\"minecraft:cactus_green\"}}").getBytes(StandardCharsets.UTF_8));
        in.put("data/m/tags/items/x.json", "{\"values\":[\"#minecraft:carpets\",\"minecraft:zombie_pigman_spawn_egg\"]}".getBytes(StandardCharsets.UTF_8));
        in.put("data/minecraft/tags/items/carpets.json", "{\"values\":[\"m:rug\"]}".getBytes(StandardCharsets.UTF_8));
        in.put("data/minecraft/loot_tables/chests/village_blacksmith.json", "{\"pools\":[]}".getBytes(StandardCharsets.UTF_8));
        var out = DataConverter1201.convertAll(in, new DataConverter1201.Stats());
        String recipe = new String(out.get("data/m/recipe/a.json"), StandardCharsets.UTF_8);
        for (String id : new String[] {"minecraft:red_dye", "minecraft:yellow_dye", "minecraft:green_dye", "minecraft:wool_carpets", "c:tools"}) {
            assertTrue(recipe.contains("\"" + id + "\""), id + " in " + recipe);
        }
        String tag = new String(out.get("data/m/tags/item/x.json"), StandardCharsets.UTF_8);
        assertTrue(tag.contains("#minecraft:wool_carpets") && tag.contains("minecraft:zombified_piglin_spawn_egg"), tag);
        assertTrue(new String(out.get("data/minecraft/tags/item/wool_carpets.json"), StandardCharsets.UTF_8).contains("m:rug"));
        assertTrue(out.containsKey("data/minecraft/loot_table/chests/village/village_weaponsmith.json"), out.keySet().toString());
    }

    /** 1.19.2's cooking serializer took any registered item as the result, air too: the campfire uses the item up. */
    @Test
    void aCampfireRecipeThatLeavesNothing() {
        JsonElement r = one("data/m/recipes/dye.json", """
                {"type":"minecraft:campfire_cooking","ingredient":{"item":"m:dye"},"result":"minecraft:air","experience":0.1,"cookingtime":20}""", "data/m/recipe/dye.json");
        assertEquals("legacyconnector:campfire_nothing", r.getAsJsonObject().get("type").getAsString());
        assertFalse(r.getAsJsonObject().has("result"));
        assertEquals(20, r.getAsJsonObject().get("cookingtime").getAsInt());
    }

    /** Values 1.20.1 read leniently and 1.21.1 refuses with the whole file: a state range in numbers, one game mode, an air icon, an effect listed twice. */
    @Test
    void lenientValuesOfLootAndPredicates() {
        String loot = one("data/m/loot_tables/a.json", """
                {"pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"m:stew","functions":[{"function":"minecraft:set_stew_effect","effects":[
                  {"type":"minecraft:speed","duration":5},{"type":"speed","duration":7}]}]}],"conditions":[
                  {"condition":"minecraft:block_state_property","block":"m:crop","properties":{"age":{"min":0,"max":6},"lit":true}},
                  {"condition":"minecraft:location_check","predicate":{"block":{"state":{"age":7}}}},
                  {"condition":"minecraft:entity_properties","entity":"this","predicate":{"type_specific":{"type":"player","gamemode":"survival"}}}]}]}
                """, "data/m/loot_table/a.json").toString();
        assertTrue(loot.contains("\"properties\":{\"age\":{\"min\":\"0\",\"max\":\"6\"},\"lit\":\"true\"}"), loot);
        assertTrue(loot.contains("\"state\":{\"age\":\"7\"}"), loot);
        assertTrue(loot.contains("\"gamemode\":[\"survival\"]"), loot);
        assertTrue(loot.contains("\"effects\":[{\"type\":\"speed\",\"duration\":7}]"), loot);
        JsonElement hidden = one("data/m/advancements/h.json", """
                {"display":{"icon":{"item":"minecraft:air"},"title":"","description":"","hidden":true},"criteria":{"a":{"trigger":"minecraft:impossible"}}}
                """, "data/m/advancement/h.json");
        same("{\"id\":\"minecraft:structure_void\"}", hidden.getAsJsonObject().getAsJsonObject("display").get("icon"));
    }

    /** A condition type of another mod behind mod_loaded: the list is read in order at run time; lists of Forge's types alone stay as they are. */
    @Test
    void conditionsOfAnotherModAreReadInOrder() {
        String list = "[{\"type\":\"forge:mod_loaded\",\"modid\":\"other\"},{\"type\":\"other:module\",\"module\":\"village\"}]";
        String expected = "[{\"type\":\"legacyconnector:in_order\",\"conditions\":[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"other\"},{\"type\":\"other:module\",\"module\":\"village\"}]}]";
        same(expected, one("data/m/recipes/a.json", "{\"type\":\"other:x\",\"conditions\":" + list + "}", "data/m/recipe/a.json").getAsJsonObject().get("neoforge:conditions"));
        same(expected, one("data/m/recipes/b.json", "{\"type\":\"forge:conditional\",\"recipes\":[{\"conditions\":" + list + ",\"recipe\":{\"type\":\"minecraft:stonecutting\","
                + "\"ingredient\":{\"item\":\"m:a\"},\"result\":\"m:b\",\"count\":1}}]}", "data/m/recipe/b.json").getAsJsonObject().get("neoforge:conditions"));
        same(expected, one("data/m/advancements/a.json", "{\"conditions\":" + list + ",\"criteria\":{\"a\":{\"trigger\":\"minecraft:impossible\"}}}", "data/m/advancement/a.json")
                .getAsJsonObject().get("neoforge:conditions"));
        same(expected, one("data/m/loot_tables/a.json", "{\"forge:conditions\":" + list + ",\"pools\":[]}", "data/m/loot_table/a.json").getAsJsonObject().get("neoforge:conditions"));
        String forge = "[{\"type\":\"forge:mod_loaded\",\"modid\":\"a\"},{\"type\":\"forge:not\",\"value\":{\"type\":\"forge:tag_empty\",\"tag\":\"m:t\"}}]";
        same(forge.replace("forge:", "neoforge:"), one("data/m/recipes/c.json", "{\"type\":\"other:x\",\"conditions\":" + forge + "}", "data/m/recipe/c.json").getAsJsonObject().get("neoforge:conditions"));
    }

    // ---- Mekanism 10.4 recipe JSON to Mekanism 10.7 (compat/MekanismRecipes1201) ------------------------------------------

    @Test
    void mekanismOreProcessingChainUsesUnifiedChemicalKeys() {
        // the dissolution -> washing -> crystallizing chain, shaped like ShinColle Kai's polymetal data
        JsonObject dissolution = one("data/m/recipes/dissolution.json", """
                {"conditions":[{"type":"forge:mod_loaded","modid":"mekanism"}],"type":"mekanism:dissolution",
                 "gasInput":{"amount":1,"gas":"mekanism:sulfuric_acid"},
                 "itemInput":{"ingredient":{"tag":"forge:ores/polymetal"}},
                 "output":{"amount":1000,"chemicalType":"slurry","slurry":"m:dirty_polymetal"}}""",
                "data/m/recipe/dissolution.json").getAsJsonObject();
        same("{\"type\":\"neoforge:mod_loaded\",\"modid\":\"mekanism\"}",
                dissolution.getAsJsonArray("neoforge:conditions").get(0));
        same("{\"amount\":1,\"chemical\":\"mekanism:sulfuric_acid\"}", dissolution.get("chemical_input"));
        same("{\"tag\":\"c:ores/polymetal\",\"count\":1}", dissolution.get("item_input"));
        same("{\"amount\":1000,\"id\":\"m:dirty_polymetal\"}", dissolution.get("output"));
        assertTrue(dissolution.get("per_tick_usage").getAsBoolean());

        JsonObject washing = one("data/m/recipes/washing.json", """
                {"type":"mekanism:washing","fluidInput":{"amount":5,"tag":"minecraft:water"},
                 "slurryInput":{"amount":1,"slurry":"m:dirty_polymetal"},
                 "output":{"amount":1,"slurry":"m:clean_polymetal"}}""",
                "data/m/recipe/washing.json").getAsJsonObject();
        same("{\"amount\":5,\"tag\":\"minecraft:water\"}", washing.get("fluid_input"));
        same("{\"amount\":1,\"chemical\":\"m:dirty_polymetal\"}", washing.get("chemical_input"));
        same("{\"amount\":1,\"id\":\"m:clean_polymetal\"}", washing.get("output"));

        JsonObject crystallizing = one("data/m/recipes/crystallizing.json", """
                {"type":"mekanism:crystallizing","chemicalType":"slurry",
                 "input":{"amount":200,"slurry":"m:clean_polymetal"},"output":{"item":"m:polymetal_crystal"}}""",
                "data/m/recipe/crystallizing.json").getAsJsonObject();
        assertTrue(!crystallizing.has("chemicalType"));
        same("{\"amount\":200,\"chemical\":\"m:clean_polymetal\"}", crystallizing.get("input"));
        same("{\"id\":\"m:polymetal_crystal\"}", crystallizing.get("output"));
    }

    @Test
    void mekanismItemAndChemicalRecipesFlattenAndSayPerTickUsage() {
        JsonObject purifying = one("data/m/recipes/purifying.json", """
                {"type":"mekanism:purifying","chemicalInput":{"amount":1,"gas":"mekanism:oxygen"},
                 "itemInput":{"ingredient":{"tag":"forge:ores/polymetal"}},
                 "output":{"count":3,"item":"m:polymetal_clump"}}""",
                "data/m/recipe/purifying.json").getAsJsonObject();
        same("{\"tag\":\"c:ores/polymetal\",\"count\":1}", purifying.get("item_input"));
        same("{\"id\":\"m:polymetal_clump\",\"count\":3}", purifying.get("output"));
        assertTrue(purifying.get("per_tick_usage").getAsBoolean());

        // metallurgic infusing took its chemical up front, and an ingredient array is a compound ingredient
        JsonObject infusing = one("data/m/recipes/infusing.json", """
                {"type":"mekanism:metallurgic_infusing","chemicalInput":{"amount":10,"tag":"mekanism:bio"},
                 "itemInput":{"amount":2,"ingredient":[{"item":"m:a"},{"item":"m:b"}]},
                 "output":{"item":"m:c"}}""",
                "data/m/recipe/infusing.json").getAsJsonObject();
        same("{\"amount\":10,\"tag\":\"mekanism:bio\"}", infusing.get("chemical_input"));
        same("{\"type\":\"neoforge:compound\",\"children\":[{\"item\":\"m:a\"},{\"item\":\"m:b\"}],\"count\":2}",
                infusing.get("item_input"));
        assertTrue(!infusing.get("per_tick_usage").getAsBoolean());
    }

    @Test
    void mekanismConversionTypesMergeAndSawingOutputsRename() {
        JsonObject conversion = one("data/m/recipes/conversion.json", """
                {"type":"mekanism:infusion_conversion","input":{"ingredient":{"tag":"forge:fuels/bio"}},
                 "output":{"amount":5,"infuse_type":"mekanism:bio"}}""",
                "data/m/recipe/conversion.json").getAsJsonObject();
        assertEquals("mekanism:chemical_conversion", conversion.get("type").getAsString());
        same("{\"tag\":\"c:fuels/bio\",\"count\":1}", conversion.get("input"));
        same("{\"amount\":5,\"id\":\"mekanism:bio\"}", conversion.get("output"));

        JsonObject sawing = one("data/m/recipes/sawing.json", """
                {"type":"mekanism:sawing","input":{"ingredient":{"item":"m:log"}},
                 "mainOutput":{"count":6,"item":"m:planks"},"secondaryOutput":{"item":"m:sawdust"},"secondaryChance":0.25}""",
                "data/m/recipe/sawing.json").getAsJsonObject();
        same("{\"item\":\"m:log\",\"count\":1}", sawing.get("input"));
        same("{\"id\":\"m:planks\",\"count\":6}", sawing.get("main_output"));
        same("{\"id\":\"m:sawdust\"}", sawing.get("secondary_output"));
        assertEquals(0.25, sawing.get("secondary_chance").getAsDouble());
    }

    @Test
    void copyNbtReadsWhatModsKeepWhereItIsSavedNow() {
        same("[{\"function\":\"legacyconnector:copy_nbt\",\"source\":\"this\",\"ops\":[{\"source\":\"NeoForgeData.m.soul\",\"target\":\"Soul\",\"op\":\"replace\"},"
                        + "{\"source\":\"ForgeDataX\",\"target\":\"X\",\"op\":\"replace\"}]}]",
                lootFunctions("[{\"function\":\"minecraft:copy_nbt\",\"source\":\"this\",\"ops\":[{\"source\":\"ForgeData.m.soul\",\"target\":\"Soul\",\"op\":\"replace\"},"
                        + "{\"source\":\"ForgeDataX\",\"target\":\"X\",\"op\":\"replace\"}]}]"));
    }

    @Test
    void aConditionOnForgeIsOneOnNeoForge() {
        String in = "{\"type\":\"minecraft:crafting_shapeless\",\"conditions\":[{\"type\":\"forge:mod_loaded\",\"modid\":\"forge\"},{\"type\":\"forge:mod_loaded\",\"modid\":\"other\"}],"
                + "\"ingredients\":[{\"item\":\"minecraft:dirt\"}],\"result\":{\"item\":\"m:a\"}}";
        String out = one("data/m/recipes/a.json", in, "data/m/recipe/a.json").toString();
        assertTrue(out.contains("\"modid\":\"neoforge\"") && out.contains("\"modid\":\"other\"") && !out.contains("\"modid\":\"forge\""), out);
    }

    /** 1.20.6 data: a modifier of the component was a uuid and a name, an enchantment test named "enchantment" (1.21.1 ignores that and matches any). */
    @Test
    void theComponentShapesOf1206TakeTheNamesOf1211() {
        String recipe = "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:dirt\"}],\"result\":{\"id\":\"minecraft:stick\",\"components\":"
                + "{\"minecraft:attribute_modifiers\":{\"modifiers\":[{\"type\":\"minecraft:generic.armor\",\"uuid\":[0,0,0,1],\"name\":\"a\",\"amount\":1,\"operation\":\"add_value\"}]}}}}";
        String out = one("data/m/recipes/a.json", recipe, "data/m/recipe/a.json").toString();
        assertTrue(out.contains("\"id\":\"legacy:00000000-0000-0000-0000-000000000001\""), out);
        assertFalse(out.contains("uuid"), out);
        String loot = "{\"type\":\"minecraft:block\",\"pools\":[{\"rolls\":1,\"conditions\":[{\"condition\":\"minecraft:match_tool\",\"predicate\":{\"predicates\":"
                + "{\"minecraft:enchantments\":[{\"enchantment\":\"minecraft:silk_touch\",\"levels\":{\"min\":1}}]}}}],\"entries\":[]}]}";
        String converted = one("data/m/loot_tables/blocks/a.json", loot, "data/m/loot_table/blocks/a.json").toString();
        assertTrue(converted.contains("\"enchantments\":\"minecraft:silk_touch\""), converted);
    }
}
