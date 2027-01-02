package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_14_4.curios.CurioImc1144;

/** Slots 1.14 and 1.15 mods ask Curios for with its old message: Curios 9 passes the message over, so the layer writes the slot's type too. */
class CuriosOldSlotsTest {
    @Test
    void anOldMessagesSlotGetsATypeAndThePlayerHasIt() {
        new CurioImc1144("ring").setSize(2);
        new CurioImc1144("ring");
        new CurioImc1144("quiver").setEnabled(false);
        assertEquals(Map.of("ring", 2), CurioImc1144.slots());
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        CuriosSlots1201.contribute(out, Map.of(), mod -> false, CurioImc1144.slots());
        assertEquals("{\"size\":2}", new String(out.get("data/legacyconnector/curios/slots/ring.json").get(), StandardCharsets.UTF_8));
        assertTrue(new String(out.get("data/legacyconnector/curios/entities/registered_by_message.json").get(), StandardCharsets.UTF_8).contains("\"ring\""));
    }
}
