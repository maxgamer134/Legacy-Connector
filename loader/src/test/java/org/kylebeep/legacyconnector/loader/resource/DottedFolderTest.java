package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** A mod id may hold a dot, its modern name may not: {@code assets/some.mod/} is found under both names. */
class DottedFolderTest {
    private static final byte[] DATA = "o blade".getBytes(StandardCharsets.UTF_8);

    @Test
    void theFilesOfSuchAFolderHaveBothNames() {
        LegacyResourceConverter c = new LegacyResourceConverter();
        assertTrue(c.accept("assets/some.mod/model/Blade.obj", DATA));
        assertTrue(c.accept("assets/some.mod/lang/en_US.lang", "item.a.name=A".getBytes(StandardCharsets.UTF_8)));
        var out = c.finish();
        for (String folder : new String[] {"some.mod", "some_mod"}) {
            assertArrayEquals(DATA, out.get("assets/" + folder + "/model/blade.obj"), folder);
            assertTrue(out.containsKey("assets/" + folder + "/lang/en_us.json"), folder);
        }
    }

    @Test
    void aFolderWithoutADotHasOne() {
        assertEquals("assets/a_b_c/x.y.png", LegacyResourceConverter.plainFolder("assets/a.b.c/x.y.png"));
        assertNull(LegacyResourceConverter.plainFolder("assets/mod/textures/a.b.png"));
        assertNull(LegacyResourceConverter.plainFolder("assets/.mcassetsroot"));
        assertNull(LegacyResourceConverter.plainFolder("data/a.b/x"));
        LegacyResourceConverter c = new LegacyResourceConverter();
        assertFalse(c.accept("some.mod/readme.txt", DATA));
        assertTrue(c.finish().isEmpty());
    }
}
