package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.recipe.PlacedInput;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;

/** A 1.7.10 shape with an empty left column or top row: what a recipe viewer lays out is what the recipe takes. */
class WholeShape1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Takes items in these slots of a 3x3 and nowhere else. */
    private record Slots(List<Integer> full) implements IRecipe {
        @Override
        public boolean matches(InventoryCrafting grid, World world) {
            if (grid.getSizeInventory() != 9) return false;
            for (int i = 0; i < 9; i++) if (full.contains(i) != (grid.getStackInSlot(i) != null)) return false;
            return true;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting grid) {
            return null;
        }

        @Override
        public int getRecipeSize() {
            return 9;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return null;
        }
    }

    private static LegacyShapedCraftingRecipe read(IRecipe legacy, String... rows) throws ReflectiveOperationException {
        var add = RecipeBridge.class.getDeclaredMethod("addCustom", IRecipe.class);
        add.setAccessible(true);
        JsonObject json = JsonParser.parseString("{'key':{'S':{'item':'minecraft:stick'}},'result':{'id':'minecraft:torch','count':1}}".replace('\'', '"')).getAsJsonObject();
        var pattern = new com.google.gson.JsonArray();
        for (String row : rows) pattern.add(row);
        json.add("pattern", pattern);
        json.addProperty("index", (Integer) add.invoke(null, legacy));
        return new LegacyShapedCraftingRecipe.Serializer().codec().codec().parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    /** As a recipe viewer's "+" does: the shape from the grid's upper left corner. */
    private static PlacedInput laid(LegacyShapedCraftingRecipe recipe) {
        List<Object> at = new ArrayList<>();
        for (int i = 0; i < recipe.getIngredients().size(); i++) {
            var items = recipe.getIngredients().get(i).getItems();
            if (items.length == 0) continue;
            at.add(i / recipe.getWidth() * 3 + i % recipe.getWidth());
            at.add((Item) items[0].getItem());
        }
        return PlacedInput.of(3, 3, at.toArray());
    }

    @Test
    void whatAViewerLaysOutIsTaken() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var left = read(new Slots(List.of(1, 4)), " S", " S");
        assertEquals(2, left.getWidth());
        assertTrue(left.matches(laid(left), level), "empty left column");
        var top = read(new Slots(List.of(4, 8)), "   ", " S ", "  S");
        assertEquals(3, top.getHeight());
        assertTrue(top.matches(laid(top), level), "empty top row");
        assertFalse(top.matches(PlacedInput.of(3, 3, 0, net.minecraft.world.item.Items.STICK, 4, net.minecraft.world.item.Items.STICK), level), "one step up");
    }

    /** The shape is written as it was read, and one that fills its rows and columns is the game's own. */
    @Test
    void theJsonStaysTheSame() throws Exception {
        var codec = org.kylebeep.legacyconnector.core.recipe.WholeShape.MAP_CODEC.codec();
        for (String rows : List.of("[' S',' S']", "['S ','SS']", "['S']")) {
            var json = JsonParser.parseString(("{'key':{'S':{'item':'minecraft:stick'}},'pattern':" + rows + "}").replace('\'', '"'));
            assertEquals(json, codec.encodeStart(JsonOps.INSTANCE, codec.parse(JsonOps.INSTANCE, json).getOrThrow()).getOrThrow());
        }
        var unknown = JsonParser.parseString("{'key':{},'pattern':[' S']}".replace('\'', '"'));
        assertTrue(codec.parse(JsonOps.INSTANCE, unknown).error().isPresent());
    }
}
