package legacyconnector.v1_7_10.cpw.mods.fml.common.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A mod's annotations are found by its container although the scan read the translated jar and the container names the installed one. */
class ASMDataTableTest {
    private static final String CONFIG = "example.Config";

    private static ASMDataTable table(File scanned) {
        ASMDataTable table = new ASMDataTable();
        table.addASMData(new ModCandidate(scanned), CONFIG, "example.Mod", "CONFIG", Map.of());
        table.addASMData(new ModCandidate(new File("other.jar")), CONFIG, "other.Mod", "CONFIG", Map.of());
        return table;
    }

    @Test
    void theTranslatedJarsAnnotationsBelongToTheInstalledJar() {
        File installed = new File("mods/example.jar"), translated = new File("cache/example-0123.jar");
        var found = table(translated).mcc$annotationsOf(installed, translated).get(CONFIG);
        assertEquals(1, found.size());
        assertEquals("example.Mod", found.iterator().next().getClassName());
    }

    @Test
    void oneFileIsNotListedTwice() {
        File jar = new File("mods/example.jar");
        assertEquals(1, table(jar).mcc$annotationsOf(jar, jar).size());
        assertEquals(1, table(jar).mcc$annotationsOf(jar, null).size());
        assertTrue(table(jar).mcc$annotationsOf(null, jar).isEmpty());
    }

    /** Two jars in one folder (the mods folder, the cache): each container gets the annotations of its own file only. */
    @Test
    void twoJarsOfOneFolderKeepTheirAnnotations() {
        ASMDataTable table = new ASMDataTable();
        File firstScan = new File("cache/first-01.jar"), secondScan = new File("cache/second-02.jar");
        table.addASMData(new ModCandidate(firstScan), CONFIG, "first.Mod", "CONFIG", Map.of());
        table.addASMData(new ModCandidate(secondScan), CONFIG, "second.Mod", "CONFIG", Map.of());
        assertOnly("first.Mod", table.mcc$annotationsOf(new File("mods/first.jar"), firstScan));
        assertOnly("second.Mod", table.mcc$annotationsOf(new File("mods/second.jar"), secondScan));
        assertTrue(table.mcc$annotationsOf(new File("mods"), new File("cache")).isEmpty());
    }

    /** A jar nested in another is a file of its own: neither gets the other's annotations. */
    @Test
    void aNestedJarsAnnotationsAreNotItsParents() {
        ASMDataTable table = new ASMDataTable();
        File outer = new File("cache/outer.jar"), inner = new File("cache/outer.jar/META-INF/libraries/inner.jar");
        table.addASMData(new ModCandidate(outer), CONFIG, "outer.Mod", "CONFIG", Map.of());
        table.addASMData(new ModCandidate(inner), CONFIG, "inner.Mod", "CONFIG", Map.of());
        assertOnly("outer.Mod", table.mcc$annotationsOf(new File("mods/outer.jar"), outer));
        assertOnly("inner.Mod", table.mcc$annotationsOf(new File("mods/outer.jar"), inner));
    }

    private static void assertOnly(String className, com.google.common.collect.SetMultimap<String, ASMDataTable.ASMData> found) {
        assertEquals(1, found.size());
        assertEquals(className, found.get(CONFIG).iterator().next().getClassName());
    }

    /** The packages the layer stands in for are told as the library's own jar told them; one a jar brings keeps that jar's. */
    @Test
    void theLayersApisAreInTheTable() {
        String api = "cpw.mods.fml.common.API";
        ASMDataTable table = new ASMDataTable();
        table.addASMData(new ModCandidate(new File("mods/lib.jar")), api, "cofh.api.item.package-info", "cofh.api.item.package-info",
                Map.of("apiVersion", "1.7.10R1.3.1", "owner", "CoFHAPI", "provides", "CoFHAPI|item"));
        table.mcc$ownApis();
        Map<Object, Object> versions = new java.util.HashMap<>();
        for (var data : table.getAll(api)) {
            Map<String, Object> info = data.getAnnotationInfo();
            assertEquals(null, versions.put(info.get("provides"), info.get("owner") + " " + info.get("apiVersion")));
        }
        assertEquals("CoFHAPI 1.7.10R1.0.13B2", versions.get("CoFHAPI|energy"));
        assertEquals("CoFHLib 1.7.10R1.0.13B2", versions.get("CoFHAPI"));
        assertEquals("CoFHAPI 1.7.10R1.3.1", versions.get("CoFHAPI|item"));
        assertEquals(10, versions.size());
    }
}
