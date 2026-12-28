package org.kylebeep.legacyconnector.v1_13_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A recipe condition of a 1.13.2 mod: a function from its JSON object to a yes or no, asked when the recipe is read. */
class Conditions1132Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aModsFunctionAnswersForItsRecipes() {
        Identifier id = Identifier.fromNamespaceAndPath("somemod", "enabled");
        List<JsonObject> asked = new ArrayList<>();
        boolean[] on = {true};
        ConditionSerializer1132 own = json -> {
            asked.add(json);
            return () -> on[0] && json.get("weapon").getAsString().equals("spear");
        };
        Conditions1132.register(id, own);

        MapCodec<ICondition> codec = CraftingHelper.conditionCodecOf(id);
        JsonObject written = JsonParser.parseString("{\"type\":\"somemod:enabled\",\"weapon\":\"spear\"}").getAsJsonObject();
        ICondition spear = codec.codec().parse(JsonOps.INSTANCE, written).getOrThrow();
        assertEquals(List.of(written), asked, "the function is handed the whole object");
        assertTrue(spear.test(ICondition.IContext.EMPTY));
        on[0] = false;
        assertFalse(spear.test(ICondition.IContext.EMPTY), "asked again each time");

        JsonObject back = codec.codec().encodeStart(JsonOps.INSTANCE, spear).getOrThrow().getAsJsonObject();
        assertEquals("spear", back.get("weapon").getAsString());
    }
}
