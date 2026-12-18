package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** 1.20.1's SpellParticle.MobProvider and AmbientMobProvider, gone in 1.21.1, are the layer's stand-ins. */
class SpellParticleProviders1201Test {
    @Test
    void theRemovedProvidersHaveStandIns() throws Exception {
        String table;
        try (var in = ForwardStage.D_1201.open("mc-classes.tsv")) {
            table = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String p : new String[] {"MobProvider", "AmbientMobProvider"}) {
            assertTrue(table.contains("net/minecraft/client/particle/SpellParticle$" + p
                    + "\torg/kylepitcock/legacyconnector/v1_20_1/migrate/LegacySpellParticle$" + p), p);
        }
    }
}
