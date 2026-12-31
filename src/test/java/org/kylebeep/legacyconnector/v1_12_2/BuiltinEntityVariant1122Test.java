package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * A blockstate "inventory" variant whose model is {@code builtin/entity}: ForgeBlockStateV1 read it as {@code block/builtin/entity}, which no
 * file or built-in alias answers, so ModelLoader.loadItemModels took the item's own model file. The layer wrote a model with that parent.
 */
class BuiltinEntityVariant1122Test {
    @Test
    void theItemKeepsItsOwnModelFile() {
        var file = JsonParser.parseString("{\"forge_marker\":1,\"defaults\":{\"model\":\"mod:screen\"},"
                + "\"variants\":{\"normal\":[{}],\"inventory\":[{\"model\":\"builtin/entity\"}]}}").getAsJsonObject();
        assertNull(Assets1122.itemModelOfVariant(file, "mod:screen", "inventory"));
    }
}
