package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.forestry.api.recipes.ICentrifugeRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;

/** A centrifuge recipe of an old mod keeps the kinds of its products: an item with metadata it never lists has one modern item for all of them. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class CentrifugeProducts1710Test {
    private static OpenItemRegistry items;
    private static Item comb;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        items = OpenItemRegistry.open();
        org.kylebeep.legacyconnector.core.data.TestComponents.registerLegacyMeta();
        comb = new Item().setUnlocalizedName("centrifuge_products");
        legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry.registerItem(comb, "centrifuge_products");
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private record Recipe(ItemStack input, Map<ItemStack, Float> products) implements ICentrifugeRecipe {
        @Override public ItemStack getInput() { return input; }
        @Override public int getProcessingTime() { return 5; }
        @Override public Collection<ItemStack> getProducts(Random random) { return products.keySet(); }
        @Override public Map<ItemStack, Float> getAllProducts() { return products; }
    }

    @Test
    void theProductsKeepTheirKinds() {
        Map<ItemStack, Float> products = new LinkedHashMap<>();
        List<ItemStack> made = List.of(new ItemStack(comb, 2, 1), new ItemStack(comb, 1, 2), new ItemStack(comb, 1, 0));
        for (ItemStack s : made) products.put(s, 0.5F);
        JsonArray written = ForestryRecipes.centrifuge(new Recipe(new ItemStack(comb, 1, 3), products)).getAsJsonArray("products");
        assertEquals(3, written.size());
        for (int i = 0; i < made.size(); i++) {
            JsonObject whole = RecipeBridge.resultJson(made.get(i)).getAsJsonObject();
            JsonObject product = written.get(i).getAsJsonObject();
            assertEquals(whole.get("id"), product.get("item"));
            assertEquals(whole.get("components"), product.get("tag"), "kind " + made.get(i).getItemDamage());
            assertEquals(0.5F, product.get("chance").getAsFloat());
        }
        assertEquals(2, written.get(0).getAsJsonObject().get("count").getAsInt());
        assertEquals(3, java.util.stream.IntStream.range(0, 3).mapToObj(i -> written.get(i).getAsJsonObject().get("item") + "|" + written.get(i).getAsJsonObject().get("tag"))
                .distinct().count(), "three kinds stay three: " + written);
    }
}
