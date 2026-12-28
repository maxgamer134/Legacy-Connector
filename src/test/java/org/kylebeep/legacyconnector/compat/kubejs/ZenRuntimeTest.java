package org.kylebeep.legacyconnector.compat.kubejs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.kubejs.ZenHarness.FakeHost;

/**
 * Translated ZenScript run in Rhino against the real {@link LegacyZen} runtime ({@link ZenHarness}): recipes, removals, ore dictionary
 * edits, fuels, add-on classes, number semantics and the file directives.
 */
class ZenRuntimeTest {

    private static JsonObject only(ZenChanges c) {
        assertEquals(1, c.recipes.size(), "recipes: " + c.recipes.keySet() + " errors " + c.errors);
        return c.recipes.values().iterator().next().json();
    }

    @Test
    void shapedShapelessAndFurnace() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "recipes.addShaped(\"torch_plus\", <minecraft:torch> * 8, [[<minecraft:coal>], [<ore:stickWood>]]);",
                "recipes.addShapeless(<minecraft:diamond>, [<minecraft:dirt>, <minecraft:dirt:1>, <ore:gemEmerald>]);",
                "furnace.addRecipe(<minecraft:gold_ingot>, <minecraft:iron_ingot>, 0.5);",
                "furnace.setFuel(<minecraft:stick>, 400);"));
        assertEquals(List.of(), c.errors);
        assertEquals(3, c.recipes.size(), c.recipes.keySet().toString());
        ZenChanges.Recipe shaped = c.recipes.get("1.12.2/test/torch_plus");
        assertTrue(shaped != null, c.recipes.keySet().toString());
        JsonObject j = shaped.json();
        assertEquals("minecraft:crafting_shaped", j.get("type").getAsString());
        assertEquals("minecraft:torch", j.getAsJsonObject("result").get("id").getAsString());
        assertEquals(8, j.getAsJsonObject("result").get("count").getAsInt());
        assertTrue(j.toString().contains("c:stick_wood"), j.toString());
        String shapeless = c.recipes.values().stream().map(r -> r.json().toString()).filter(s -> s.contains("crafting_shapeless"))
                .findFirst().orElseThrow();
        assertTrue(shapeless.contains("minecraft:dirt_1") && shapeless.contains("c:gem_emerald"), shapeless);
        String smelting = c.recipes.values().stream().map(r -> r.json().toString()).filter(s -> s.contains("smelting")).findFirst()
                .orElseThrow();
        assertTrue(smelting.contains("minecraft:iron_ingot") && smelting.contains("0.5"), smelting);
        assertEquals(Map.of("minecraft:stick", 400), c.fuels);
    }

    @Test
    void removalsGoToTheRemovalSet() {
        FakeHost host = new FakeHost();
        host.mods.add("somemod");
        host.ores.put("ingotTin", List.of(new ZenHost.ItemRef("othermod:tin_ingot", 0)));
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "recipes.remove(<ore:ingotTin>);",
                "recipes.addShapeless(<minecraft:clay>, [<liquid:water> * 1000, <minecraft:dirt>]);",
                "recipes.remove(<minecraft:stick>);",
                "recipes.removeByRecipeName(\"minecraft:torch\");",
                "recipes.removeByMod(\"somemod\");",
                "furnace.remove(<minecraft:iron_ingot>);",
                "furnace.remove(<*>, <minecraft:cobblestone>);"));
        assertEquals(List.of(), c.errors);
        assertTrue(c.removals.outputsCrafting().contains("minecraft:stick"), c.removals.toString());
        assertTrue(c.removals.outputsCrafting().contains("othermod:tin_ingot"), c.removals.toString());
        // a liquid ingredient: any container holding it
        assertTrue(only(c).toString().contains("\"type\":\"legacyconnector:script\",\"fluid\":\"minecraft:water\",\"amount\":1000"),
                c.recipes.toString());
        assertTrue(c.removals.ids().contains(Identifier.parse("minecraft:torch")), c.removals.toString());
        assertTrue(c.removals.modsCrafting().contains("somemod"), c.removals.toString());
        assertTrue(c.removals.outputsSmelting().contains("minecraft:iron_ingot"), c.removals.toString());
        assertTrue(c.removals.inputsSmelting().contains("minecraft:cobblestone"), c.removals.toString());
    }

    @Test
    void oreDictEditsBecomeTagEdits() {
        FakeHost host = new FakeHost();
        host.ores.put("ingotCopper", List.of(new ZenHost.ItemRef("othermod:copper_ingot", 0)));
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "<ore:ingotCopper>.add(<minecraft:brick>);",
                "<ore:ingotCopper>.remove(<othermod:copper_ingot>);",
                "val ore = oreDict.gemRuby;",
                "ore.addAll(<ore:gemRed>);",
                "print(<ore:ingotCopper>.firstItem.definition.id);"));
        assertEquals(List.of(), c.errors);
        assertEquals(Set.of("minecraft:brick"), c.tagAdds.get("c:ingot_copper"));
        assertEquals(Set.of("othermod:copper_ingot"), c.tagRemoves.get("c:ingot_copper"));
        assertEquals(Set.of("#c:gem_red"), c.tagAdds.get("c:gem_ruby"));
        assertEquals(List.of("othermod:copper_ingot"), host.printed());
    }

    @Test
    void integerAndFloatArithmetic() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "print(7 / 2);",
                "print(7.0 / 2);",
                "print(7 / 2.0f);",
                "var x = 9;",
                "x /= 2;",
                "print(x);",
                "print(-7 / 2);",
                "print(7 % 3);",
                "val f as float = 3;",
                "print(f / 2);",
                "print(\"a\" ~ 1 ~ 2.5);",
                "print(5 & 3 | 8);"));
        assertEquals(List.of(), c.errors);
        assertEquals(List.of("3", "3.5", "3.5", "4", "-3", "1", "1.5", "a12.5", "9"), host.printed());
    }

    @Test
    void itemMembersAndOperators() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "val i = <minecraft:wool:3> * 4;",
                "print(i.amount);",
                "print(i.damage);",
                "print(i.displayName);",
                "print(i.definition.id);",
                "print(i.anyDamage().damage);",
                "print(i.withTag({display: {Name: \"x\"}}).tag.display.Name);",
                "print((<minecraft:wool> | <minecraft:stone>) in <minecraft:wool>);",
                "print(<ore:gemX> has <minecraft:stone>);",
                "print(loadedMods in \"minecraft\");",
                "print(loadedMods.minecraft.id);",
                "val m = i.marked(\"m\");",
                "print(m.mark);",
                "for k in 0 .. 3 { print(k); }",
                "val list = [1, 2] as int[];",
                "for idx, v in list { print(idx ~ \":\" ~ v); }",
                "print(isNull(null));",
                "print(max(2, 9));",
                "i.maxStackSize = 16;"));
        assertEquals(List.of(), c.errors, c.unresolved.toString());
        assertEquals(List.of("4", "3", "Display minecraft:wool", "minecraft:wool", "32767", "x", "true", "false", "true", "minecraft",
                "m", "0", "1", "2", "0:1", "1:2", "true", "9"), host.printed());
        assertEquals(1, c.properties.size(), c.properties.toString());
        assertEquals("maxStackSize", c.properties.get(0).property());
    }

    @Test
    void dataMethodsOnPlainValues() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "import crafttweaker.data.IData;",
                "val m = {a: \"x\", b: 2} as IData;",
                "print(m.asMap()[\"a\"]);",
                "print(m.memberGet(\"b\").asInt() + 1);",
                "print(\"s\".asString());"));
        assertEquals(List.of(), c.errors, c.unresolved.toString());
        assertEquals(List.of("x", "3", "s"), host.printed());
    }

    @Test
    void arraysAreWritableInsideFunctions() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "function bump(a as int[], n as int) as void { a[n] = a[n] + 1; }",
                "val arr = [1, 2, 3] as int[];",
                "bump(arr, 1);",
                "print(arr[1]);",
                "val nested = {x: [5, 6]} as int[][string];",
                "for k, v in nested { bump(v, 0); print(v[0]); }"));
        assertEquals(List.of(), c.errors);
        assertEquals(List.of("3", "6"), host.printed());
    }

    @Test
    void directivesAndOrder() {
        FakeHost host = new FakeHost();
        Map<String, String> files = new LinkedHashMap<>();
        files.put("1.12.2/b.zs", "print(\"b\");");
        files.put("1.12.2/a.zs", "print(\"a\");");
        files.put("1.12.2/first.zs", "#priority 10\nprint(\"first\");");
        files.put("1.12.2/missing.zs", "#modloaded nosuchmod\nprint(\"missing\");");
        files.put("1.12.2/content.zs", "#loader contenttweaker\nprint(\"content\");");
        files.put("1.12.2/both.zs", "#loader crafttweaker contenttweaker\nprint(\"both\");");
        files.put("1.12.2/norun.zs", "#norun\nprint(\"norun\");");
        files.put("1.7.10/old.zs", "print(\"old\");");
        ZenChanges c = ZenHarness.run(host, files);
        assertEquals(List.of("first", "old", "a", "b", "both"), host.printed());
        assertEquals(Set.of("1.12.2/missing.zs", "1.12.2/content.zs", "1.12.2/norun.zs"), c.skipped.keySet());
    }

    @Test
    void staticsAndGlobalsAcrossFiles() {
        FakeHost host = new FakeHost();
        Map<String, String> files = new LinkedHashMap<>();
        files.put("1.12.2/lib/consts.zs", "#priority 5\nstatic size as int = 7;\nglobal shared as string = \"g\";\n"
                + "function twice(n as int) as int { return n * 2; }");
        files.put("1.12.2/use.zs", "print(scripts.lib.consts.size);\nprint(shared);\nprint(scripts.lib.consts.twice(4));");
        ZenChanges c = ZenHarness.run(host, files);
        assertEquals(List.of(), c.errors);
        assertEquals(List.of("7", "g", "8"), host.printed());
    }

    @Test
    void unknownItemsAreErrorsAndUnsupportedIsNullSafe() {
        FakeHost host = new FakeHost();
        ZenChanges c = ZenHarness.run(host, "1.12.2", String.join("\n",
                "import crafttweaker.item.IItemStack;",
                "import other.thing.IItemStack;",
                "recipes.addShapeless(<missing:thing>, [<minecraft:dirt>]);",
                "print(\"after\");",
                "print(mods.nosuch.Thing.call(1));",
                "print(\"end\");"));
        assertFalse(c.unsupported.isEmpty(), "the import clash is unsupported");
        assertTrue(c.recipes.isEmpty());
        assertTrue(c.errors.stream().anyMatch(e -> e.contains("missing:thing")), c.errors.toString());
        assertEquals(List.of("after", "", "end"), host.printed());
        assertTrue(c.unresolved.keySet().stream().anyMatch(k -> k.contains("mods.nosuch")), c.unresolved.toString());
    }

    @Test
    void addonClassesAreCalledWithLegacyTypesAndUndone() {
        ZenAddons.register("test", FakeAddon.class);
        FakeAddon.calls.clear();
        FakeHost host = new FakeHost();
        ZenHarness.Loaded loaded = ZenHarness.load(host, Map.of("test/x.zs", String.join("\n",
                "import mods.fake.Machine;",
                "Machine.add(\"name\", 3, 1.5);",
                "mods.fake.Machine.add(\"other\", 2.0, 7);",
                "print(Machine.count);",
                "Machine.many(\"a\", \"b\", \"c\");")));
        ZenChanges c = loaded.run();
        assertEquals(List.of(), c.errors, c.unresolved.toString());
        assertEquals(List.of("add name 3 1.5", "add other 2 7.0", "many 3"), FakeAddon.calls);
        assertEquals(List.of("2"), host.printed());
        assertEquals(1, c.calls.getOrDefault("mods.fake.Machine.add", 0) >= 2 ? 1 : 0, c.calls.toString());
    }

    /** A {@code mods.*} add-on class, as a legacy add-on registers it. */
    @ZenHarness.ZenClass("mods.fake.Machine")
    public static final class FakeAddon {
        static final java.util.List<String> calls = new java.util.ArrayList<>();

        @ZenHarness.ZenMethod
        public static void add(String name, int a, float b) {
            calls.add("add " + name + " " + a + " " + b);
        }

        @ZenHarness.ZenGetter("count")
        public static int count() {
            return calls.size();
        }

        @ZenHarness.ZenMethod
        public static void many(String... names) {
            calls.add("many " + names.length);
        }
    }
}
