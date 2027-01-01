package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EarlierBuildTest {
    @Test
    void namesTheBuildBeforeAndTheCopy(@TempDir Path layer) throws Exception {
        assertEquals("", EarlierBuild.hint(layer, "Bees|Core", "1.7.10"));
        Files.writeString(layer.resolve("config-users.tsv"), "# note\nbeescore\t1.7.10\t1.12.2\there\nlamps\t1.7.10\t\taway\n");
        String said = EarlierBuild.hint(layer, "Bees|Core", "1.7.10");
        assertTrue(said.contains("Minecraft 1.12.2 build") && said.contains(".legacyconnector/config-before/1.12.2 "), said);
        assertEquals("", EarlierBuild.hint(layer, "Bees|Core", "1.12.2"), "the build that ran before itself");
        assertEquals("", EarlierBuild.hint(layer, "lamps", "1.7.10"));
        assertEquals("", EarlierBuild.hint(layer, "other", "1.7.10"));
    }

    @Test
    void aMissingClassIsNoMatterOfSettings() {
        assertEquals("", EarlierBuild.hint((LegacyModRecord) null, "postInit", new RuntimeException(new NoClassDefFoundError("a/B"))));
    }
}
