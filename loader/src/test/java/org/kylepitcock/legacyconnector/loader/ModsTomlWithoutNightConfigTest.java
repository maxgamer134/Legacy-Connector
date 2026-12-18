package org.kylepitcock.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Offline tools (the gap survey, the link check) run the loader without night-config on their class path. The mods.toml reader then answers with its
 * line reader; the night-config reader class does not even link there, so the call into it must be guarded, not only its body.
 */
class ModsTomlWithoutNightConfigTest {
    @Test
    @SuppressWarnings("unchecked")
    void modIdsAreReadWithoutNightConfig() throws Exception {
        URL classes = ModsToml.class.getProtectionDomain().getCodeSource().getLocation();
        try (URLClassLoader isolated = new URLClassLoader(new URL[] {classes}, ClassLoader.getPlatformClassLoader())) {
            assertThrows(ClassNotFoundException.class, () -> isolated.loadClass("com.electronwill.nightconfig.core.UnmodifiableConfig"));
            Class<?> toml = isolated.loadClass(ModsToml.class.getName());
            List<String> ids = (List<String>) toml.getMethod("modIds", String.class)
                    .invoke(null, "modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\n[[mods]]\nmodId=\"examplelib\"\nversion=\"1.0\"\n");
            assertEquals(List.of("examplelib"), ids);
        }
    }
}
