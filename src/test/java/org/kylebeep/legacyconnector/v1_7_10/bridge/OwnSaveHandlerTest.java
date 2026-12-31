package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.AnvilSaveHandler;
import legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code world.getSaveHandler()} was an AnvilSaveHandler of the world's folder: Portal Gun casts it to reach the chunk folder. */
class OwnSaveHandlerTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static SaveHandler of(Path root) throws Exception {
        Method m = World.class.getDeclaredMethod("mcc$anvil", Path.class);
        m.setAccessible(true);
        return (SaveHandler) m.invoke(null, root);
    }

    @Test
    void theFolderIsTheWorlds() throws Exception {
        SaveHandler handler = of(Path.of("saves", "My World", "."));
        assertInstanceOf(AnvilSaveHandler.class, handler);
        assertEquals("My World", handler.getWorldDirectoryName());
        assertEquals(new File(new File("saves"), "My World"), handler.getWorldDirectory());
    }

    @Test
    void aServersFolderHasAParent() throws Exception {
        SaveHandler handler = of(Path.of(".", "world", "."));
        assertEquals("world", handler.getWorldDirectoryName());
        assertNotNull(handler.getWorldDirectory().getParentFile());
    }
}
