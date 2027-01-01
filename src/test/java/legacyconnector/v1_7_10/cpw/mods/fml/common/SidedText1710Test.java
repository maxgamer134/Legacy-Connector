package legacyconnector.v1_7_10.cpw.mods.fml.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** FML's chat and log lines: a client keeps what its font can write. */
class SidedText1710Test {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    private static final String TEXT = "\u00a7cRed\u00a7r \u4e2d\u20ac!~\u00e9";

    @Test
    void whatTheClientsFontCannotWriteIsLeftOut() {
        assertEquals("Red !~\u00e9", FMLCommonHandler.instance().stripSpecialChars(TEXT));
    }

    @Test
    void aServerKeepsTheText() {
        assertEquals(TEXT, legacyconnector.v1_7_10.cpw.mods.fml.server.FMLServerHandler.instance().stripSpecialChars(TEXT));
    }
}
