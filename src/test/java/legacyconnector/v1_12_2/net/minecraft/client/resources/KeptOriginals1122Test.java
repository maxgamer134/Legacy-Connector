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
        return read(path, false);
    }

    private String read(String path, boolean converted) throws Exception {
        Path p = SimpleReloadableResourceManager.findModResource(parts -> root.resolve(String.join("/", parts)), "m", path, path, converted);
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

    /** A file the loader rewrote for the game is the mod's own text to the mod; the layer's own reading of models wants the game's. */
    @Test
    void theModReadsWhatItWroteAndTheLayerWhatTheGameReads() throws Exception {
        for (String path : new String[] {"blockstates/log.json", "models/item/rod.json", "textures/items/rod.png.mcmeta"}) {
            file("assets/m/" + path, "converted");
            file("legacyconnector_written/assets/m/" + path, "written");
            assertEquals("written", read(path));
            assertEquals("converted", read(path, true));
            file("legacyconnector_raw/assets/m/" + path, "original");
            assertEquals("original", read(path));
        }
    }

    /** The mod's own data under lang, and a picture the game gets as PNG. */
    @Test
    void ownTextsInJsonAndOtherPicturesAreTheModsOwn() throws Exception {
        file("legacyconnector_raw/assets/m/lang/en_us.json", "{ own }");
        assertEquals("{ own }", read("lang/en_us.json"));
        file("assets/m/textures/a.jpg", "png");
        file("legacyconnector_written/assets/m/textures/a.jpg", "jpg");
        assertEquals("jpg", read("textures/a.jpg"));
        assertEquals("png", read("textures/a.jpg", true));
        var names = org.kylebeep.legacyconnector.compat.jdk.ResourceCompat.class;
        assertEquals("legacyconnector_raw/assets/m/lang/en_us.json", names.getMethod("original", String.class).invoke(null, "assets/m/lang/en_us.json"));
        assertEquals("legacyconnector_written/assets/m/textures/a.jpg", names.getMethod("written", String.class).invoke(null, "/assets/m/textures/a.jpg"));
        assertEquals(null, names.getMethod("written", String.class).invoke(null, "assets/m/textures/a.png"));
    }
}
