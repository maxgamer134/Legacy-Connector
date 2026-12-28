package org.kylebeep.legacyconnector.core.scripts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The modern forms legacy scripts use: legacy tags as NBT and components, remainder rules, the script ingredient, the shaped recipe with
 * remainders (its codec), and tooltip rules.
 */
class ScriptFormsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void legacyTagsAsNbt() {
        Map<String, Object> tag = new LinkedHashMap<>();
        tag.put("whole", 3.0);
        tag.put("frac", 0.5);
        tag.put("f", 2.5f);
        tag.put("s", (short) 7);
        tag.put("b", true);
        tag.put("list", List.of(1.0, 2.0));
        tag.put("nested", Map.of("Name", "x"));
        CompoundTag nbt = (CompoundTag) ScriptStacks.toNbt(tag);
        assertEquals(Tag.TAG_INT, nbt.get("whole").getId());
        assertEquals(Tag.TAG_DOUBLE, nbt.get("frac").getId());
        assertEquals(Tag.TAG_FLOAT, nbt.get("f").getId());
        assertEquals(Tag.TAG_SHORT, nbt.get("s").getId());
        assertEquals(Tag.TAG_BYTE, nbt.get("b").getId());
        assertEquals(2, ((ListTag) nbt.get("list")).size());
        assertEquals("x", nbt.getCompoundOrEmpty("nested").getStringOr("Name", ""));
    }

    @Test
    void taggedStackBecomesComponentsAndData() {
        Map<String, Object> tag = new LinkedHashMap<>();
        tag.put("display", Map.of("Name", "Edge"));
        tag.put("power", 3);
        // a version without a legacy registry: the modern item with the tag as custom data, the name as its component
        ScriptRecipeJson.TagForm form = ScriptStacks.tagged("modern", "minecraft:diamond_sword", 0, tag);
        assertTrue(form.result().has("minecraft:custom_name"), form.toString());
        assertTrue(form.result().has("minecraft:custom_data"), form.toString());
        assertTrue(form.match().has("minecraft:custom_name"), form.toString());
        assertFalse(form.match().has("minecraft:custom_data"), form.toString());
        assertTrue(form.data().contains("power") && !form.data().contains("display"), form.data());
        assertNull(ScriptStacks.tagged("modern", "nosuchmod:nothing", 0, tag));
        // every item has empty lore and enchantments by default: a tag without them keeps its keys as data
        Map<String, Object> plain = new LinkedHashMap<>();
        plain.put("ench", List.of(Map.of("id", (short) 16, "lvl", (short) 1)));
        plain.put("display", Map.of("Color", 5));
        ScriptRecipeJson.TagForm kept = ScriptStacks.tagged("modern", "minecraft:leather_helmet", 0, plain);
        // no world registries here: a vanilla enchantment id is written as the component by name (read later with the world's registries),
        // the rest stays data
        assertTrue(!kept.data().contains("ench") && kept.data().contains("Color"), kept.toString());
        assertEquals(1, kept.result().getAsJsonObject("minecraft:enchantments").getAsJsonObject("levels").get("minecraft:sharpness").getAsInt(), kept.toString());
        assertTrue(kept.match().has("minecraft:enchantments"), kept.toString());
        // an id no vanilla enchantment has (a mod's) cannot be named without its registry: the whole list stays data
        Map<String, Object> modded = new LinkedHashMap<>();
        modded.put("ench", List.of(Map.of("id", (short) 16, "lvl", (short) 1), Map.of("id", (short) 200, "lvl", (short) 2)));
        ScriptRecipeJson.TagForm data = ScriptStacks.tagged("modern", "minecraft:iron_sword", 0, modded);
        assertTrue(data.data().contains("ench") && !data.result().has("minecraft:enchantments"), data.toString());
    }

    @Test
    void remainderRules() {
        ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
        pick.setDamageValue(5);
        var keep = new ScriptCraftingRecipe.Rule(Ingredient.of(Items.DIAMOND_PICKAXE), "keep", 1, ItemStack.EMPTY);
        assertEquals(5, keep.remainder(pick).getDamageValue());
        var damage = new ScriptCraftingRecipe.Rule(Ingredient.of(Items.DIAMOND_PICKAXE), "damage", 2, ItemStack.EMPTY);
        assertEquals(7, damage.remainder(pick).getDamageValue());
        pick.setDamageValue(pick.getMaxDamage() - 1);
        assertTrue(damage.remainder(pick).isEmpty(), "used up at its maximum");
        var replace = new ScriptCraftingRecipe.Rule(Ingredient.of(Items.BUCKET), "replace", 1, new ItemStack(Items.LAVA_BUCKET));
        assertTrue(replace.remainder(new ItemStack(Items.BUCKET)).is(Items.LAVA_BUCKET));
        var none = new ScriptCraftingRecipe.Rule(Ingredient.of(Items.WATER_BUCKET), "none", 1, ItemStack.EMPTY);
        assertTrue(none.remainder(new ItemStack(Items.WATER_BUCKET)).isEmpty());
    }

    @Test
    void scriptIngredientDamageAndData() throws Exception {
        CompoundTag wanted = new CompoundTag();
        wanted.putInt("charge", 5);
        var ing = new ScriptIngredient(Optional.of(Ingredient.of(Items.IRON_SWORD)), Optional.empty(), 1, 3, 10, Optional.of(wanted.toString()), java.util.List.of());
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(4);
        assertFalse(ing.test(sword), "no custom data");
        CompoundTag data = wanted.copy();
        data.putString("other", "x");
        sword.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        assertTrue(ing.test(sword), "contains the wanted data, other keys allowed");
        sword.setDamageValue(2);
        assertFalse(ing.test(sword), "below min_damage");
        sword.setDamageValue(11);
        assertFalse(ing.test(sword), "above max_damage");
        assertFalse(ing.test(new ItemStack(Items.STONE_SWORD)));
        assertEquals(1, ing.items().count());
        assertTrue(ing.items().findFirst().orElseThrow().has(DataComponents.CUSTOM_DATA), "shown with the data it needs");
    }

    @Test
    void shapedRecipeWithRemaindersParses() {
        ScriptRecipeJson.Items items = new ScriptRecipeJson.Items() {
            @Override public String modernId(String name, int meta) { return name.indexOf(':') < 0 ? "minecraft:" + name : name; }
            @Override public net.minecraft.resources.Identifier tag(String ore) { return net.minecraft.resources.Identifier.parse("c:" + ore); }
        };
        var shears = new ScriptParser.Conditioned(new ScriptParser.Item("minecraft:shears", 0, 1), -1, -1, "keep", 0, null);
        JsonObject json = ScriptRecipeJson.shaped(items, new ScriptParser.Item("minecraft:string", 0, 4),
                List.of(new ScriptParser.ListV(List.of(shears, new ScriptParser.Item("minecraft:white_wool", 0, 1)))));
        assertEquals("legacyconnector:script_shaped", json.get("type").getAsString());
        var parsed = ScriptCraftingRecipe.Shaped.CODEC.codec().parse(JsonOps.INSTANCE, json);
        assertTrue(parsed.result().isPresent(), parsed.toString());
        var recipe = parsed.result().get();
        assertEquals(1, recipe.rules().size());
        assertEquals("keep", recipe.rules().get(0).kind());
        assertEquals(4, recipe.getResultItem(null).getCount());
    }

    @Test
    void recipeFunctionsParseAndFindTheirMarkedInputs() {
        // a 2x1 pattern "AB" whose second cell is marked: as it lies, and mirrored
        String json = "{\"type\":\"legacyconnector:script_shaped\",\"category\":\"misc\",\"pattern\":[\"AB\"],"
                + "\"key\":{\"A\":{\"item\":\"minecraft:dirt\"},\"B\":{\"item\":\"minecraft:stone\"}},"
                + "\"result\":{\"id\":\"minecraft:diamond\"},\"function\":\"1.12.2/x.zs#1\",\"marks\":{\"st\":1}}";
        var parsed = ScriptCraftingRecipe.Shaped.CODEC.codec().parse(JsonOps.INSTANCE, JsonParser.parseString(json));
        assertTrue(parsed.result().isPresent(), parsed.toString());
        var recipe = parsed.result().get();
        assertEquals("1.12.2/x.zs#1", recipe.functions().function());
        assertEquals(List.of(), recipe.rules());
        ItemStack dirt = new ItemStack(Items.DIRT);
        ItemStack stone = new ItemStack(Items.STONE);
        var plain = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, List.of(dirt, stone));
        assertEquals(Items.STONE, ScriptCraftingRecipe.markedShaped(recipe, recipe.functions().marks(), plain).get("st").getItem());
        var mirrored = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, List.of(stone, dirt));
        assertEquals(Items.STONE, ScriptCraftingRecipe.markedShaped(recipe, recipe.functions().marks(), mirrored).get("st").getItem());
        // shapeless: each marked ingredient takes the first stack it accepts
        var marked = ScriptCraftingRecipe.markedShapeless(List.of(Ingredient.of(Items.DIRT), Ingredient.of(Items.STONE)), Map.of("st", 1),
                net.minecraft.world.item.crafting.CraftingInput.of(2, 1, List.of(stone, dirt)));
        assertEquals(Items.STONE, marked.get("st").getItem());
        // without a runner the recipe's own result stands
        assertEquals(Items.DIAMOND, recipe.functions().result(new ItemStack(Items.DIAMOND), Map.of()).getItem());
    }

    @Test
    void tooltipFunctionLinesFollowThePlainOnes() {
        List<TooltipRules.Rule<String>> rules = List.of(
                new TooltipRules.Rule<>(s -> true, "addShiftAdvancedTooltip", "shown", "hint"),
                new TooltipRules.Rule<>(s -> true, "addAdvancedTooltip", "fn", null),
                new TooltipRules.Rule<>(s -> true, "addAdvancedTooltip", "none", null),
                new TooltipRules.Rule<>(s -> true, "addTooltip", "Plain", null));
        java.util.function.BiFunction<String, String, String> fns = (key, stack) -> key.equals("none") ? null : key + " of " + stack;
        List<Component> lines = new ArrayList<>(List.of(Component.literal("Stick")));
        TooltipRules.apply(rules, "stick", lines, false, fns);
        assertEquals(List.of("Stick", "Plain", "fn of stick", "hint of stick"), lines.stream().map(Component::getString).toList());
        lines = new ArrayList<>(List.of(Component.literal("Stick")));
        TooltipRules.apply(rules, "stick", lines, true, fns);
        assertEquals(List.of("Stick", "Plain", "fn of stick", "shown of stick"), lines.stream().map(Component::getString).toList());
    }

    @Test
    void tooltipRules() {
        List<TooltipRules.Rule<String>> rules = List.of(
                new TooltipRules.Rule<>(s -> s.equals("stick"), "addTooltip", "Line", null),
                new TooltipRules.Rule<>(s -> s.equals("stick"), "addShiftTooltip", "More", "Hold shift"),
                new TooltipRules.Rule<>(s -> s.equals("stick"), "removeTooltip", "^Old", null),
                new TooltipRules.Rule<>(s -> s.equals("stone"), "clearTooltip", null, "leaveName"));
        List<Component> lines = new ArrayList<>(List.of(Component.literal("Stick"), Component.literal("Old line"), Component.literal("Kept")));
        TooltipRules.apply(rules, "stick", lines, false);
        assertEquals(List.of("Stick", "Kept", "Line", "Hold shift"), lines.stream().map(Component::getString).toList());
        lines = new ArrayList<>(List.of(Component.literal("Stick")));
        TooltipRules.apply(rules, "stick", lines, true);
        assertEquals(List.of("Stick", "Line", "More"), lines.stream().map(Component::getString).toList());
        lines = new ArrayList<>(List.of(Component.literal("Stone"), Component.literal("x")));
        TooltipRules.apply(rules, "stone", lines, false);
        assertEquals(List.of("Stone"), lines.stream().map(Component::getString).toList());
    }

    @Test
    void tooltipTableRoundTrips() {
        var entries = List.of(new ScriptTooltips.Entry("{\"item\":\"minecraft:stick\"}", "addTooltip", "\u00a7aGreen", null),
                new ScriptTooltips.Entry("[{\"item\":\"minecraft:a\"},{\"tag\":\"c:b\"}]", "clearTooltip", null, "leaveName"));
        assertEquals(entries.stream().map(e -> JsonParser.parseString(e.ingredient())).toList(),
                ScriptTooltips.decode(ScriptTooltips.encode(entries)).stream().map(e -> JsonParser.parseString(e.ingredient())).toList());
        assertEquals("leaveName", ScriptTooltips.decode(ScriptTooltips.encode(entries)).get(1).info());
    }
}
