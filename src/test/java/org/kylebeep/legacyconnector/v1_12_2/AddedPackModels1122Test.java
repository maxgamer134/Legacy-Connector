package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** The game lists its models; one that only a pack made in code has is known by its name alone, so the generated pack has it. */
class AddedPackModels1122Test {
    private static final JsonObject MODEL = JsonParser.parseString("{\"parent\": \"block/cube_all\", \"textures\": {\"all\": \"Made1122:items/Lamp\"}}").getAsJsonObject();

    @Test
    void theGeneratedPackHasTheModel() {
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        var read = Assets1122.addedModel("made1122", "block/lamp", MODEL.deepCopy(), out);
        assertEquals("made1122:items/lamp", read.getAsJsonObject("textures").get("all").getAsString());
        assertEquals(read, JsonParser.parseString(new String(out.get("assets/made1122/models/block/lamp.json").get(), StandardCharsets.UTF_8)));
    }

    @Test
    void aModelItHasAlreadyStays() {
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        Supplier<byte[]> there = () -> new byte[0];
        out.put("assets/made1122/models/block/lamp.json", there);
        var json = MODEL.deepCopy();
        assertSame(json, Assets1122.addedModel("made1122", "block/lamp", json, out));
        assertSame(there, out.get("assets/made1122/models/block/lamp.json"));
    }
}
