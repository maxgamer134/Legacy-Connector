package org.kylebeep.legacyconnector.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.fabric.v1_20_1.FabricIngredients;

/** The game's ingredient reader before 1.21 read the item or the tag and ignored a type beside it. */
class FabricIngredientTypeTest {
    private static JsonElement json(String text) {
        return JsonParser.parseString(text.replace('\'', '"'));
    }

    @Test
    void aTypeBesideAnItemOrATagIsIgnored() {
        assertEquals(json("{'tag':'c:tools/axes'}"), FabricIngredients.vanilla(json("{'type':'mod:tool','tag':'c:tools/axes'}")));
        assertEquals(json("[{'item':'minecraft:stick'},{'tag':'c:x'}]"),
                FabricIngredients.vanilla(json("[{'type':'mod:x','item':'minecraft:stick'},{'tag':'c:x'}]")));
    }

    @Test
    void anIngredientThatIsOnlyItsTypeStays() {
        JsonElement custom = json("{'type':'mod:own','value':1}");
        assertSame(custom, FabricIngredients.vanilla(custom));
    }
}
