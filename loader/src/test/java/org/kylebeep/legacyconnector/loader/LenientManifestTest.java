package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;

class LenientManifestTest {
    @Test
    void aLineThatIsNoHeaderIsDropped() throws IOException {
        Manifest m = LenientManifest.read(("Manifest-Version: 1.0\r\nMinecraft-Version: 1.18\r\nVersion-Range=\"[1.18, 1.18.2)\"\r\n continued\r\n"
                + "Mixin-Group: net.example\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        assertEquals("1.18", m.getMainAttributes().getValue("Minecraft-Version"));
        assertEquals("net.example", m.getMainAttributes().getValue("Mixin-Group"));
        assertNull(m.getMainAttributes().getValue("Version-Range"));
    }

    @Test
    void aGoodManifestIsReadAsItIs() throws IOException {
        Manifest m = LenientManifest.read("Manifest-Version: 1.0\r\nMain-Class: a.very\r\n .long.Name\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("a.very.long.Name", m.getMainAttributes().getValue("Main-Class"));
    }
}
