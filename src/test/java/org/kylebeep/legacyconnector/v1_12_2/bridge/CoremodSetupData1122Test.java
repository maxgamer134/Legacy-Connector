package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The two maps FML 14.23.5 hands a coremod: the plugin's and its setup class's have different keys ({@code FMLPluginWrapper.injectIntoClassLoader}). */
class CoremodSetupData1122Test {
    private static final File GAME = new File("game"), JAR = new File("mod.jar");

    @Test
    void thePluginGetsItsFourKeys() {
        var data = CoreModPlugins1122.pluginData(GAME, JAR);
        assertEquals(Set.of("mcLocation", "coremodList", "runtimeDeobfuscationEnabled", "coremodLocation"), data.keySet());
        assertEquals(JAR, data.get("coremodLocation"));
        assertEquals(GAME, data.get("mcLocation"));
    }

    @Test
    void theSetupClassGetsItsFiveKeys() {
        Object loader = new Object();
        var data = CoreModPlugins1122.hookData(GAME, JAR, loader);
        assertEquals(Set.of("runtimeDeobfuscationEnabled", "mcLocation", "classLoader", "coremodLocation", "deobfuscationFileName"), data.keySet());
        assertEquals("/deobfuscation_data-1.12.2.lzma", data.get("deobfuscationFileName"));
        assertEquals(loader, data.get("classLoader"));
    }
}
