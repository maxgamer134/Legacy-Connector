package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Two layers that write the same tag file: the file of the pack holds what both put in and what either takes out. */
class TagFilesTogetherTest {
    private static byte[] bytes(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void whatOneOfThemTakesOutStaysOut() {
        var files = new GeneratedPack.TagFileMap();
        String tag = "data/minecraft/tags/worldgen/biome/has_structure/village_plains.json";
        files.put(tag, () -> bytes("{\"replace\":false,\"values\":[\"a:one\"],\"remove\":[\"minecraft:plains\"]}"));
        files.put(tag, () -> bytes("{\"values\":[\"b:two\",\"a:one\"],\"remove\":[\"minecraft:plains\",\"minecraft:meadow\"]}"));
        assertEquals("{\"replace\":false,\"values\":[\"a:one\",\"b:two\"],\"remove\":[\"minecraft:plains\",\"minecraft:meadow\"]}",
                new String(files.get(tag).get(), StandardCharsets.UTF_8));
    }
}
