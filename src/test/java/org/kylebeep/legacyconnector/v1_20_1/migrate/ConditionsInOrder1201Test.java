package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.FalseCondition;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.TrueCondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A data file's conditions as Forge 1.20.1 tested them: one after the other, so the condition type of an absent mod is not read behind a mod_loaded that fails. */
class ConditionsInOrder1201Test {
    @BeforeAll
    static void types() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        register("lctest:no", FalseCondition.CODEC);
        register("lctest:yes", TrueCondition.CODEC);
        register(ConditionsInOrder1201.ID, ConditionsInOrder1201.CODEC);
    }

    private static void register(String id, com.mojang.serialization.MapCodec<? extends ICondition> codec) {
        Identifier key = Identifier.parse(id);
        if (!NeoForgeRegistries.CONDITION_SERIALIZERS.containsKey(key)) CraftingHelper.registerConditionCodec(key, codec);
        assertTrue(NeoForgeRegistries.CONDITION_SERIALIZERS.containsKey(key), id);
    }

    private static JsonObject file(String... types) {
        StringBuilder list = new StringBuilder();
        for (String t : types) list.append(list.isEmpty() ? "" : ",").append("{\"type\":\"").append(t).append("\"}");
        return JsonParser.parseString("{\"neoforge:value\":5,\"neoforge:conditions\":[{\"type\":\"legacyconnector:in_order\",\"conditions\":[" + list + "]}]}").getAsJsonObject();
    }

    private static boolean loaded(JsonElement file) {
        return ICondition.getConditionally(Codec.INT, JsonOps.INSTANCE, file).isPresent();
    }

    @Test
    void theFirstThatFailsEndsTheList() {
        assertFalse(loaded(file("lctest:no", "absent:module")));
        assertFalse(loaded(file("lctest:yes", "lctest:no", "absent:module")));
        assertTrue(loaded(file("lctest:yes", "lctest:yes")), "a file whose conditions hold is loaded");
        assertThrows(JsonParseException.class, () -> loaded(file("lctest:yes", "absent:module")), "one that is reached and unknown fails the file");
    }

    @Test
    void aModsOwnReaderTestsInOrderToo() {
        JsonObject json = JsonParser.parseString("{\"conditions\":[{\"type\":\"lctest:no\"},{\"type\":\"absent:module\"}]}").getAsJsonObject();
        assertFalse(CraftingHelper.processConditions(json, "conditions", ICondition.IContext.EMPTY));
    }

    @Test
    void onlyTheAnswerNullIsNoRecipe() {
        assertTrue(RecipeCompat.answeredNoRecipe(DataResult.error(() -> "The recipe serializer returned no recipe")));
        assertFalse(RecipeCompat.answeredNoRecipe(DataResult.error(() -> "Missing item")));
        assertFalse(RecipeCompat.answeredNoRecipe(DataResult.success(1)));
        assertEquals("legacyconnector:in_order", ConditionsInOrder1201.ID);
    }
}
