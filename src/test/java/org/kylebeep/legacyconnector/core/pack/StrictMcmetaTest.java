package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class StrictMcmetaTest {
    @Test
    void aCommaBeforeTheEndOfTheFramesIsDropped() {
        byte[] written = "{\"animation\": {\"frametime\": 1, \"frames\": [0, 1,\n]}}".getBytes(StandardCharsets.UTF_8);
        assertEquals("{\"animation\":{\"frametime\":1,\"frames\":[0,1]}}", new String(StrictMcmeta.of(written), StandardCharsets.UTF_8));
    }
}
