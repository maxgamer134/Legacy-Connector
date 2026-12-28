package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.WeightedBakedModel;
import org.junit.jupiter.api.Test;

/** The weighted alternatives of a variant whose models a mod's own loader makes (The Betweenlands' pebble piles: four turns, each with a part of its own). */
class LoaderAlternatives1122Test {
    private static IBakedModel model(String name) {
        return (IBakedModel) java.lang.reflect.Proxy.newProxyInstance(LoaderAlternatives1122Test.class.getClassLoader(), new Class<?>[] {IBakedModel.class},
                (self, method, args) -> switch (method.getName()) {
                    case "toString" -> name;
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> null;
                });
    }

    /** How often each model is picked over one round of the random's upper bits. */
    private static Map<IBakedModel, Integer> picks(IBakedModel model, int round) {
        Map<IBakedModel, Integer> out = new HashMap<>();
        for (int i = 0; i < round; i++) out.merge(((WeightedBakedModel) model).getRandomModel((long) i << 16), 1, Integer::sum);
        return out;
    }

    @Test
    void oneAlternativeIsDrawnAsItIs() {
        IBakedModel only = model("only");
        assertSame(only, CustomModels1122.weighted(List.of(new CustomModels1122.Weighted(List.of(only), 3))));
        assertNull(CustomModels1122.weighted(List.of()));
    }

    @Test
    void everyAlternativeIsDrawnByItsWeight() {
        IBakedModel a = model("a"), b = model("b");
        var picks = picks(CustomModels1122.weighted(List.of(new CustomModels1122.Weighted(List.of(a), 1), new CustomModels1122.Weighted(List.of(b), 3))), 4);
        assertEquals(1, picks.get(a));
        assertEquals(3, picks.get(b));
    }

    @Test
    void theEntriesOfAListPartShareTheWeightOfTheirAlternative() {
        IBakedModel a = model("a"), b1 = model("b1"), b2 = model("b2"), b3 = model("b3");
        var picks = picks(CustomModels1122.weighted(List.of(new CustomModels1122.Weighted(List.of(a), 1),
                new CustomModels1122.Weighted(List.of(b1, b2, b3), 1))), 6);
        assertEquals(3, picks.get(a));
        for (IBakedModel b : List.of(b1, b2, b3)) assertEquals(1, picks.get(b));
    }

    private static com.google.gson.JsonObject settings(String json) {
        return com.google.gson.JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    void aFileWithTheSameSettingsIsBakedOnce() {
        var bakes = new CustomModels1122.SharedBakes();
        int[] baked = {0};
        java.util.function.Supplier<IBakedModel> bake = () -> model("m" + baked[0]++);
        IBakedModel first = bakes.look("mod", "block/pile", settings("{\"y\":90,\"weight\":1}"), bake);
        assertSame(first, bakes.look("mod", "block/pile", settings("{\"y\":90,\"weight\":3}"), bake)); // the weight is no part of the model
        assertEquals(1, baked[0]);
        org.junit.jupiter.api.Assertions.assertNotSame(first, bakes.look("mod", "block/pile", settings("{\"y\":180}"), bake));
        org.junit.jupiter.api.Assertions.assertNotSame(first, bakes.look("mod", "block/other", settings("{\"y\":90}"), bake));
        assertEquals(3, baked[0]);
        int[] asked = {0};
        for (int i = 0; i < 2; i++) assertNull(bakes.look("mod", "block/broken", settings("{}"), () -> {
            asked[0]++;
            return null;
        }));
        assertEquals(1, asked[0]);
    }

    @Test
    void statesWithTheSameAlternativesShareTheirModel() {
        var bakes = new CustomModels1122.SharedBakes();
        IBakedModel a = model("a"), b = model("b");
        int[] made = {0};
        java.util.function.Supplier<legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel> make = () -> {
            made[0]++;
            return new Models1122.ModernView(a);
        };
        var once = List.of(new CustomModels1122.Weighted(List.of(a), 1), new CustomModels1122.Weighted(List.of(b), 3));
        var same = List.of(new CustomModels1122.Weighted(List.of(a), 1), new CustomModels1122.Weighted(List.of(b), 3));
        var otherWeight = List.of(new CustomModels1122.Weighted(List.of(a), 3), new CustomModels1122.Weighted(List.of(b), 3));
        assertSame(bakes.modern(once, make), bakes.modern(same, make));
        org.junit.jupiter.api.Assertions.assertNotSame(bakes.modern(once, make), bakes.modern(otherWeight, make));
        assertEquals(2, made[0]);
    }
}
