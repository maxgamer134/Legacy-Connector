package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import net.minecraft.SharedConstants;
import net.minecraft.WorldVersion;
import net.minecraft.DetectedVersion;
import org.junit.jupiter.api.Test;

/** GameVersion.getWorldVersion() of 1.19.2 code answers the world data version, never the network protocol. */
class WorldVersion1192Test {
    @Test
    void worldVersionIsTheDataVersion() {
        WorldVersion v = DetectedVersion.BUILT_IN;
        assertEquals(v.getDataVersion().getVersion(), Bridge1192.worldVersion(v));
        assertNotEquals(v.getProtocolVersion(), Bridge1192.worldVersion(v));
        assertEquals(SharedConstants.WORLD_VERSION, Bridge1192.worldVersion(v));
    }
}
