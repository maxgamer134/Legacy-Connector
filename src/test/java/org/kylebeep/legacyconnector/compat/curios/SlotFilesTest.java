package org.kylebeep.legacyconnector.compat.curios;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** Bauble mods of 1.7.10 and of 1.12.2 in one pack write the same slot files. */
class SlotFilesTest {
    private final Map<String, Supplier<byte[]>> out = new TreeMap<>();

    private String file(String id) {
        return new String(out.get("data/legacyconnector/curios/slots/" + id + ".json").get(), StandardCharsets.UTF_8);
    }

    @Test
    void theLargerNumberOfPlacesStays() {
        SlotFiles.put(out, "ring", 3, false);
        SlotFiles.put(out, "ring", 2, false);
        assertEquals("{\"size\":3}", file("ring"));
        SlotFiles.put(out, "ring", 4, false);
        assertEquals("{\"size\":4}", file("ring"));
    }

    @Test
    void aSlotOfAModsOwnKeepsWhatItTakes() {
        SlotFiles.put(out, "wings", 2, true);
        SlotFiles.put(out, "wings", 1, false);
        assertEquals("{\"size\":2,\"validators\":[\"curios:tag\"]}", file("wings"));
    }
}
