package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A mod's own read of a file the converter changed gets the kept original. */
class KeptOriginals1122Test {
    @TempDir
    Path root;

    private void file(String path, String text) throws Exception {
        Path p = root.resolve(path);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
    }

    private String read(String path) throws Exception {
        Path p = SimpleReloadableResourceManager.findModResource(parts -> root.resolve(String.join("/", parts)), "m", path, path);
        return p == null ? null : Files.readString(p);
    }

    @Test
    void originalsOfBlockstatesAndModelsComeFirst() throws Exception {
        for (String path : new String[] {"blockstates/auto/frame.json", "models/block/frame.json"}) {
            file("assets/m/" + path, "converted");
            assertEquals("converted", read(path));
            file("legacyconnector_raw/assets/m/" + path, "original");
            assertEquals("original", read(path));
        }
        assertEquals(null, read("blockstates/none.json"));
    }
}
