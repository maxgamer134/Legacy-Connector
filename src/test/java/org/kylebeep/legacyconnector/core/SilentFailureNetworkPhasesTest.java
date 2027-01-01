package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The network phase check: legacy channels are play-phase payloads; Forge's login wrapper, the back-port switches and a world's numbers belong to the configuration phase. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class SilentFailureNetworkPhasesTest {
    private static final ResourceLocation WRAPPER = ResourceLocation.fromNamespaceAndPath("legacyconnector", "login_wrapper");

    @Test
    void theLoginWrapperBelongsToTheConfigurationPhase() {
        assertTrue(SilentFailureChecks.configurationPayloadExpected("CONFIGURATION", WRAPPER));
    }

    @Test
    void theBackportSwitchesAreComparedInTheConfigurationPhase() {
        for (String path : new String[] {"backport_copies", "backport_copies_same"}) {
            var id = ResourceLocation.fromNamespaceAndPath("legacyconnector", path);
            assertTrue(SilentFailureChecks.configurationPayloadExpected("CONFIGURATION", id));
            assertFalse(SilentFailureChecks.configurationPayloadExpected("LOGIN", id));
        }
    }

    @Test
    void aWorldsNumbersReachTheClientInTheConfigurationPhase() {
        for (String path : new String[] {"numbers", "dimension_numbers", "world_type"}) {
            var id = ResourceLocation.fromNamespaceAndPath("legacyconnector", path);
            assertTrue(SilentFailureChecks.configurationPayloadExpected("CONFIGURATION", id));
            assertFalse(SilentFailureChecks.configurationPayloadExpected("LOGIN", id));
        }
    }

    @Test
    void anythingElseOutsideThePlayPhaseIsStillReported() {
        assertFalse(SilentFailureChecks.configurationPayloadExpected("LOGIN", WRAPPER));
        assertFalse(SilentFailureChecks.configurationPayloadExpected("CONFIGURATION", ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy")));
    }
}
