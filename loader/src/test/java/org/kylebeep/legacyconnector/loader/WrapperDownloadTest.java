package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.kylebeep.legacyconnector.loader.StandInArchives.cls;
import static org.kylebeep.legacyconnector.loader.StandInArchives.mod;
import static org.kylebeep.legacyconnector.loader.StandInArchives.write;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** "Place in your 'mods' folder/x.jar" beside a folder of classes for the game's jar. Uses only what the locator had before. */
class WrapperDownloadTest {
    @Test
    void theModInTheFolderNamedWithAnApostropheIsTaken(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("Place in your '1.6.4-Forge(version).jar'/arf.class", cls("arf", "java/lang/Object"));
        f.put("Place in your 'mods' folder/Frost (1.6.4).jar", mod("mod_Frost"));
        Path nested = dir.resolve("nested");
        assertEquals(nested.resolve("Frost download-Frost (1.6.4).jar"), LegacyModLocator.packagedMod(write(dir.resolve("Frost download.zip"), f), nested));
    }
}
