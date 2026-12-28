package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.client.WeightedVariants1122;

/** The looks of a state beyond the metadata: a list of weighted alternatives stays a choice (The Betweenlands' mud under water). */
class StateModelLooks1122Test {
    private static final Identifier BLOCK = Identifier.fromNamespaceAndPath("modx", "mud");

    private final Map<String, Supplier<byte[]>> out = new HashMap<>();

    private Identifier write(String... variants) {
        return Assets1122.stateModelFile(BLOCK, "state_0", java.util.Arrays.stream(variants).map(JsonParser::parseString).toList(), out);
    }

    private JsonObject file(String model) {
        Identifier at = Identifier.parse(model);
        return JsonParser.parseString(new String(out.get("assets/" + at.getNamespace() + "/models/" + at.getPath() + ".json").get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void everyAlternativeKeepsItsWeightAndItsTurn() {
        JsonObject json = file(write("[{\"model\":\"modx:block/weeds\",\"weight\":15},{\"model\":\"modx:block/mud\",\"weight\":100,\"y\":90},{\"model\":\"modx:block/mud\"}]").toString());
        assertEquals("legacyconnector:weighted1122", json.get("loader").getAsString());
        List<WeightedVariants1122.Alternative> looks = WeightedVariants1122.Loader.INSTANCE.read(json, null).alternatives();
        assertEquals(List.of(15, 100, 1), looks.stream().map(WeightedVariants1122.Alternative::weight).toList());
        assertEquals("modx:block/weeds", looks.get(0).model().toString());
        assertEquals("modx:block/mud", looks.get(2).model().toString());
        JsonObject turned = file(looks.get(1).model().toString());
        assertEquals("modx:block/mud", turned.get("model").getAsString());
        assertEquals(90, turned.get("y").getAsInt());
    }

    @Test
    void aListOfOneLookIsThatLook() {
        assertEquals("modx:block/mud", write("[{\"model\":\"modx:block/mud\",\"weight\":2},{\"model\":\"modx:block/mud\"}]").toString());
        assertEquals("modx:block/mud", write("[{\"model\":\"modx:block/mud\"}]").toString());
        assertEquals("modx:block/mud", write("{\"model\":\"modx:block/mud\"}").toString());
        assertTrue(out.isEmpty());
    }

    @Test
    void aListBesideAnotherPartIsOneChildOfTheComposite() {
        JsonObject json = file(write("[{\"model\":\"modx:block/a\"},{\"model\":\"modx:block/b\"}]", "{\"model\":\"modx:block/lid\"}").toString());
        JsonObject children = json.getAsJsonObject("children");
        assertEquals(2, children.size());
        JsonElement chosen = children.getAsJsonObject("part0").get("model");
        assertEquals("legacyconnector:weighted1122", file(chosen.getAsString()).get("loader").getAsString());
        assertEquals("modx:block/lid", children.getAsJsonObject("part1").get("model").getAsString());
    }

    @Test
    void theSameAlternativesAreWrittenOnce() {
        String list = "[{\"model\":\"modx:block/a\",\"y\":90},{\"model\":\"modx:block/b\"}]";
        assertEquals(write(list), write(list));
        assertEquals(2, out.size());
    }
}
