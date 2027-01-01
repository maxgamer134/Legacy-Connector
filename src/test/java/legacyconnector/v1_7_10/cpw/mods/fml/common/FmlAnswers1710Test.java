package legacyconnector.v1_7_10.cpw.mods.fml.common;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** FML's branding lines, startup questions and registry holder, as 1.7.10's universal jar. */
class FmlAnswers1710Test {
    @BeforeAll static void boot() {
        GameForTests.living();
    }

    private static List<?> lines(String name) throws ReflectiveOperationException {
        Field field = FMLCommonHandler.class.getDeclaredField(name);
        field.setAccessible(true);
        return (List<?>) field.get(FMLCommonHandler.instance());
    }

    @Test void theBrandingLines() throws Exception {
        FMLCommonHandler.instance().computeBranding();
        var all = lines("brandings");
        assertTrue(all.contains("Minecraft 1.7.10"), all.toString());
        assertTrue(all.contains("MCP v9.05"), all.toString());
        assertTrue(all.contains("FML v7.10.99.99"), all.toString());
        assertEquals(all.subList(1, all.size()), lines("brandingsNoMC"));
    }

    /** The layer has no dialog: a question is answered yes. */
    @Test void aStartupQuestionIsAnsweredAndItsTextKept() throws Exception {
        assertTrue(StartupQuery.confirm("go on?"));
        var constructor = StartupQuery.class.getDeclaredConstructor(String.class, Boolean.class);
        constructor.setAccessible(true);
        var query = constructor.newInstance("go on?", null);
        assertEquals("go on?", query.getText());
        assertNull(query.getResult());
        query.setResult(false);
        assertEquals(Boolean.FALSE, query.getResult());
    }

    @Test void thereIsOneMainRegistry() {
        assertNotNull(GameData.getMain());
        assertSame(GameData.getMain(), GameData.getMain());
    }
}
