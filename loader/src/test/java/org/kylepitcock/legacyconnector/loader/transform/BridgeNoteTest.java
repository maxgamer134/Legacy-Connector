package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;

/** The bridge-method report line names the version the tables came from; a 1.11.2 jar (hosted as 1.12.2, which forwards to nothing) must not throw. */
class BridgeNoteTest {
    @Test
    void sourceVersionHostedAs1122() {
        assertEquals("3 bridge method(s)/call(s) from 1.11.2 method signatures to their 1.12.2 shape",
                LegacyJarTransformer.bridgeNote(3, LegacyVersion.V1_12_2, LegacyVersion.V1_11_2));
    }

    @Test
    void forwardLayerVersion() {
        assertEquals("1 bridge method(s)/call(s) from 1.6.4 method signatures to their 1.7.10 shape",
                LegacyJarTransformer.bridgeNote(1, LegacyVersion.V1_6_4, null));
    }

    @Test
    void versionWithItsOwnShim() {
        assertEquals("2 bridge method(s)/call(s) from 1.12.2 method signatures to their 1.12.2 shape",
                LegacyJarTransformer.bridgeNote(2, LegacyVersion.V1_12_2, null));
    }
}
