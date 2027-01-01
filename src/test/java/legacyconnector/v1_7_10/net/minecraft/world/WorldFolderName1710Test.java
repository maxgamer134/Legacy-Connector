package legacyconnector.v1_7_10.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The world's folder name, below which mods save next to the game's own files. */
class WorldFolderName1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theDotAtTheEndIsNoName() {
        assertEquals("My World", World.mcc$folderName(new File("saves/My World/.")));
        assertEquals("world", World.mcc$folderName(new File("world")));
    }
}
