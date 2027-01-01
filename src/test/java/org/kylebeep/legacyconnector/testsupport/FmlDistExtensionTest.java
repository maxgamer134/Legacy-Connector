package org.kylebeep.legacyconnector.testsupport;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.HashMap;
import java.util.Map;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.Test;

class FmlDistExtensionTest {
    /** Puts the JVM back to "no game folder yet", so the answer does not depend on which tests ran before. */
    @Test
    void aTestJvmHasAGameFolder() throws Exception {
        var path = FMLPaths.class.getDeclaredField("absolutePath");
        path.setAccessible(true);
        var done = FmlDistExtension.class.getDeclaredField("done");
        done.setAccessible(true);
        Map<FMLPaths, Object> before = new HashMap<>();
        for (FMLPaths p : FMLPaths.values()) before.put(p, path.get(p));
        try {
            path.set(FMLPaths.GAMEDIR, null);
            done.set(null, false);
            new FmlDistExtension().beforeAll(null);
            assertNotNull(FMLPaths.GAMEDIR.get());
        } finally {
            for (FMLPaths p : FMLPaths.values()) path.set(p, before.get(p));
        }
    }
}
