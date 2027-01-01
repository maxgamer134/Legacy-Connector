package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.modprobes.ModProbes;
import org.kylebeep.legacyconnector.testsupport.ModJars;

/** The code of a jar whose main class the loader keeps in another jar of the family (one package, two jars) still belongs to a mod of its version. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class JarsWithoutMainClassTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    Path dir;

    private Class<?> probe(String hosted, String source) throws Exception {
        return ModJars.hostedAs(dir, hosted, source).get(ModProbes.NumberAsker.class, Supplier.class);
    }

    private static String asked(Class<?> probe) throws Exception {
        // a mod of another version is there too, known by its main class
        Ids.register("1.5.2", new ClassLoader() {}, null);
        return (String) ((Supplier<?>) probe.getConstructor().newInstance()).get();
    }

    @Test
    void itsVersionIsTheJars() throws Exception {
        for (String version : new String[] {"1.4.7", "1.5.2", "1.6.4"}) {
            Class<?> probe = probe(version, null);
            assertEquals(version, Ids.versionOf(probe));
            assertTrue(Ids.idEraClass(probe));
            assertEquals(version + " " + version + " " + version, asked(probe));
        }
    }

    @Test
    void aJarHostedAsALaterVersionSaysItsOwn() throws Exception {
        assertEquals("1.4.7 1.2.5 1.2.5", asked(probe("1.4.7", "1.2.5")));
        assertEquals("1.4.7 1.2.5 1.1", asked(probe("1.4.7", "1.1")));
        assertEquals("1.4.7 1.4.7 1.3.2", asked(probe("1.4.7", "1.3.2")));
    }

    @Test
    void laterVersionsHaveNoNumbers() throws Exception {
        for (String version : new String[] {"1.7.10", "1.12.2"}) {
            Class<?> probe = probe(version, null);
            assertNull(Ids.versionOf(probe));
            assertFalse(Ids.idEraClass(probe));
            assertEquals("null null null", asked(probe));
        }
    }
}
