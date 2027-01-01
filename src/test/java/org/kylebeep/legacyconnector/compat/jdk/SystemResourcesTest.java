package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** A file of the mod's jar asked for through the system class loader, which does not know the jar. */
class SystemResourcesTest {
    static class Asking {}

    private static final class ModLoader extends ClassLoader {
        ModLoader() {
            super(SystemResourcesTest.class.getClassLoader());
        }

        Class<?> define() throws Exception {
            try (InputStream in = SystemResourcesTest.class.getResourceAsStream("SystemResourcesTest$Asking.class")) {
                byte[] b = in.readAllBytes();
                return defineClass(Asking.class.getName(), b, 0, b.length);
            }
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            return name.equals("mod/research.json") ? new ByteArrayInputStream("own".getBytes(StandardCharsets.UTF_8)) : super.getResourceAsStream(name);
        }
    }

    @Test
    void theModsOwnFileIsFound() throws Exception {
        Class<?> mod = new ModLoader().define();
        assertNull(ClassLoader.getSystemResourceAsStream("mod/research.json"));
        assertEquals("own", new String(SystemResources.stream(ClassLoader.getSystemClassLoader(), "mod/research.json", mod).readAllBytes(), StandardCharsets.UTF_8));
        assertEquals("own", new String(SystemResources.stream("mod/research.json", mod).readAllBytes(), StandardCharsets.UTF_8));
        assertNull(SystemResources.stream("mod/absent.json", mod));
        assertNotNull(SystemResources.url("java/lang/Object.class", mod));
    }

    @Test
    void anotherLoaderAnswersForItself() throws Exception {
        Class<?> mod = new ModLoader().define();
        assertNull(SystemResources.stream(ClassLoader.getPlatformClassLoader(), "mod/research.json", mod));
    }
}
