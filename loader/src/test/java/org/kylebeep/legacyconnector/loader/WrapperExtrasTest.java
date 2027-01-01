package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.kylebeep.legacyconnector.loader.StandInArchives.cls;
import static org.kylebeep.legacyconnector.loader.StandInArchives.text;
import static org.kylebeep.legacyconnector.loader.StandInArchives.write;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What a wrapper download carries beside its mod ({@link WrapperExtras}). */
class WrapperExtrasTest {
    @Test
    void theFilesOfTheResourcesFolderAreCounted(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("mods/x.zip", new byte[0]);
        f.put("resources/mod/sound/a.ogg", text("a"));
        f.put("minecraft/Resources/mod/sound/b.ogg", text("b"));
        f.put("deep/down/resources/c.ogg", text("c"));
        assertEquals(2, WrapperExtras.resourceFiles(write(dir.resolve("w.zip"), f)));
        assertEquals(0, WrapperExtras.resourceFiles(write(dir.resolve("v.zip"), Map.of("mods/x.zip", new byte[0]))));
    }

    @Test
    void theFoldersOfLooseClassesAreNamed(@TempDir Path dir) throws IOException {
        Path outer = write(dir.resolve("w.zip"), Map.of("jar patch/a.class", cls("a", "java/lang/Object"), "mods/x.zip", new byte[0]));
        assertEquals(List.of("jar patch/ (1 classes)"), WrapperExtras.classFolders(outer));
    }
}
