package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ForgeModelLoaderTest {
    private static String run(String json) {
        return new String(LegacyResourceConverter.dropForgeModelLoader(json.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
    }

    @Test
    void loaderKeyIgnoredByTheOldGameIsDropped() {
        String out = run("{\"loader\":\"forge:obj\",\"model\":\"m:models/block/x.obj\",\"textures\":{\"a\":\"m:blocks/t\"}}");
        assertFalse(out.contains("loader"), out);
        assertFalse(out.contains(".obj"), out);
        assertTrue(out.contains("\"particle\":\"m:blocks/t\""), out);
    }

    /** 1.12.2 had no loader key: a mod's own code reads it from the text that is kept, and the game would refuse the whole file for a name it does not know. */
    @Test
    void aLoaderNameOfAModIsDroppedAndTheRestStays() {
        String out = run("{\"loader\":\"somemod:model\",\"type\":\"connecting\",\"parent\":\"block/cube\",\"textures\":{\"all\":\"m:blocks/t\"}}");
        assertFalse(out.contains("loader"), out);
        assertTrue(out.contains("\"parent\":\"block/cube\""), out);
        assertTrue(out.contains("m:blocks/t"), out);
    }

    @Test
    void otherModelsAreUntouched() {
        String in = "{\"parent\":\"block/cube_all\",\"textures\":{\"all\":\"m:blocks/t\"}}";
        assertEquals(in, run(in));
        String other = "{\"loader\":\"neoforge:obj\"}";
        assertEquals(other, run(other));
    }
}
