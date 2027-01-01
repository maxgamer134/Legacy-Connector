package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's own reader of model files asks for a parent by the name its file gives, which is 1.12.2's. */
class OldVanillaModel1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static String parent(String path) {
        byte[] file = Assets1122.oldVanillaModel(path);
        assertNotNull(file, path);
        return JsonParser.parseString(new String(file, StandardCharsets.UTF_8)).getAsJsonObject().get("parent").getAsString();
    }

    @Test
    void aVanillaModelIsFoundByItsOldName() {
        assertEquals("minecraft:block/slab", parent("models/block/half_slab.json"));
        assertEquals("minecraft:block/slab_top", parent("models/block/upper_slab.json"));
        assertEquals("minecraft:block/grass_block", parent("models/block/grass.json"));
        assertNull(Assets1122.oldVanillaModel("models/block/slab.json"));
        assertNull(Assets1122.oldVanillaModel("textures/block/half_slab.png"));
    }
}
