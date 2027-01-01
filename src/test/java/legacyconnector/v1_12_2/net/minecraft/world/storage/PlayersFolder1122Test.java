package legacyconnector.v1_12_2.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.server.FMLServerHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The folders a mod asks for to keep files of its own beside the world's. */
class PlayersFolder1122Test {
    @TempDir
    File saves;

    @Test
    void theFolderOfThePlayersIsFoundByEitherName() {
        var handler = new SaveHandler(saves, "world", true, null);
        File expected = new File(handler.getWorldDirectory(), "playerdata");
        for (String name : new String[] {"playersDirectory", "field_75771_c"}) {
            assertEquals(expected, ReflectionHelper.getPrivateValue(SaveHandler.class, handler, name));
        }
        assertTrue(expected.isDirectory());
    }

    /** Forge's own folder there is "."; mods cut the last two characters of its absolute path off. */
    @Test
    void theServersFolderEndsInADot() {
        assertEquals(".", FMLServerHandler.instance().getSavesDirectory().getName());
    }
}
