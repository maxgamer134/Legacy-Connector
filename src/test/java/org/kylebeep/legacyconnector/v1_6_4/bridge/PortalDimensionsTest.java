package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.net.minecraft.world.Teleporter;
import org.junit.jupiter.api.Test;

class PortalDimensionsTest {
    /** As the linker leaves a 1.0 teleporter: its {@code super()} passes no world. */
    static class ModTeleporter extends Teleporter {
        ModTeleporter() {
            super(null);
        }
    }

    static class NeedsAWorld extends Teleporter {
        NeedsAWorld(Object world) {
            super(null);
        }
    }

    @Test
    void theModsTeleporterIsMadeAnew() {
        assertInstanceOf(ModTeleporter.class, PortalDimensions.teleporter(ModTeleporter.class));
        assertNull(PortalDimensions.teleporter(null));
        assertNull(PortalDimensions.teleporter(Teleporter.class), "the game's built a nether portal, which leads to the nether");
        assertNull(PortalDimensions.teleporter(String.class));
        assertNull(PortalDimensions.teleporter(NeedsAWorld.class));
    }

    static class WoodProvider extends legacyconnector.v1_7_10.net.minecraft.world.WorldProvider {
        @Override
        public String getDimensionName() {
            return "Wood";
        }
    }

    /** 1.1's Twilight Forest wrote its teleporter into the server's journey for both directions; every other journey keeps the game's way. */
    @Test
    void aDimensionsOwnTeleporterServesTheWayThereAndBack() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        int id = 4711;
        try {
            PortalDimensions.register(id, WoodProvider.class, ModTeleporter.class);
            assertInstanceOf(ModTeleporter.class, PortalDimensions.between(0, id));
            assertInstanceOf(ModTeleporter.class, PortalDimensions.between(id, 0));
            assertNull(PortalDimensions.between(0, -1));
            PortalDimensions.register(0, WoodProvider.class, ModTeleporter.class);
            assertNull(PortalDimensions.between(0, -1), "the game's own dimensions stay the game's");
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.unregisterDimension(id);
        }
    }
}
