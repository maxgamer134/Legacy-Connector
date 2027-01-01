package legacyconnector.v1_7_10.cpw.mods.fml.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ASMDataTable;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ModCandidate;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** FML 7.10's {@code ModAPIManager}: one container per {@code @API}, whose file is the jar the package was found in. */
class ApiContainers1710Test {
    private static final String API_ID = "lcowner|API";

    @BeforeAll
    static void list(@TempDir Path game) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(game);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
    }

    private static void api(ASMDataTable table, File file, String pkg, String provides, String owner, String version) {
        table.addASMData(new ModCandidate(file), "legacyconnector.v1_7_10.cpw.mods.fml.common.API", pkg + ".package-info", pkg + ".package-info",
                Map.of("provides", provides, "owner", owner, "apiVersion", version));
    }

    private static ModContainer only(ModAPIManager manager) {
        List<ModContainer> out = new java.util.ArrayList<>();
        manager.getAPIList().forEach(out::add);
        assertEquals(1, out.size());
        return out.get(0);
    }

    @Test
    void anApiHasTheJarItsPackageIsIn(@TempDir Path dir) throws Exception {
        File jar = Files.write(dir.resolve("owner.jar"), new byte[] {1}).toFile();
        ASMDataTable table = new ASMDataTable();
        api(table, jar, "lcowner.api", API_ID, "lcowner", "3");
        api(table, dir.resolve("copy.jar").toFile(), "lcowner.api.parts", API_ID, "lcowner", "2");
        ModAPIManager manager = new ModAPIManager();
        manager.registerDataTableAndParseAPI(table);
        ModContainer c = only(manager);
        assertEquals(jar, c.getSource(), "a mod that opens the file of a container tells a jar from a folder by it");
        assertTrue(c.getSource().isFile());
        assertEquals(API_ID, c.getModId());
        assertEquals("API: " + API_ID, c.getName());
        assertEquals("3", c.getVersion(), "the first package found decides");
        assertEquals("lcowner", c.getDependencies().get(0).getLabel());
        assertEquals("APIContainer{lcowner|API:3}", c.toString());
    }

    @Test
    void aFolderIsNeverTheFile(@TempDir Path dir) {
        ASMDataTable table = new ASMDataTable();
        api(table, dir.toFile(), "lcowner.api", API_ID, "lcowner", "3");
        ModAPIManager manager = new ModAPIManager();
        manager.registerDataTableAndParseAPI(table);
        assertTrue(!only(manager).getSource().isDirectory());
    }

    @Test
    void anApiThatIsItsOwnOwnerDependsOnNothing(@TempDir Path dir) {
        ASMDataTable table = new ASMDataTable();
        api(table, dir.resolve("a.jar").toFile(), "lcowner.api", API_ID, API_ID, "1");
        ModAPIManager manager = new ModAPIManager();
        manager.registerDataTableAndParseAPI(table);
        assertTrue(only(manager).getDependencies().isEmpty());
    }
}
