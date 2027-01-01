package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class UrlPathsTest {
    @Test
    void aPlusSignInAFolderStays() {
        assertEquals("/C:/Instances/Legacy Connector + Legends/x.jar", UrlPaths.decode("/C:/Instances/Legacy%20Connector%20+%20Legends/x.jar"));
    }

    @Test
    void otherSignsAreDecoded() {
        assertEquals("/home/spiel/Bücher #1+2/x.jar", UrlPaths.decode("/home/spiel/B%C3%BCcher%20%231%2B2/x.jar"));
    }
}
