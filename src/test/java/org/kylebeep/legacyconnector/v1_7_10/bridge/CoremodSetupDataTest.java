package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The map FML 7.10 hands a coremod's setup class: the name of the SRG data is never null there. */
class CoremodSetupDataTest {
    @Test
    void theSetupClassGetsItsFiveKeys() {
        var data = CoreModPlugins.hookData(new File("game"), CoremodSetupDataTest.class, "loader");
        assertEquals(Set.of("runtimeDeobfuscationEnabled", "mcLocation", "classLoader", "coremodLocation", "deobfuscationFileName"), data.keySet());
        assertEquals("/deobfuscation_data-1.7.10.lzma", data.get("deobfuscationFileName"));
    }
}
