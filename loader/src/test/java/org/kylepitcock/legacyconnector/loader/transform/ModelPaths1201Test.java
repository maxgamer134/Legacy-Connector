package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Model texture paths with an empty segment name the file Forge's path file system found. */
class ModelPaths1201Test {
    @Test
    void emptySegmentsAreDropped() {
        String json = "{\"parent\":\"block/cube\",\"textures\":{\"0\":\"mod:/blocks/relay\",\"1\":\"mod:block//a///b\",\"particle\":\"mod:block/ok\"}}";
        assertEquals("{\"parent\":\"block/cube\",\"textures\":{\"0\":\"mod:blocks/relay\",\"1\":\"mod:block/a/b\",\"particle\":\"mod:block/ok\"}}",
                ModelPaths1201.normalize(json));
    }

    @Test
    void cleanModelsAndOtherFilesAreLeftAlone() {
        String json = "{\"textures\":{\"all\":\"mod:block/stone\"},\"credit\":\"see https://example.org/x\"}";
        assertSame(json, ModelPaths1201.normalize(json));
        assertEquals("/abs", ModelPaths1201.fix("/abs"));
        assertTrue(ModelPaths1201.isModel("assets/mod/models/block/relay.json"));
        assertFalse(ModelPaths1201.isModel("assets/mod/blockstates/relay.json"));
        assertFalse(ModelPaths1201.isModel("data/mod/recipes/relay.json"));
    }
}
