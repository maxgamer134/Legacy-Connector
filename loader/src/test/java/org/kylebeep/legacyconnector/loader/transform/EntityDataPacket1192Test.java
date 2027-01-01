package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/**
 * {@code ClientboundSetEntityDataPacket.getUnpackedData()} of 1.19.2 and older: the list's entries changed their class in 1.19.3 under the same erased type.
 * A member row renames a call before the call rows are asked, so a rename to {@code packedItems()} would hide the helper that answers the old entries.
 */
class EntityDataPacket1192Test {
    private static final String PACKET = "net/minecraft/network/protocol/game/ClientboundSetEntityDataPacket";

    @Test
    void theOldListIsAskedOfTheHelper() {
        Mc1201Tables t = Mc1201Tables.forSource("1.19.2");
        assertEquals("getUnpackedData", t.renamedMember(PACKET, "getUnpackedData", "()Ljava/util/List;"));
        Mc1201Tables.Call rule = t.calls.get(PACKET + ".getUnpackedData()Ljava/util/List;");
        assertNotNull(rule);
        assertEquals("org/kylebeep/legacyconnector/v1_19_2/migrate/EntityData1192", rule.helper());
        assertEquals("unpackedData", rule.helperName());
    }
}
