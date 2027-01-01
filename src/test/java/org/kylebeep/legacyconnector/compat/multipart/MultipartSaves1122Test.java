package org.kylebeep.legacyconnector.compat.multipart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import org.junit.jupiter.api.Test;

class MultipartSaves1122Test {
    @Test
    void aNameSavedWithOurPropertyIsReadOn() {
        var names = new HashMap<String, String>();
        MultipartSaves1122.renames(names::put);
        assertEquals("minecraft:gold_block", names.get("minecraft:gold_block[meta=0]"));
        assertEquals("minecraft:end_bricks", names.get("minecraft:end_bricks[meta=0]"));
        assertEquals(13 * 16, names.size());
    }

    /** Without the mod's registry beside it nothing is thrown into the loading. */
    @Test
    void aModWithoutThatListLoadsOn() {
        assertDoesNotThrow(() -> MultipartSaves1122.afterPostInit(MultipartSaves1122Test.class));
    }
}
