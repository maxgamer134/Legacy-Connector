package org.kylebeep.legacyconnector.core.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge's shaped ore recipe with {@code setMirrored(false)} (1.7.10 and 1.12.2) is made one way round only; without it both ways, as the game's own. */
class OneWayRecipesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static JsonObject of1122(Boolean mirrored) throws ReflectiveOperationException {
        var r = new legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe((legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation) null,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND), "IB",
                'I', legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_INGOT, 'B', legacyconnector.v1_12_2.net.minecraft.init.Items.BONE);
        r.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("onewaytest", "r"));
        if (mirrored != null) r.setMirrored(mirrored);
        return written(r);
    }

    private static JsonObject written(legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe r) throws ReflectiveOperationException {
        var m = Class.forName("org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122").getDeclaredMethod("inPlace", legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe.class);
        m.setAccessible(true);
        byte[] json = (byte[]) m.invoke(null, r);
        assertNotNull(json);
        return JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static JsonObject of1710(Object... args) throws ReflectiveOperationException {
        return of1710(new legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe(
                new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.diamond), args));
    }

    private static JsonObject of1710(legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe r) throws ReflectiveOperationException {
        var bridge = org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge.class;
        var f = bridge.getDeclaredField("RECIPES");
        f.setAccessible(true);
        var specs = (List<?>) f.get(null);
        org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge.addLegacyRecipe(r);
        Object spec = specs.remove(specs.size() - 1);
        var m = bridge.getDeclaredMethod("shaped", spec.getClass());
        m.setAccessible(true);
        return (JsonObject) m.invoke(null, spec);
    }

    private static void made(JsonObject json, boolean mirroredToo) {
        boolean strict = json.get("type").getAsString().equals(StrictShapedRecipe.TYPE);
        ShapedRecipe recipe = strict ? StrictShapedRecipe.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow()
                : RecipeSerializer.SHAPED_RECIPE.codec().codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        ItemStack iron = new ItemStack(Items.IRON_INGOT), bone = new ItemStack(Items.BONE);
        assertEquals(true, recipe.matches(CraftingInput.of(2, 1, List.of(iron, bone)), null), json.toString());
        assertEquals(mirroredToo, recipe.matches(CraftingInput.of(2, 1, List.of(bone, iron)), null), json.toString());
    }

    @Test
    void recipeFilesOf1122() throws ReflectiveOperationException {
        var mod = new legacyconnector.v1_12_2.net.minecraftforge.common.crafting.JsonContext("onewaytest");
        for (String mirrored : List.of("", "\"mirrored\": true,", "\"mirrored\": false,")) {
            for (String type : List.of("forge:ore_shaped", "minecraft:crafting_shaped")) {
                var r = legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper.getRecipe(JsonParser.parseString("{\"type\": \"" + type + "\", " + mirrored
                        + "\"pattern\": [\"IB\"], \"key\": {\"I\": {\"item\": \"minecraft:iron_ingot\"}, \"B\": {\"item\": \"minecraft:bone\"}},"
                        + "\"result\": {\"item\": \"minecraft:diamond\"}}").getAsJsonObject(), mod);
                r.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("onewaytest", "f"));
                // the game's own type never read the word
                made(written(r), !mirrored.contains("false") || type.startsWith("minecraft:"));
            }
        }
    }

    @Test
    void recipesOf1122() throws ReflectiveOperationException {
        made(of1122(null), true);
        made(of1122(true), true);
        made(of1122(false), false);
    }

    @Test
    void recipesOf1710() throws ReflectiveOperationException {
        Object iron = legacyconnector.v1_7_10.net.minecraft.init.Items.iron_ingot, bone = legacyconnector.v1_7_10.net.minecraft.init.Items.bone;
        made(of1710("IB", 'I', iron, 'B', bone), true);
        made(of1710(false, "IB", 'I', iron, 'B', bone), false);
        made(of1710(false, new Object[] {"IB", 'I', iron, 'B', bone}), false);
        made(of1710(new legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe(
                new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.diamond), "IB", 'I', iron, 'B', bone).setMirrored(false)), false);
    }
}
