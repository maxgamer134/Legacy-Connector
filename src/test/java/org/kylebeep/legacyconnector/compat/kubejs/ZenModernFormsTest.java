package org.kylebeep.legacyconnector.compat.kubejs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.kubejs.ZenHarness.FakeHost;

/**
 * The parts of CraftTweaker scripts that have a native 1.21.1 form: data tags on results and ingredients (components), liquid ingredients,
 * transformers and damage conditions (remainder rules, script ingredients), item properties (default components), tooltips, chest and
 * grass loot (loot modifiers), entity drops, enchantment brackets and ore dictionary iteration.
 */
class ZenModernFormsTest {

    private static JsonObject only(ZenChanges c) {
        assertEquals(1, c.recipes.size(), "recipes: " + c.recipes.keySet() + " errors " + c.errors);
        return c.recipes.values().iterator().next().json();
    }

    private static boolean anyLoss(ZenChanges c, String part) {
        return c.losses.keySet().stream().anyMatch(k -> k.contains(part));
    }

    private static boolean removes(ZenChanges c, String json) {
        Map<String, List<String>> tags = Map.of("c:ingots/iron", List.of("minecraft:iron_ingot", "minecraft:gold_ingot"));
        return org.kylebeep.legacyconnector.core.scripts.ScriptRecipeJson.removes(c.removals,
                net.minecraft.resources.Identifier.parse("somemod:recipe"), com.google.gson.JsonParser.parseString(json),
                tag -> tags.getOrDefault(tag.toString(), List.of()));
    }

    /**
     * CraftTweaker's removeShaped / removeShapeless: only recipes of that shape, and with ingredients only those whose ingredients match (shaped:
     * same width and height, cell by cell against the first item of the recipe's ingredient; shapeless: as many unless wildcard, each script
     * ingredient answered by some recipe ingredient). remove(output, true) is the exact data flag, not a filter.
     */
    @Test
    void recipeRemovalByIngredientFilter() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "recipes.removeShaped(<minecraft:iron_pickaxe>, [[<minecraft:iron_ingot>, <minecraft:iron_ingot>, <minecraft:iron_ingot>],",
                "    [null, <minecraft:stick>, null], [null, <minecraft:stick>, null]]);",
                "recipes.removeShaped(<minecraft:chest>);",
                "recipes.removeShapeless(<minecraft:flint_and_steel>, [<minecraft:flint>, <minecraft:iron_ingot>]);",
                "recipes.removeShapeless(<minecraft:book>, [<minecraft:paper>], true);"));
        assertEquals(List.of(), c.errors);
        assertFalse(anyLoss(c, "ingredient filter"), c.losses.toString());
        String pick = "{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"###\",\" | \",\" | \"],\"key\":{\"#\":%s,"
                + "\"|\":{\"item\":\"minecraft:stick\"}},\"result\":{\"id\":\"minecraft:iron_pickaxe\"}}";
        assertTrue(removes(c, pick.formatted("{\"item\":\"minecraft:iron_ingot\"}")));
        // a tag ingredient is judged by its first item
        assertTrue(removes(c, pick.formatted("{\"tag\":\"c:ingots/iron\"}")));
        assertFalse(removes(c, pick.formatted("{\"item\":\"minecraft:diamond\"}")));
        // another size, and a recipe of the other shape, stay
        assertFalse(removes(c, "{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"##\",\" |\"],\"key\":{\"#\":{\"item\":\"minecraft:iron_ingot\"},"
                + "\"|\":{\"item\":\"minecraft:stick\"}},\"result\":{\"id\":\"minecraft:iron_pickaxe\"}}"));
        assertFalse(removes(c, "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:iron_ingot\"}],"
                + "\"result\":{\"id\":\"minecraft:iron_pickaxe\"}}"));
        // without a filter: every shaped recipe of the output, no shapeless one
        assertTrue(removes(c, "{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"#\"],\"key\":{\"#\":{\"item\":\"minecraft:oak_planks\"}},"
                + "\"result\":{\"id\":\"minecraft:chest\"}}"));
        assertFalse(removes(c, "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:oak_planks\"}],"
                + "\"result\":{\"id\":\"minecraft:chest\"}}"));
        String flint = "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[%s],\"result\":{\"id\":\"minecraft:flint_and_steel\"}}";
        assertTrue(removes(c, flint.formatted("{\"item\":\"minecraft:iron_ingot\"},{\"item\":\"minecraft:flint\"}")));
        // without wildcard the counts must be equal
        assertFalse(removes(c, flint.formatted("{\"item\":\"minecraft:iron_ingot\"},{\"item\":\"minecraft:flint\"},{\"item\":\"minecraft:stick\"}")));
        String book = "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[%s],\"result\":{\"id\":\"minecraft:book\"}}";
        // wildcard: more recipe ingredients are fine, but each script ingredient must be there
        assertTrue(removes(c, book.formatted("{\"item\":\"minecraft:paper\"},{\"item\":\"minecraft:leather\"}")));
        assertFalse(removes(c, book.formatted("{\"item\":\"minecraft:leather\"}")));

        // remove(x, true): only results with exactly x's data (CraftTweaker's matchesExact), the count aside
        ZenChanges exact = ZenHarness.run(new FakeHost(), "1.12.2", String.join("\n",
                "recipes.remove(<minecraft:stick>, true);",
                "recipes.remove(<minecraft:paper>.withTag({Type: \"a\"}), true);"));
        assertFalse(anyLoss(exact, "exact data match"), exact.losses.toString());
        assertTrue(exact.removals.outputsCrafting().isEmpty(), exact.removals.toString());
        String stick = "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:dirt\"}],\"result\":%s}";
        assertTrue(removes(exact, stick.formatted("{\"id\":\"minecraft:stick\",\"count\":4}")));
        assertFalse(removes(exact, stick.formatted("{\"id\":\"minecraft:stick\",\"components\":{\"minecraft:custom_data\":{\"x\":1}}}")));
        String paper = exact.removals.exact().get(1).result().toString();
        assertTrue(paper.contains("\"Type\":\"a\""), paper);
        assertTrue(removes(exact, stick.formatted(paper)));
        assertFalse(removes(exact, stick.formatted("{\"id\":\"minecraft:paper\"}")));
        assertFalse(removes(exact, stick.formatted(paper.replace("\"a\"", "\"b\""))));

        // the result of a call nothing answered is named in the error
        ZenChanges unknown = ZenHarness.run(new FakeHost(), "1.12.2", "recipes.addShapeless(\"x\", Nowhere(\"a\"), [<minecraft:dirt>]);");
        assertTrue(unknown.errors.stream().anyMatch(e -> e.contains("Nowhere") && e.contains("is not available")), unknown.errors.toString());
    }

    @Test
    void dataTagsBecomeComponents() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "recipes.addShapeless(<minecraft:diamond_sword>.withTag({display: {Name: \"Edge\"}, power: 3}),",
                "    [<minecraft:stick>.withTag({charge: 5}), <minecraft:paper>.onlyWithTag({display: {Name: \"Map\"}})]);"));
        assertEquals(List.of(), c.errors);
        JsonObject j = only(c);
        JsonObject result = j.getAsJsonObject("result");
        assertEquals("minecraft:diamond_sword", result.get("id").getAsString());
        assertEquals("Edge", result.getAsJsonObject("components").get("minecraft:custom_name").getAsString());
        assertEquals(3, result.getAsJsonObject("components").getAsJsonObject("minecraft:custom_data").get("power").getAsInt());
        JsonArray ings = j.getAsJsonArray("ingredients");
        // the stick's tag is data its custom data must contain
        JsonObject stick = ings.get(0).getAsJsonObject();
        assertEquals("legacyconnector:script", stick.get("type").getAsString());
        assertEquals("minecraft:stick", stick.getAsJsonObject("base").get("item").getAsString());
        assertTrue(stick.get("nbt").getAsString().contains("charge"), stick.toString());
        // the paper's name is a component the stack must have
        JsonObject paper = ings.get(1).getAsJsonObject();
        assertEquals("neoforge:components", paper.get("type").getAsString());
        assertEquals("Map", paper.getAsJsonObject("components").get("minecraft:custom_name").getAsString());
        assertFalse(paper.get("strict").getAsBoolean());
        assertFalse(anyLoss(c, "data tag"), c.losses.toString());
    }

    @Test
    void transformersAndConditionsBecomeRemainderRules() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "recipes.addShaped(\"tools\", <minecraft:diamond>, [",
                "    [<minecraft:shears>.reuse(), <minecraft:flint_and_steel>.transformDamage(2), <minecraft:water_bucket>.noReturn()],",
                "    [<minecraft:bucket>.giveBack(<minecraft:lava_bucket>), <minecraft:iron_sword>.onlyDamageAtLeast(5),",
                "     <minecraft:stone_sword>.transformReplace(<minecraft:stick>)],",
                "    [<minecraft:bowl>.transformNew(function(item) { return item; }), <minecraft:wooden_sword>.onlyDamaged().giveBack(), null]]);"));
        assertEquals(List.of(), c.errors);
        JsonObject j = only(c);
        assertEquals("legacyconnector:script_shaped", j.get("type").getAsString());
        JsonArray rules = j.getAsJsonArray("remainders");
        Map<String, String> kinds = new java.util.LinkedHashMap<>();
        for (var r : rules) {
            JsonObject o = r.getAsJsonObject();
            kinds.put(o.get("ingredient").toString(), o.get("kind").getAsString()
                    + (o.has("damage") ? ":" + o.get("damage").getAsInt() : "") + (o.has("item") ? ":" + o.getAsJsonObject("item").get("id").getAsString() : "")
                    + (o.has("function") ? ":" + o.get("function").getAsString() : ""));
        }
        String all = kinds.toString();
        assertTrue(all.contains("minecraft:shears\"}=keep"), all);
        assertTrue(all.contains("minecraft:flint_and_steel\"}=damage:2"), all);
        assertTrue(all.contains("minecraft:water_bucket\"}=none"), all);
        assertTrue(all.contains("minecraft:bucket\"}=replace:minecraft:lava_bucket"), all);
        assertTrue(all.contains("minecraft:stone_sword\"}=replace:minecraft:stick"), all);
        // a condition and a transformer on one ingredient: the rule's ingredient carries the condition too
        assertTrue(all.contains("\"min_damage\":1") && all.contains("wooden_sword") && all.contains("=keep"), all);
        // transformNew: the script function's key, kept for the remainder
        assertTrue(all.contains("minecraft:bowl\"}=function:1.12.2/test.zs#1"), all);
        assertEquals("transformNew", c.functions.get("1.12.2/test.zs#1").kind());
        assertEquals(7, rules.size(), all);
        // onlyDamageAtLeast without a transformer: a script ingredient in the key, no rule
        assertTrue(j.getAsJsonObject("key").toString().contains("\"min_damage\":5"), j.toString());
        assertFalse(anyLoss(c, ".transformNew()"), c.losses.toString());
        assertFalse(anyLoss(c, ".reuse()") || anyLoss(c, ".giveBack()") || anyLoss(c, ".onlyDamageAtLeast()"), c.losses.toString());
    }

    @Test
    void liquidsAreContainerIngredients() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.7.10", String.join("\n",
                "recipes.addShapeless(\"oily\", <minecraft:coal>, [<liquid:oil> * 1000, <liquid:lava> | <minecraft:blaze_powder>]);",
                "recipes.addShapeless(\"milky\", <minecraft:cake>, [<liquid:milk>]);",
                "recipes.addShapeless(\"none\", <minecraft:cake>, [<liquid:unknownstuff>]);",
                "recipes.addShapeless(\"tagged\", <minecraft:cake>, [<liquid:water>.withTag({x: 1})]);"));
        String oily = c.recipes.get("1.7.10/test/oily").json().toString();
        assertTrue(oily.contains("\"fluid\":\"fake:oil\",\"amount\":1000"), oily);
        // a liquid among alternatives: NeoForge's compound ingredient
        assertTrue(oily.contains("neoforge:compound") && oily.contains("minecraft:lava") && oily.contains("minecraft:blaze_powder"), oily);
        // no milk fluid: the milk bucket
        assertTrue(c.recipes.get("1.7.10/test/milky").json().toString().contains("minecraft:milk_bucket"), c.recipes.toString());
        assertNull(c.recipes.get("1.7.10/test/none"));
        assertTrue(c.errors.stream().anyMatch(e -> e.contains("unknown liquid unknownstuff")), c.errors.toString());
        assertTrue(c.recipes.get("1.7.10/test/tagged").json().toString().contains("minecraft:water"), c.recipes.toString());
        assertTrue(anyLoss(c, "data tag on a liquid ingredient"), c.losses.toString());
    }

    @Test
    void itemPropertiesAreCollectedAndTheStartupPassIsQuiet() {
        FakeHost host = new FakeHost();
        String source = String.join("\n",
                "<minecraft:stick>.maxStackSize = 16;",
                "<minecraft:shears>.maxDamage = 500;",
                "<minecraft:paper>.displayName = \"Parchment\";",
                "<minecraft:book>.setDisplayName(\"Tome\");",
                "<minecraft:stone>.hardness = 5;",
                "print(\"ran\");",
                "recipes.addShapeless(<minecraft:diamond>, [<minecraft:dirt>]);");
        ZenHarness.Loaded loaded = ZenHarness.load(host, Map.of("1.12.2/props.zs", source));
        ZenChanges c = loaded.run();
        assertEquals(List.of(), c.errors);
        assertEquals(List.of("maxStackSize", "maxDamage", "displayName", "displayName"),
                c.properties.stream().map(ZenChanges.Property::property).toList());
        assertEquals(500, ((Number) Z.norm(c.properties.get(1).value())).intValue());
        assertEquals("Tome", c.properties.get(3).value());
        // the game's own stone keeps its hardness: a loss with its reason
        assertTrue(anyLoss(c, "hardness assignment on a vanilla or native block"), c.losses.toString());
        assertFalse(anyLoss(c, "maxStackSize") || anyLoss(c, "displayName"), c.losses.toString());
        int logged = host.log.size();
        ZenChanges quiet = loaded.zen().runQuiet(loaded.cx());
        assertEquals(4, quiet.properties.size());
        assertEquals(logged, host.log.size(), "the startup pass logs nothing: " + host.log);
    }

    @Test
    void liquidTooltipsOreFuelsAndLanguageEntriesAreKept() {
        ZenChanges c = ZenHarness.run(new FakeHost(), "1.12.2", String.join("\n",
                "<liquid:water>.addTooltip(\"wet\");",
                "furnace.setFuel(<ore:plankWood>, 300);",
                "game.setLocalization(\"item.apple.name\", \"Red Apple\");",
                "game.setLocalization(\"de_DE\", \"tile.x.name\", \"X\");"));
        assertEquals(List.of(), c.errors);
        assertEquals(List.of(), c.losses.keySet().stream().toList(), c.losses.toString());
        // the liquid's tooltip is on every container holding it: the liquid ingredient form
        assertEquals(1, c.tooltips.size());
        assertTrue(c.tooltips.get(0).ingredient().toString().contains("\"fluid\":\"minecraft:water\""), c.tooltips.get(0).ingredient().toString());
        assertEquals("wet", c.tooltips.get(0).text());
        // the ore entry has no items here: its tag carries the fuel
        assertEquals(300, c.fuels.get("#" + new FakeHost().oreTag("plankWood")), c.fuels.toString());
        assertEquals(List.of(new ZenChanges.Lang(null, "item.apple.name", "Red Apple"), new ZenChanges.Lang("de_de", "tile.x.name", "X")), c.languages);
    }

    @Test
    void blockAndFluidPropertiesOfLegacyHostedOnesAreKept() {
        ZenChanges c = ZenHarness.run(new FakeHost(), "1.12.2", String.join("\n",
                "<somemod:machine>.hardness = 8;",
                "<liquid:pyrotheum>.definition.temperature = 4000;",
                "<liquid:oil>.density = 900;",
                "<liquid:lava>.definition.temperature = 2000;",
                "<minecraft:obsidian>.hardness = 1;"));
        assertEquals(List.of(), c.errors);
        assertEquals(List.of("block:somemod:machine:hardness", "fluid:pyrotheum:temperature", "fluid:oil:density"),
                c.legacyProperties.stream().map(p -> p.kind() + ":" + p.name() + ":" + p.property()).toList());
        assertEquals(4000, ((Number) Z.norm(c.legacyProperties.get(1).value())).intValue());
        // the game's own lava and obsidian keep what they were built with
        assertTrue(anyLoss(c, "ILiquidStack.temperature assignment on a vanilla or native fluid"), c.losses.toString());
        assertTrue(anyLoss(c, "hardness assignment on a vanilla or native block"), c.losses.toString());
        assertEquals(2, c.losses.size(), c.losses.toString());
    }

    @Test
    void tooltipsAreRecordedWithTheirStacks() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "<minecraft:stick>.addTooltip(\"\\u00a7aGreen line\");",
                "<minecraft:paper>.withTag({display: {Name: \"Map\"}}).addShiftTooltip(\"Details\", \"Hold shift\");",
                "<minecraft:stone>.clearTooltip(true);",
                "<minecraft:dirt>.removeTooltip(\"^Mined\");",
                "<minecraft:apple>.addAdvancedTooltip(function(item) { return \"x\"; });",
                "<liquid:water>.addTooltip(\"wet\");"));
        assertEquals(List.of(), c.errors);
        assertEquals(6, c.tooltips.size(), c.tooltips.toString());
        ZenChanges.Tooltip t0 = c.tooltips.get(0);
        assertEquals("addTooltip", t0.kind());
        assertEquals("§aGreen line", t0.text());
        assertEquals("{\"item\":\"minecraft:stick\"}", t0.ingredient().toString());
        ZenChanges.Tooltip t1 = c.tooltips.get(1);
        assertEquals("Hold shift", t1.info());
        assertTrue(t1.ingredient().toString().contains("neoforge:components"), t1.ingredient().toString());
        assertEquals("leaveName", c.tooltips.get(2).info());
        assertEquals("^Mined", c.tooltips.get(3).text());
        // a function's line: its key, answered by the client's own run of the scripts
        assertEquals("addAdvancedTooltip", c.tooltips.get(4).kind());
        assertEquals("1.12.2/test.zs#1", c.tooltips.get(4).text());
        assertFalse(anyLoss(c, "addAdvancedTooltip"), c.losses.toString());
        // the liquid's line: on every container holding it
        assertEquals("{\"type\":\"legacyconnector:script\",\"fluid\":\"minecraft:water\",\"amount\":1}", c.tooltips.get(5).ingredient().toString());
        assertFalse(anyLoss(c, "ILiquidStack.addTooltip"), c.losses.toString());
        var entries = c.tooltipEntries();
        var decoded = org.kylebeep.legacyconnector.core.scripts.ScriptTooltips.decode(
                org.kylebeep.legacyconnector.core.scripts.ScriptTooltips.encode(entries));
        assertEquals(entries, decoded);
    }

    @Test
    void lootAndEntityDropChanges() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "vanilla.seeds.removeSeed(<minecraft:wheat_seeds>);",
                "vanilla.seeds.addSeed(<minecraft:pumpkin_seeds> % 10);",
                "vanilla.loot.removeChestLoot(\"dungeonChest\", <minecraft:saddle>);",
                "vanilla.loot.addChestLoot(\"dungeonChest\", <minecraft:diamond> % 20, 1, 3);",
                "vanilla.loot.addChestLoot(\"noSuchChest\", <minecraft:diamond> % 20, 1, 3);",
                "val deer = <entity:emberroot:deers>;",
                "deer.clearDrops();",
                "deer.addDrop(<minecraft:leather> % 50, 1, 2);",
                "<entity:minecraft:zombie>.removeDrop(<minecraft:rotten_flesh>);",
                "<entity:minecraft:zombie>.addPlayerOnlyDrop(<minecraft:emerald>, 1, 1);",
                "<entity:minecraft:pig>.addDropFunction(function(entity, source) { return null; });"));
        assertEquals(1, c.errors.size(), c.errors.toString());
        assertTrue(c.errors.get(0).contains("noSuchChest"), c.errors.toString());
        assertEquals(4, c.loot.size(), c.loot.toString());
        ZenChanges.Loot remove = c.loot.get(0);
        assertEquals(ZVanilla.GRASS, remove.tables());
        assertEquals(List.of("minecraft:wheat_seeds"), remove.remove());
        ZenChanges.Loot seed = c.loot.get(1);
        assertEquals("minecraft:pumpkin_seeds", seed.addItem());
        assertEquals(0.0625f, seed.chance(), 1e-6f); // 1/8 * 10 / (10 + 10)
        ZenChanges.Loot chest = c.loot.get(3);
        assertEquals(List.of("minecraft:chests/simple_dungeon"), chest.tables());
        assertEquals(1, chest.min());
        assertEquals(3, chest.max());
        assertEquals((float) Math.min(1.0, 8.0 * 20 / 120.0), chest.chance(), 1e-6f);
        Map<String, JsonObject> modifiers = c.lootModifiers();
        assertEquals(4, modifiers.size());
        JsonObject first = modifiers.get("scripts/0");
        assertEquals("legacyconnector:script_loot", first.get("type").getAsString());
        assertTrue(first.has("conditions") && first.getAsJsonArray("remove").size() == 1, first.toString());
        assertEquals(List.of("emberroot:deers:clear", "emberroot:deers:add", "minecraft:zombie:remove", "minecraft:zombie:addPlayer",
                        "minecraft:pig:function"),
                c.drops.stream().map(d -> d.entity() + ":" + d.kind()).toList());
        assertEquals(0.5f, c.drops.get(1).chance(), 1e-6f);
        assertEquals(2, c.drops.get(1).max());
        assertFalse(anyLoss(c, "addDropFunction"), c.losses.toString());
        assertEquals("drop", c.functions.get(c.drops.get(4).item()).kind());
        assertEquals("minecraft:leather", c.dropChanges().get(1).item());
        assertFalse(c.unresolved.keySet().stream().anyMatch(k -> k.contains("bracket") || k.contains("vanilla")), c.unresolved.toString());
    }

    @Test
    void enchantmentsAndOreDictIteration() {
        FakeHost host = new FakeHost();
        host.ores.put("ingotTin", List.of(new ZenHost.ItemRef("othermod:tin_ingot", 0)));
        host.ores.put("gemRuby", List.of(new ZenHost.ItemRef("othermod:ruby", 0)));
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "val looting = <enchantment:minecraft:looting>;",
                "print(looting.id);",
                "print(looting == <enchantment:minecraft:looting>);",
                "print(looting == <enchantment:minecraft:sharpness>);",
                "val tag = <enchantment:minecraft:sharpness>.makeEnchantment(3).makeTag();",
                "print(tag.ench[0].id);",
                "print(tag.ench[0].lvl);",
                "recipes.addShapeless(\"sharp\", <minecraft:diamond_sword>.withTag(tag), [<minecraft:iron_sword>]);",
                "for entry in oreDict { print(entry.name); }"));
        assertEquals(List.of(), c.errors);
        assertEquals(List.of("21", "true", "false", "16", "3", "gemRuby", "ingotTin"), host.printed());
        String sharp = c.recipes.get("1.12.2/test/sharp").json().toString();
        assertTrue(sharp.contains("\"ench\"") && sharp.contains("\"lvl\":3"), sharp);
        assertTrue(c.unresolved.isEmpty(), c.unresolved.toString());
    }
}
