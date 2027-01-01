package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URL;
import org.junit.jupiter.api.Test;

/** Forge up to 1.16.5 gave a file in a mod's jar as {@code modjar://<mod id>/<path>}. */
class ModJarUrlsTest {
    @Test
    void anAddressIntoAJarHasTheOldScheme() throws Exception {
        assertEquals("modjar", ModJarUrls.protocol(new URL("jar:file:/mods/a.jar!/assets/a/.root")));
        assertEquals("modjar", ModJarUrls.scheme(URI.create("jar:file:/mods/a.jar!/assets/a/.root")));
        assertEquals("modjar", ModJarUrls.scheme(URI.create("union:/mods/a.jar%23203!/assets/a/.root")));
        assertEquals("file", ModJarUrls.protocol(new URL("file:/mods/a/assets/a/.root")));
        assertEquals("https", ModJarUrls.scheme(URI.create("https://example.org/a")));
    }

    @Test
    void theHostOfAnotherAddressIsItsOwn() throws Exception {
        assertEquals("example.org", ModJarUrls.host(new URL("https://example.org/a")));
        assertEquals("", ModJarUrls.host(new URL("jar:file:/mods/nobodys.jar!/a")));
    }

    @Test
    void anAddressAModWroteLeadsToTheFile() throws Exception {
        String path = ModJarUrlsTest.class.getName().replace('.', '/') + ".class";
        String real = ModJarUrls.address("modjar://somemod/" + path, ModJarUrlsTest.class);
        assertTrue(real.endsWith(path) && !real.startsWith("modjar"), real);
        try (var in = new URL(real).openStream()) {
            assertEquals(0xCA, in.read());
        }
        assertEquals("modjar://somemod/not/there", ModJarUrls.address("modjar://somemod/not/there", ModJarUrlsTest.class));
        assertEquals("modjar://somemod", ModJarUrls.address("modjar://somemod", ModJarUrlsTest.class));
        assertEquals("https://example.org/a", ModJarUrls.address("https://example.org/a", ModJarUrlsTest.class));
    }
}
