package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The entries a tag file lists under Forge's old {@code "optional"}. */
class OptionalTags1165Test {
    private static Map<String, byte[]> file(String path, String json) {
        return Map.of(path, json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theyAreEntriesThatMayBeMissing() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        var in = file("data/a_mod/tags/items/foods.json", "{\"replace\":false,\"values\":[\"a_mod:bun\"],\"optional\":[\"other:jam\",\"#other:jams\"],\"remove\":[\"a_mod:mud\"]}");
        var out = DataConverter1201.convertAll(OptionalTags1165.convertAll(in, stats), stats);
        assertEquals(JsonParser.parseString("{\"replace\":false,\"values\":[\"a_mod:bun\",{\"id\":\"other:jam\",\"required\":false},{\"id\":\"#other:jams\",\"required\":false}],"
                + "\"remove\":[\"a_mod:mud\"]}"), JsonParser.parseString(new String(out.get("data/a_mod/tags/item/foods.json"), StandardCharsets.UTF_8)));
    }

    /** No list, a file without values, a list Forge refused, and no tag file. */
    @Test
    void otherFilesAreLeftAlone() {
        for (var in : java.util.List.of(file("data/a_mod/tags/items/a.json", "{\"values\":[\"a_mod:optional\"]}"), file("data/a_mod/tags/items/a.json", "{\"optional\":[\"a:b\"]}"),
                file("data/a_mod/tags/items/a.json", "{\"values\":[],\"optional\":[{\"id\":\"a:b\"}]}"), file("data/a_mod/recipes/a.json", "{\"values\":[],\"optional\":[\"a:b\"]}"))) {
            assertSame(in, OptionalTags1165.convertAll(in, new DataConverter1201.Stats()));
        }
    }
}
