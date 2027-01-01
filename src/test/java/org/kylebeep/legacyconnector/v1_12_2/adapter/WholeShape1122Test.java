package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 shape with rules of its own keeps its empty left column, so a recipe viewer lays it out where it was registered. */
class WholeShape1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theEmptyColumnIsShown() {
        var json = JsonParser.parseString("{'key':{'S':{'item':'minecraft:stick'}},'pattern':[' S',' S'],'result':{'id':'minecraft:torch','count':1},'legacy':'a:b'}".replace('\'', '"'));
        var recipe = new LegacyRecipes1122.ShapedSerializer().codec().codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(2, recipe.getWidth());
        assertTrue(recipe.getIngredients().get(0).isEmpty());
        assertEquals(1, recipe.getIngredients().get(3).getItems().length);
    }
}
